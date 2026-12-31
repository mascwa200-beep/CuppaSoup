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
import com.cuppasoup.tardis.math.PI
import com.cuppasoup.tardis.math.Vec3
import com.cuppasoup.tardis.anim.Skeleton
import com.cuppasoup.tardis.char.BonePart
import com.cuppasoup.tardis.char.Doctor
import com.cuppasoup.tardis.char.Locomotion
import com.cuppasoup.tardis.game.Flight
import com.cuppasoup.tardis.game.Interaction
import com.cuppasoup.tardis.math.clamp
import com.cuppasoup.tardis.mesh.MeshBuilder
import com.cuppasoup.tardis.mesh.Part
import com.cuppasoup.tardis.room.ConsoleRoomBuilder
import com.cuppasoup.tardis.room.RoomLight
import com.cuppasoup.tardis.room.RoomModel
import com.cuppasoup.tardis.world.Destination
import com.cuppasoup.tardis.world.Doorway
import com.cuppasoup.tardis.world.PoliceBox
import com.cuppasoup.tardis.world.PoliceBoxModel
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** A drawable: geometry, its material, and how its transform is derived each frame. */
private class Drawable(
    val mesh: GlMesh,
    val material: Material,
    val transform: () -> Mat4
)

/** The ambient environment terms for a space — the analytic stand-in for an IBL probe. */
private class Env(
    val keyColour: Vec3,
    val keyIntensity: Float,
    val wall: Vec3,
    val floor: Vec3,
    val ceiling: Vec3,
    val exposure: Float = 1f
)

/**
 * One of the two places that exist.
 *
 * The interior and the exterior are not a level and a skybox; they are two
 * self-contained worlds hundreds of metres apart, each with its own geometry,
 * its own lights, its own ambient and its own shadow camera. That separation
 * is the whole mechanism: because neither knows about the other, there is no
 * scale trick to be caught out in.
 */
private class Space(
    val name: String,
    val clear: Vec3,
    val env: Env,
    val near: Float,
    val far: Float,
    val shadowCentre: Vec3,
    val shadowExtent: Float,
    val shadowDistance: Float,
    val sunDirection: Vec3
) {
    val opaque = ArrayList<Drawable>()
    val transparent = ArrayList<Drawable>()

    /**
     * Geometry drawn only when the camera is in this space, never through a
     * portal from the other side.
     *
     * The door leaves sit exactly on the portal, so both spaces own a copy and
     * each is right only for a viewer standing in that space — the copy out in
     * the destination is lit by the sun, the one in the room by the rotor. Draw
     * the far copy through the portal and you get a door lit by the wrong world.
     */
    val nearOnly = ArrayList<Drawable>()
    val lightPosRange = FloatArray(SceneRenderer.MAX_LIGHTS * 4)
    val lightColour = FloatArray(SceneRenderer.MAX_LIGHTS * 4)
    var lightCount = 0
    val lightViewProj = Mat4()

    /** The way out of here. Null while a space has no doorway. */
    var portal: Portal? = null

    fun pushLight(pos: Vec3, colour: Vec3, range: Float, point: Boolean) {
        val n = lightCount
        if (n >= SceneRenderer.MAX_LIGHTS) return
        lightPosRange[n * 4] = pos.x
        lightPosRange[n * 4 + 1] = pos.y
        lightPosRange[n * 4 + 2] = pos.z
        lightPosRange[n * 4 + 3] = range
        lightColour[n * 4] = colour.x
        lightColour[n * 4 + 1] = colour.y
        lightColour[n * 4 + 2] = colour.z
        lightColour[n * 4 + 3] = if (point) 1f else 0f
        lightCount = n + 1
    }

    fun pushLight(l: RoomLight) = pushLight(l.position, l.colour, l.range, !l.directional)

    /**
     * Puts the space somewhere else.
     *
     * Cheap — it moves the sun and shifts the ambient rather than rebuilding
     * any geometry — but it means that arriving is arriving *somewhere else*,
     * which is the least a journey should buy you.
     */
    fun reseed(seed: Int) {
        val a = seed * 2.399963f
        sunDirection.set(kotlin.math.cos(a) * 0.55f, -0.42f - (seed % 3) * 0.09f, kotlin.math.sin(a) * 0.55f)
        val warm = ((seed * 37) % 100) / 100f
        env.wall.set(0.62f + warm * 0.22f, 0.70f - warm * 0.10f, 0.86f - warm * 0.30f)
        clear.set(0.90f + warm * 0.35f, 1.18f - warm * 0.15f, 1.64f - warm * 0.55f)
    }

    fun updateShadowCamera() {
        val d = sunDirection.normalised()
        val lp = shadowCentre - d * shadowDistance
        val lv = Mat4().setLookAt(lp, shadowCentre, Vec3(0f, 1f, 0f))
        val e = shadowExtent
        val lproj = Mat4().setOrtho(-e, e, -e, e, 0.5f, shadowDistance * 2f + e)
        lightViewProj.set(lproj).mul(lv)
    }
}

/**
 * The runtime renderer.
 *
 * Shadow pass, forward PBR into an HDR target, bloom, then an ACES composite.
 * On top of that sits the portal pass, which is what makes the ship bigger on
 * the inside: the doorway is stencil-masked, the depth behind it is pushed to
 * infinity, and the far space is drawn through the hole from a virtual camera
 * standing where you would be if you were on the other side.
 *
 * All geometry is generated on the spot from the same builders the offline
 * preview uses, so what shows up on the phone is the scene that was tuned on
 * the desktop.
 */
class SceneRenderer : GLSurfaceView.Renderer {

    private lateinit var console: ConsoleModel
    private lateinit var room: RoomModel
    private lateinit var box: PoliceBoxModel

    private var pbr: GlProgram? = null
    private var depthOnly: GlProgram? = null
    private var farDepth: GlProgram? = null
    private var bright: GlProgram? = null
    private var blur: GlProgram? = null
    private var composite: GlProgram? = null

    private var hdr: GlTarget? = null
    private var bloomA: GlTarget? = null
    private var bloomB: GlTarget? = null
    private var shadow: GlTarget? = null
    private var quad: FullScreenQuad? = null

    /** The aperture rectangle, in world space, used to lay down the stencil. */
    private var apertureInterior: GlMesh? = null
    private var apertureExterior: GlMesh? = null

    /** Flight, and the finger that commands it. */
    val flight = Flight()
    val interaction = Interaction()

    /** The Doctor. He travels with the camera, so he belongs to neither space. */
    private val loco = Locomotion()
    private lateinit var skel: Skeleton
    private lateinit var doctorParts: List<BonePart>
    private val character = ArrayList<Drawable>()
    private val boneMats = ArrayList<Mat4>()

    private lateinit var interior: Space
    private lateinit var exterior: Space
    private lateinit var current: Space

    private val identity = Mat4()
    private val view = Mat4()
    private val proj = Mat4()
    private val viewProj = Mat4()
    private val portalView = Mat4()
    private val portalProj = Mat4()
    private val portalViewProj = Mat4()
    private val portalXform = Mat4()
    private val normalMat = FloatArray(9)
    private val rotorMat = Mat4()
    private val leftLeafMat = Mat4()
    private val rightLeafMat = Mat4()
    private val leftLeafExtMat = Mat4()
    private val rightLeafExtMat = Mat4()
    private val doorXform = Mat4()

    private var width = 1
    private var height = 1
    private var time = 0f
    private var lastNanos = 0L

    // Camera, driven by touch.
    var orbit = 42f * DEG
    var pitch = 22f * DEG
    var distance = 4.2f

    /** How far the doors stand open, 0..1. Drives the portal and the leaves. */
    var doorsOpen = 1f
    private var doorsLatched = true
    private var doorLeverWasThrown = false
    /** Set by the surface while a walk touch is held. */
    var walking = false

    private val eye = Vec3()
    private val pivot = Vec3(0f, 1.35f, 0f)
    private val prevPivot = Vec3(0f, 1.35f, 0f)
    private val offset = Vec3()
    private val tmpV = Vec3()
    private val tmpReach = Vec3()

    var triangleCount = 0
        private set
    var ready = false
        private set

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        console = ConsoleBuilder.build()
        room = ConsoleRoomBuilder.build()
        box = PoliceBox.build()
        val dest = Destination.build()

        pbr = GlProgram(
            Shaders.pbrVertex(Shaders.HEADER_ES),
            Shaders.pbrFragment(Shaders.HEADER_ES), "pbr"
        )
        depthOnly = GlProgram(
            Shaders.HEADER_ES + Shaders.DEPTH_VERT,
            Shaders.HEADER_ES + Shaders.DEPTH_FRAG, "depth"
        )
        farDepth = GlProgram(
            Shaders.HEADER_ES + PostShaders.FAR_DEPTH_VERT,
            Shaders.HEADER_ES + PostShaders.FAR_DEPTH_FRAG, "far_depth"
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

        skel = Doctor.skeleton()
        doctorParts = Doctor.build()
        buildSpaces(dest.parts, dest.lights)
        buildCharacter()

        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        lastNanos = System.nanoTime()
        ready = true
    }

    // ------------------------------------------------------------- building

    private fun buildSpaces(destParts: List<Part>, destLights: List<RoomLight>) {
        interior = Space(
            "interior",
            clear = Vec3(0.006f, 0.008f, 0.013f),
            env = Env(
                Vec3(0.30f, 0.70f, 0.94f), 1.15f,
                Vec3(0.155f, 0.115f, 0.072f),
                Vec3(0.030f, 0.026f, 0.022f),
                Vec3(0.075f, 0.062f, 0.048f)
            ),
            near = 0.05f, far = 90f,
            shadowCentre = Vec3(0f, 1.4f, 0f),
            shadowExtent = 5f,
            shadowDistance = 8f,
            sunDirection = Vec3(-0.40f, -0.62f, -0.30f)
        )
        // Daylight, a long way from the console room's blue gloom. The far
        // plane has to clear the sky dome, which is why it is not the room's.
        exterior = Space(
            "exterior",
            clear = Vec3(1.10f, 1.28f, 1.60f),
            // Daylight ambient: the sky is the fill here, and it is what stops
            // shadowed faces of the box going to solid black outdoors.
            env = Env(
                Vec3(0.70f, 0.82f, 1.05f), 1.0f,
                Vec3(0.72f, 0.74f, 0.80f),
                Vec3(0.30f, 0.27f, 0.22f),
                Vec3(0.95f, 1.05f, 1.30f)
            ),
            near = 0.05f, far = 900f,
            shadowCentre = Doorway.EXTERIOR_ORIGIN + Vec3(0f, 1.3f, 0f),
            shadowExtent = 6.5f,
            shadowDistance = 14f,
            sunDirection = Vec3(-0.42f, -0.58f, -0.34f)
        )

        for (p in room.parts) add(interior, p) { identity }
        for (p in console.staticParts) add(interior, p) { identity }
        for (p in console.rotorParts) add(interior, p) { rotorMat }
        for (c in console.controls) {
            for (p in c.parts) add(interior, p) { c.transform() }
        }

        for (p in destParts) add(exterior, p) { identity }
        for (p in box.shell) add(exterior, p) { identity }
        // The doors are console room geometry, not box geometry: since 2005 the
        // police box doors *are* the console room doors, and they open inwards.
        //
        // A copy also lives in the destination, in the same physical place by
        // way of the portal transform, so that someone outside sees them lit by
        // that world's sun rather than by the room's rotor.
        for (p in box.leftLeaf) addNearOnly(interior, p) { leftLeafMat }
        for (p in box.rightLeaf) addNearOnly(interior, p) { rightLeafMat }
        for (p in box.leftLeaf) addNearOnly(exterior, p) { leftLeafExtMat }
        for (p in box.rightLeaf) addNearOnly(exterior, p) { rightLeafExtMat }

        // The rotor is the key light of the room; it is why the brass reads.
        interior.pushLight(Vec3(0f, 2.30f, 0f), Vec3(6.0f, 15.0f, 20.0f), 11f, true)
        interior.pushLight(Vec3(0f, 1.42f, 0f), Vec3(3.6f, 9.0f, 12.0f), 5.5f, true)
        interior.pushLight(Vec3(0f, 3.10f, 0f), Vec3(2.4f, 6.0f, 8.0f), 8f, true)
        for (l in room.lights) interior.pushLight(l)

        for (l in destLights) exterior.pushLight(l)
        for (l in box.lights) exterior.pushLight(l)

        val (inside, outside) = Doorway.linkedPair()
        interior.portal = inside
        exterior.portal = outside
        apertureInterior = apertureMesh(inside)
        apertureExterior = apertureMesh(outside)

        current = interior
        pivot.set(0f, 1.35f, 0f)
        prevPivot.set(pivot)
    }

    /**
     * The aperture as a two-triangle mesh in world space.
     *
     * Culling is switched off while this is drawn, so the winding does not
     * matter — the quad has to mask correctly whichever side of the doorway
     * the camera is on.
     */
    private fun apertureMesh(portal: Portal): GlMesh {
        val c = Array(4) { Vec3() }
        portal.corners(c)
        val b = MeshBuilder()
        b.face(c[0], c[1], c[2], c[3], portal.normal.normalised())
        return GlMesh(b.build())
    }

    private fun add(space: Space, part: Part, transform: () -> Mat4) {
        val d = Drawable(GlMesh(part.mesh), part.material, transform)
        if (part.material.isTransparent) space.transparent.add(d) else space.opaque.add(d)
        triangleCount += part.mesh.triangleCount
    }

    /**
     * The Doctor's geometry.
     *
     * He is drawn in whichever space the camera is in and never through the
     * portal, because he is always in the near one — walking through the
     * doorway moves him rather than revealing him on the far side.
     */
    private fun buildCharacter() {
        for (bp in doctorParts) {
            val m = Mat4()
            boneMats.add(m)
            character.add(Drawable(GlMesh(bp.part.mesh), bp.part.material) { m })
            triangleCount += bp.part.mesh.triangleCount
        }
    }

    private fun poseCharacter() {
        for (i in doctorParts.indices) Doctor.transformOf(skel, doctorParts[i], loco.facing, boneMats[i])
    }

    private fun drawCharacter(p: GlProgram) {
        for (d in character) drawOne(p, d)
    }

    private fun addNearOnly(space: Space, part: Part, transform: () -> Mat4) {
        space.nearOnly.add(Drawable(GlMesh(part.mesh), part.material, transform))
        triangleCount += part.mesh.triangleCount
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = maxOf(1, w)
        height = maxOf(1, h)
        hdr?.dispose(); bloomA?.dispose(); bloomB?.dispose()
        // Stencil comes from *this* attachment, not from the EGL config: every
        // 3D pass renders here rather than into the default framebuffer.
        hdr = GlTarget(width, height, halfFloat = true, depth = true, stencil = true)
        val bw = maxOf(1, width / 2)
        val bh = maxOf(1, height / 2)
        bloomA = GlTarget(bw, bh, halfFloat = true, depth = false)
        bloomB = GlTarget(bw, bh, halfFloat = true, depth = false)
    }

    // ---------------------------------------------------------------- frame

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        var dt = (now - lastNanos) / 1_000_000_000f
        lastNanos = now
        if (dt > 0.1f) dt = 0.1f
        time += dt

        console.update(dt)

        // Flight. The lever is the only thing that commands it, and only with a
        // hand on it — so the flight system is told both the lever's position
        // and whether the player is actually holding it.
        val lever = console.controlById("dematerialise")
        val heldLever = interaction.held
        flight.update(
            dt,
            lever?.value ?: 0f,
            lever != null && heldLever === lever
        )
        flight.applyTo(console)
        if (flight.justLanded) exterior.reseed(flight.journeys)
        rotorMat.setTranslation(0f, flight.rotorOffset(console.rotorTravel, time), 0f)

        // The door release drives the leaves, and the leaves gate the portal.
        //
        // Latched on the lever's rising edge rather than following it, because
        // a door release is a release: you throw it and the doors stay as they
        // are until you throw it again.
        //
        // It starts latched open. Nothing can reach the lever yet — control
        // interaction arrives with the Doctor — and doors that cannot be opened
        // would mean a doorway nobody can ever see through.
        val release = console.controlById("door_release")
        val thrown = release != null && release.value > 0.5f
        if (thrown && !doorLeverWasThrown) doorsLatched = !doorsLatched
        doorLeverWasThrown = thrown
        val want = if (doorsLatched) 1f else 0f
        doorsOpen += (want - doorsOpen) * minOf(1f, dt * 2.2f)
        box.leafTransform(box.leftHinge, PoliceBox.LEFT_LEAF_SIGN, doorsOpen, leftLeafMat)
        box.leafTransform(box.rightHinge, PoliceBox.RIGHT_LEAF_SIGN, doorsOpen, rightLeafMat)
        // The destination's copy is the room's, carried across the doorway.
        interior.portal?.transform(doorXform)
        leftLeafExtMat.set(doorXform).mul(leftLeafMat)
        rightLeafExtMat.set(doorXform).mul(rightLeafMat)

        updateCamera(dt)

        val target = hdr!!
        val p = pbr!!

        // -------------------------------------------------- near space pass
        current.updateShadowCamera()
        renderShadow(current)

        target.bind()
        GLES30.glViewport(0, 0, width, height)
        GLES30.glClearColor(current.clear.x, current.clear.y, current.clear.z, 1f)
        GLES30.glClearStencil(0)
        GLES30.glClear(
            GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT or GLES30.GL_STENCIL_BUFFER_BIT
        )
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_STENCIL_TEST)

        beginSpace(p, current, viewProj, eye)
        drawSpace(p, current, near = true)
        drawCharacter(p)

        // ------------------------------------------------------ portal pass
        val nearPortal = current.portal
        val farPortal = nearPortal?.linked
        val far = if (current === interior) exterior else interior
        // Not gated on the doors any more. Shut, the leaves sit just inside the
        // aperture and fail the stencil pass's depth test on their own, so the
        // portal costs nothing and a closed door is opaque because it is a
        // door — not because a flag says so.
        if (nearPortal != null && farPortal != null) {
            renderPortal(p, nearPortal, farPortal, far, target)
        }

        bloomAndComposite(target)
    }

    private fun renderShadow(space: Space) {
        val sh = shadow ?: return
        sh.bind()
        GLES30.glViewport(0, 0, sh.width, sh.height)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_STENCIL_TEST)
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glCullFace(GLES30.GL_FRONT)
        val dp = depthOnly!!
        dp.use()
        dp.setMat4("uViewProj", space.lightViewProj.m)
        for (d in space.opaque) {
            dp.setMat4("uModel", d.transform().m)
            d.mesh.draw()
        }
        GLES30.glCullFace(GLES30.GL_BACK)
    }

    /**
     * Draws the far space through the doorway.
     *
     * Three steps, in this order for a reason. The stencil is laid down with
     * a depth test, so the mask covers only the part of the aperture that is
     * genuinely visible — walk behind the console and the doorway is masked
     * out by the console, not drawn over it. The depth inside that mask is
     * then pushed to the far plane, because otherwise the far space would be
     * depth-tested against the near one and rejected. Finally the far space is
     * drawn from a virtual camera, with the near plane folded onto the portal
     * so nothing standing between that camera and the doorway can bleed in.
     */
    private fun renderPortal(p: GlProgram, near: Portal, far: Portal, farSpace: Space, target: GlTarget) {
        val aperture = if (current === interior) apertureInterior else apertureExterior
        if (aperture == null) return

        // 1. Mask.
        GLES30.glEnable(GLES30.GL_STENCIL_TEST)
        GLES30.glStencilFunc(GLES30.GL_ALWAYS, 1, 0xFF)
        GLES30.glStencilOp(GLES30.GL_KEEP, GLES30.GL_KEEP, GLES30.GL_REPLACE)
        GLES30.glStencilMask(0xFF)
        GLES30.glColorMask(false, false, false, false)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        val dp = depthOnly!!
        dp.use()
        dp.setMat4("uViewProj", viewProj.m)
        dp.setMat4("uModel", identity.m)
        aperture.draw()
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glColorMask(true, true, true, true)

        // 2. Reset depth inside the mask.
        GLES30.glStencilFunc(GLES30.GL_EQUAL, 1, 0xFF)
        GLES30.glStencilMask(0x00)
        GLES30.glDepthMask(true)
        GLES30.glDepthFunc(GLES30.GL_ALWAYS)
        farDepth!!.use()
        quad!!.draw()
        GLES30.glDepthFunc(GLES30.GL_LESS)

        // 3. The far space, from the virtual camera.
        //
        // A point in the near space maps to the far space by T, so a camera
        // that was world-to-view in the near space becomes view * T-inverse
        // over there. Doing it as a matrix rather than by moving the eye point
        // keeps this correct for a doorway at any orientation, not just the
        // upright ones the ship happens to have.
        near.transform(portalXform)
        portalView.set(view).mul(portalXform.copy().invert())
        portalProj.setPerspective(FOV, width.toFloat() / height, farSpace.near, farSpace.far)
        far.applyObliqueNearClip(portalProj, portalView, far.position, far.normal)
        portalViewProj.set(portalProj).mul(portalView)

        // The virtual eye, for specular and for the shadow lookup.
        portalXform.transformPoint(eye, tmpV)

        farSpace.updateShadowCamera()
        renderShadow(farSpace)

        target.bind()
        GLES30.glViewport(0, 0, width, height)
        GLES30.glEnable(GLES30.GL_STENCIL_TEST)
        GLES30.glStencilFunc(GLES30.GL_EQUAL, 1, 0xFF)
        GLES30.glStencilMask(0x00)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(true)

        p.use()
        beginSpace(p, farSpace, portalViewProj, tmpV)
        drawSpace(p, farSpace, near = false)

        GLES30.glDisable(GLES30.GL_STENCIL_TEST)
        GLES30.glStencilMask(0xFF)
    }

    /** Uniforms that hold for a whole space: lights, ambient, shadow, camera. */
    private fun beginSpace(p: GlProgram, space: Space, vp: Mat4, eyePos: Vec3) {
        p.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadow?.depthTex?.get(0) ?: 0)
        p.set("uShadowMap", 0)
        p.setMat4("uViewProj", vp.m)
        p.setMat4("uLightViewProj", space.lightViewProj.m)
        p.set("uShadowTexel", 1f / 2048f)
        p.set("uShadowStrength", 0.7f)
        p.set("uCameraPos", eyePos.x, eyePos.y, eyePos.z)
        p.set("uLightCount", space.lightCount)
        p.setVec4Array("uLightPosRange", space.lightPosRange, space.lightCount)
        p.setVec4Array("uLightColour", space.lightColour, space.lightCount)
        val e = space.env
        p.set("uEnvRotorColour", e.keyColour.x, e.keyColour.y, e.keyColour.z)
        p.set("uEnvRotorIntensity", e.keyIntensity)
        p.set("uEnvWallColour", e.wall.x, e.wall.y, e.wall.z)
        p.set("uEnvFloorColour", e.floor.x, e.floor.y, e.floor.z)
        p.set("uEnvCeilColour", e.ceiling.x, e.ceiling.y, e.ceiling.z)
        p.set("uEnvExposure", e.exposure)
    }

    private fun drawSpace(p: GlProgram, space: Space, near: Boolean) {
        for (d in space.opaque) drawOne(p, d)
        if (near) for (d in space.nearOnly) drawOne(p, d)

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        for (d in space.transparent) drawOne(p, d)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun bloomAndComposite(target: GlTarget) {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_STENCIL_TEST)
        val a = bloomA!!
        val b = bloomB!!
        a.bind()
        GLES30.glViewport(0, 0, a.width, a.height)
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

    // --------------------------------------------------------------- camera

    private fun updateCamera(dt: Float) {
        pitch = clamp(pitch, -8f * DEG, 72f * DEG)
        distance = clamp(distance, 1.6f, 6.0f)

        // The Doctor walks away from the camera, which is what a third-person
        // control scheme means: the stick steers the camera, the body follows.
        prevPivot.set(loco.position.x, loco.position.y + CHEST_HEIGHT, loco.position.z)
        loco.update(dt, walking, orbit + PI)
        loco.apply(skel, reachR = reachTarget())
        poseCharacter()

        pivot.set(loco.position.x, loco.position.y + CHEST_HEIGHT, loco.position.z)
        crossPortalIfNeeded()

        val cp = cos(pitch)
        offset.set(sin(orbit) * cp * distance, sin(pitch) * distance, cos(orbit) * cp * distance)
        // Nudged off the spine so the figure does not sit dead centre and block
        // its own view — the over-the-shoulder framing the whole rig is for.
        val r = Doctor.rightOf(orbit + PI)
        eye.set(
            pivot.x + offset.x + r.x * SHOULDER_OFFSET,
            pivot.y + offset.y,
            pivot.z + offset.z + r.z * SHOULDER_OFFSET
        )
        pivot.set(pivot.x + r.x * SHOULDER_OFFSET, pivot.y, pivot.z + r.z * SHOULDER_OFFSET)
        if (flight.shake > 1e-3f) {
            // Rough, high-frequency, and strongest at the two ends of a
            // journey. Applied to the camera rather than the room because
            // shaking the room would shake the portal with it.
            val a = flight.shake * 0.055f
            eye.set(
                eye.x + sin(time * 37.1f) * a,
                eye.y + sin(time * 43.7f) * a,
                eye.z + sin(time * 31.3f) * a
            )
        }
        view.setLookAt(eye, pivot, Vec3(0f, 1f, 0f))
        proj.setPerspective(FOV, width.toFloat() / height, current.near, current.far)
        viewProj.set(proj).mul(view)
    }

    /**
     * Step through the doorway.
     *
     * Tested against the plane the movement crossed rather than where it ended
     * up, so a long step cannot tunnel past the threshold. The camera's offset
     * from the pivot is carried through the same transform and the orbit angle
     * re-derived from it, which is what stops the view snapping round as you
     * cross — you walk out of the ship facing the way you were already facing.
     */
    private fun crossPortalIfNeeded() {
        val portal = current.portal ?: return
        if (doorsOpen <= 0.02f) return
        if (!portal.crossed(prevPivot, pivot)) return

        // Carry the Doctor across, not just the camera: he is the thing that
        // walked through the door.
        portal.transformPoint(loco.position, tmpV)
        loco.position.set(tmpV)
        portal.transformPoint(pivot, tmpV)
        pivot.set(tmpV)

        val cp = cos(pitch)
        offset.set(sin(orbit) * cp, sin(pitch), cos(orbit) * cp)
        portal.transformDirection(offset, tmpV)
        orbit = atan2(tmpV.x, tmpV.z)

        current = if (current === interior) exterior else interior
        loco.apply(skel, reachR = reachTarget())
        poseCharacter()
        prevPivot.set(pivot)
    }

    /**
     * The control the Doctor is reaching for, if any.
     *
     * Only ever inside the ship, and only when he is close enough that reaching
     * does not turn into leaning across the room.
     */
    /**
     * Tries to take hold of a control at a screen position.
     *
     * Must run on the render thread — it needs this frame's view-projection,
     * which is why the surface queues it rather than calling straight in.
     */
    fun tryGrab(x: Float, y: Float): Boolean {
        if (!ready || current !== interior) return false
        return interaction.press(console.controls, x, y, viewProj, width, height)
    }

    private fun reachTarget(): Vec3? {
        if (current !== interior) return null
        // A held control is where the hand belongs, above anything else.
        interaction.held?.let { return it.pivot }
        val d = kotlin.math.sqrt(loco.position.x * loco.position.x + loco.position.z * loco.position.z)
        if (d > 1.75f || d < 0.4f) return null
        // The nearest point on the console rim, at panel height.
        val k = 1.28f / d
        return tmpReach.set(loco.position.x * k, 1.06f, loco.position.z * k)
    }

    fun dispose() {
        for (s in listOf(interior, exterior)) {
            for (d in s.opaque) d.mesh.dispose()
            for (d in s.transparent) d.mesh.dispose()
            for (d in s.nearOnly) d.mesh.dispose()
            s.opaque.clear(); s.transparent.clear(); s.nearOnly.clear()
        }
        for (d in character) d.mesh.dispose()
        character.clear()
        apertureInterior?.dispose(); apertureExterior?.dispose()
        pbr?.dispose(); depthOnly?.dispose(); farDepth?.dispose()
        bright?.dispose(); blur?.dispose(); composite?.dispose()
        hdr?.dispose(); bloomA?.dispose(); bloomB?.dispose(); shadow?.dispose(); quad?.dispose()
    }

    companion object {
        const val MAX_LIGHTS = 24
        val FOV = 52f * DEG
        /** Where the camera looks on the figure — sternum, not navel. */
        const val CHEST_HEIGHT = 1.32f
        /** Lateral offset for the over-the-shoulder framing. */
        const val SHOULDER_OFFSET = 0.30f
    }
}
