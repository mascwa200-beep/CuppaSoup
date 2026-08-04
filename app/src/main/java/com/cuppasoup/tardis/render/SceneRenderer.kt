package com.cuppasoup.tardis.render

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import com.cuppasoup.tardis.console.ConsoleBuilder
import com.cuppasoup.tardis.console.ConsoleModel
import com.cuppasoup.tardis.gl.FullScreenQuad
import com.cuppasoup.tardis.gl.GlMesh
import com.cuppasoup.tardis.gl.GlProgram
import com.cuppasoup.tardis.gl.GlTarget
import com.cuppasoup.tardis.gl.PostShaders
import com.cuppasoup.tardis.gl.Shaders
import com.cuppasoup.tardis.math.DEG
import com.cuppasoup.tardis.math.Mat4
import com.cuppasoup.tardis.math.TAU
import com.cuppasoup.tardis.math.Vec3
import com.cuppasoup.tardis.math.clamp
import com.cuppasoup.tardis.mesh.Part
import com.cuppasoup.tardis.room.ConsoleRoomBuilder
import com.cuppasoup.tardis.room.RoomModel
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

/** A drawable: geometry, its material, and how its transform is derived each frame. */
private class Drawable(
    val mesh: GlMesh,
    val material: Material,
    val transform: () -> Mat4
)

/**
 * The runtime renderer.
 *
 * Shadow pass, forward PBR pass into an HDR target, bloom, then an ACES
 * composite to the screen. The console and room geometry is generated on the
 * spot from the same builders the offline preview uses, so what shows up on the
 * phone is the same scene that was tuned on the desktop.
 */
class SceneRenderer : GLSurfaceView.Renderer {

    private lateinit var console: ConsoleModel
    private lateinit var room: RoomModel

    private var pbr: GlProgram? = null
    private var depthOnly: GlProgram? = null
    private var bright: GlProgram? = null
    private var blur: GlProgram? = null
    private var composite: GlProgram? = null

    private var hdr: GlTarget? = null
    private var bloomA: GlTarget? = null
    private var bloomB: GlTarget? = null
    private var shadow: GlTarget? = null
    private var quad: FullScreenQuad? = null

    private val opaque = ArrayList<Drawable>()
    private val transparent = ArrayList<Drawable>()

    private val identity = Mat4()
    private val view = Mat4()
    private val proj = Mat4()
    private val viewProj = Mat4()
    private val lightViewProj = Mat4()
    private val normalMat = FloatArray(9)
    private val rotorMat = Mat4()

    private var width = 1
    private var height = 1
    private var time = 0f
    private var lastNanos = 0L

    // Camera, driven by touch.
    var orbit = 42f * DEG
    var pitch = 22f * DEG
    var distance = 4.2f
    private val eye = Vec3()
    private val target = Vec3(0f, 1.35f, 0f)

    /** Lights, packed for the shader: xyz + range, then rgb + point/directional. */
    private val lightPosRange = FloatArray(MAX_LIGHTS * 4)
    private val lightColour = FloatArray(MAX_LIGHTS * 4)
    private var lightCount = 0

    var triangleCount = 0
        private set
    var ready = false
        private set

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        console = ConsoleBuilder.build()
        room = ConsoleRoomBuilder.build()

        pbr = GlProgram(
            Shaders.pbrVertex(Shaders.HEADER_ES),
            Shaders.pbrFragment(Shaders.HEADER_ES), "pbr"
        )
        depthOnly = GlProgram(
            Shaders.HEADER_ES + Shaders.DEPTH_VERT,
            Shaders.HEADER_ES + Shaders.DEPTH_FRAG, "depth"
        )
        bright = GlProgram(
            Shaders.HEADER_ES + PostShaders.FULLSCREEN_VERT,
            Shaders.HEADER_ES + PostShaders.BRIGHT_FRAG, "bright"
        )
        blur = GlProgram(
            Shaders.HEADER_ES + PostShaders.FULLSCREEN_VERT,
            Shaders.HEADER_ES + PostShaders.BLUR_FRAG, "blur"
        )
        composite = GlProgram(
            Shaders.HEADER_ES + PostShaders.FULLSCREEN_VERT,
            Shaders.HEADER_ES + PostShaders.COMPOSITE_FRAG, "composite"
        )
        quad = FullScreenQuad()
        shadow = GlTarget(2048, 2048, halfFloat = false, depth = true, colour = false)

        buildDrawables()
        packLights()

        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        lastNanos = System.nanoTime()
        ready = true
    }

    private fun add(part: Part, transform: () -> Mat4) {
        val d = Drawable(GlMesh(part.mesh), part.material, transform)
        if (part.material.isTransparent) transparent.add(d) else opaque.add(d)
        triangleCount += part.mesh.triangleCount
    }

    private fun buildDrawables() {
        for (p in room.parts) add(p) { identity }
        for (p in console.staticParts) add(p) { identity }
        for (p in console.rotorParts) add(p) { rotorMat }
        for (c in console.controls) {
            for (p in c.parts) add(p) { c.transform() }
        }
    }

    private fun packLights() {
        var n = 0
        fun push(pos: Vec3, colour: Vec3, range: Float, point: Boolean) {
            if (n >= MAX_LIGHTS) return
            lightPosRange[n * 4] = pos.x
            lightPosRange[n * 4 + 1] = pos.y
            lightPosRange[n * 4 + 2] = pos.z
            lightPosRange[n * 4 + 3] = range
            lightColour[n * 4] = colour.x
            lightColour[n * 4 + 1] = colour.y
            lightColour[n * 4 + 2] = colour.z
            lightColour[n * 4 + 3] = if (point) 1f else 0f
            n++
        }
        // The rotor is the key light of the room; it is why the brass reads.
        push(Vec3(0f, 2.30f, 0f), Vec3(6.0f, 15.0f, 20.0f), 11f, true)
        push(Vec3(0f, 1.42f, 0f), Vec3(3.6f, 9.0f, 12.0f), 5.5f, true)
        push(Vec3(0f, 3.10f, 0f), Vec3(2.4f, 6.0f, 8.0f), 8f, true)
        for (l in room.lights) push(l.position, l.colour, l.range, !l.directional)
        lightCount = n
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = maxOf(1, w)
        height = maxOf(1, h)
        hdr?.dispose(); bloomA?.dispose(); bloomB?.dispose()
        hdr = GlTarget(width, height, halfFloat = true, depth = true)
        val bw = maxOf(1, width / 2)
        val bh = maxOf(1, height / 2)
        bloomA = GlTarget(bw, bh, halfFloat = true, depth = false)
        bloomB = GlTarget(bw, bh, halfFloat = true, depth = false)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        var dt = (now - lastNanos) / 1_000_000_000f
        lastNanos = now
        if (dt > 0.1f) dt = 0.1f
        time += dt

        console.update(dt)
        // Rotor breathing — the ship idling rather than flying.
        val phase = (sin(time * 0.9f) * 0.5f + 0.5f)
        rotorMat.setTranslation(0f, (phase - 0.5f) * console.rotorTravel * 0.35f, 0f)

        updateCamera()

        // ---------------------------------------------------------- shadow
        val sh = shadow
        if (sh != null) {
            sh.bind()
            GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
            GLES30.glCullFace(GLES30.GL_FRONT)
            val dp = depthOnly!!
            dp.use()
            dp.setMat4("uViewProj", lightViewProj.m)
            for (d in opaque) {
                dp.setMat4("uModel", d.transform().m)
                d.mesh.draw()
            }
            GLES30.glCullFace(GLES30.GL_BACK)
        }

        // ------------------------------------------------------------ main
        val target = hdr!!
        target.bind()
        GLES30.glClearColor(0.006f, 0.008f, 0.013f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(true)

        val p = pbr!!
        p.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadow?.depthTex?.get(0) ?: 0)
        p.set("uShadowMap", 0)
        p.setMat4("uViewProj", viewProj.m)
        p.setMat4("uLightViewProj", lightViewProj.m)
        p.set("uShadowTexel", 1f / 2048f)
        p.set("uShadowStrength", 0.7f)
        p.set("uCameraPos", eye.x, eye.y, eye.z)
        p.set("uLightCount", lightCount)
        p.setVec4Array("uLightPosRange", lightPosRange, lightCount)
        p.setVec4Array("uLightColour", lightColour, lightCount)
        p.set("uEnvRotorColour", 0.30f, 0.70f, 0.94f)
        p.set("uEnvRotorIntensity", 1.15f)
        p.set("uEnvWallColour", 0.155f, 0.115f, 0.072f)
        p.set("uEnvFloorColour", 0.030f, 0.026f, 0.022f)
        p.set("uEnvCeilColour", 0.075f, 0.062f, 0.048f)
        p.set("uEnvExposure", 1f)

        for (d in opaque) drawOne(p, d)

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        for (d in transparent) drawOne(p, d)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)

        // ----------------------------------------------------------- bloom
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        val a = bloomA!!
        val b = bloomB!!
        a.bind()
        bright!!.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, target.colourTex[0])
        bright!!.set("uTex", 0)
        bright!!.set("uThreshold", 1.6f)
        quad!!.draw()

        val bl = blur!!
        bl.use()
        var src = a
        var dst = b
        for (radius in floatArrayOf(1f, 2f, 3.5f)) {
            dst.bind()
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, src.colourTex[0])
            bl.set("uTex", 0)
            bl.set("uDir", radius / a.width, 0f)
            quad!!.draw()
            val tmp = src; src = dst; dst = tmp
            dst.bind()
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, src.colourTex[0])
            bl.set("uDir", 0f, radius / a.height)
            quad!!.draw()
            val tmp2 = src; src = dst; dst = tmp2
        }

        // ------------------------------------------------------- composite
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, width, height)
        val c = composite!!
        c.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, target.colourTex[0])
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, src.colourTex[0])
        c.set("uHdr", 0)
        c.set("uBloom", 1)
        c.set("uExposure", if (hdr?.isHdr == true) 1.25f else 1.0f)
        c.set("uBloomAmount", 0.22f)
        c.set("uVignette", 0.38f)
        c.set("uGrain", 0.005f)
        c.set("uChroma", 0.018f)
        c.set("uTime", time)
        quad!!.draw()
    }

    private fun drawOne(p: GlProgram, d: Drawable) {
        val m = d.transform()
        p.setMat4("uModel", m.m)
        p.setMat4("uPrevModelViewProj", viewProj.m)
        m.normalMatrix(normalMat)
        p.setMat3("uNormalMat", normalMat)
        val mat = d.material
        p.set("uAlbedo", mat.albedo.x, mat.albedo.y, mat.albedo.z)
        p.set("uMetallic", mat.metallic)
        p.set("uRoughness", mat.roughness)
        p.set("uReflectance", mat.reflectance)
        p.set("uEmissive", mat.emissive.x, mat.emissive.y, mat.emissive.z)
        p.set("uAlpha", mat.alpha)
        p.set("uClearCoat", mat.clearCoat)
        p.set("uClearCoatRough", mat.clearCoatRoughness)
        p.set("uAnisotropy", mat.anisotropy)
        p.set("uNormalStrength", mat.normalStrength)
        p.set("uTiling", mat.tiling)
        p.set("uPattern", mat.pattern.ordinal)
        d.mesh.draw()
    }

    private fun updateCamera() {
        pitch = clamp(pitch, -8f * DEG, 72f * DEG)
        distance = clamp(distance, 1.6f, 6.0f)
        val cp = cos(pitch)
        eye.set(
            sin(orbit) * cp * distance,
            target.y + sin(pitch) * distance,
            cos(orbit) * cp * distance
        )
        view.setLookAt(eye, target, Vec3(0f, 1f, 0f))
        proj.setPerspective(52f * DEG, width.toFloat() / height, 0.05f, 90f)
        viewProj.set(proj).mul(view)

        // Shadow camera, aimed down the key light so the console casts onto the deck.
        val lightDir = Vec3(-0.40f, -0.62f, -0.30f).normalise()
        val centre = Vec3(0f, 1.4f, 0f)
        val lp = centre - lightDir * 8f
        val lv = Mat4().setLookAt(lp, centre, Vec3(0f, 1f, 0f))
        val lproj = Mat4().setOrtho(-5f, 5f, -5f, 5f, 0.5f, 22f)
        lightViewProj.set(lproj).mul(lv)
    }

    fun dispose() {
        for (d in opaque) d.mesh.dispose()
        for (d in transparent) d.mesh.dispose()
        opaque.clear(); transparent.clear()
        pbr?.dispose(); depthOnly?.dispose(); bright?.dispose(); blur?.dispose(); composite?.dispose()
        hdr?.dispose(); bloomA?.dispose(); bloomB?.dispose(); shadow?.dispose(); quad?.dispose()
    }

    companion object {
        const val MAX_LIGHTS = 24
    }
}
