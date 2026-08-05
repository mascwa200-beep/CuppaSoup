package com.cuppasoup.tardis.gl

import android.opengl.GLES30
import android.util.Log
import com.cuppasoup.tardis.mesh.MeshData
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer

private const val TAG = "TardisGL"

/** A compiled, linked program with a uniform-location cache. */
class GlProgram(vertexSrc: String, fragmentSrc: String, val name: String = "program") {

    val id: Int = GLES30.glCreateProgram()
    private val locations = HashMap<String, Int>()

    init {
        val vs = compile(GLES30.GL_VERTEX_SHADER, vertexSrc, "$name.vert")
        val fs = compile(GLES30.GL_FRAGMENT_SHADER, fragmentSrc, "$name.frag")
        GLES30.glAttachShader(id, vs)
        GLES30.glAttachShader(id, fs)
        GLES30.glLinkProgram(id)
        val status = IntArray(1)
        GLES30.glGetProgramiv(id, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(id)
            Log.e(TAG, "link failed for $name: $log")
            throw RuntimeException("link failed for $name: $log")
        }
        // The shader objects are no longer needed once linked.
        GLES30.glDetachShader(id, vs); GLES30.glDeleteShader(vs)
        GLES30.glDetachShader(id, fs); GLES30.glDeleteShader(fs)
    }

    private fun compile(type: Int, src: String, label: String): Int {
        val s = GLES30.glCreateShader(type)
        GLES30.glShaderSource(s, src)
        GLES30.glCompileShader(s)
        val status = IntArray(1)
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(s)
            Log.e(TAG, "compile failed for $label: $log")
            throw RuntimeException("compile failed for $label: $log")
        }
        return s
    }

    fun use() = GLES30.glUseProgram(id)

    fun loc(uniform: String): Int = locations.getOrPut(uniform) {
        GLES30.glGetUniformLocation(id, uniform)
    }

    fun set(u: String, v: Float) { val l = loc(u); if (l >= 0) GLES30.glUniform1f(l, v) }
    fun set(u: String, v: Int) { val l = loc(u); if (l >= 0) GLES30.glUniform1i(l, v) }
    fun set(u: String, x: Float, y: Float) { val l = loc(u); if (l >= 0) GLES30.glUniform2f(l, x, y) }
    fun set(u: String, x: Float, y: Float, z: Float) { val l = loc(u); if (l >= 0) GLES30.glUniform3f(l, x, y, z) }
    fun setMat4(u: String, m: FloatArray) { val l = loc(u); if (l >= 0) GLES30.glUniformMatrix4fv(l, 1, false, m, 0) }
    fun setMat3(u: String, m: FloatArray) { val l = loc(u); if (l >= 0) GLES30.glUniformMatrix3fv(l, 1, false, m, 0) }
    fun setVec4Array(u: String, data: FloatArray, count: Int) {
        val l = loc(u); if (l >= 0) GLES30.glUniform4fv(l, count, data, 0)
    }

    fun dispose() = GLES30.glDeleteProgram(id)
}

/**
 * Interleaved vertex buffer plus index buffer, wrapped in a VAO.
 *
 * Layout matches the PBR vertex shader: position, normal, tangent(4), uv —
 * 12 floats, 48 bytes per vertex.
 */
class GlMesh(data: MeshData) {

    private val vao = IntArray(1)
    private val buffers = IntArray(2)
    val indexCount = data.indices.size

    init {
        val vc = data.vertexCount
        val interleaved = FloatArray(vc * 12)
        for (i in 0 until vc) {
            val o = i * 12
            interleaved[o] = data.positions[i * 3]
            interleaved[o + 1] = data.positions[i * 3 + 1]
            interleaved[o + 2] = data.positions[i * 3 + 2]
            interleaved[o + 3] = data.normals[i * 3]
            interleaved[o + 4] = data.normals[i * 3 + 1]
            interleaved[o + 5] = data.normals[i * 3 + 2]
            interleaved[o + 6] = data.tangents[i * 4]
            interleaved[o + 7] = data.tangents[i * 4 + 1]
            interleaved[o + 8] = data.tangents[i * 4 + 2]
            interleaved[o + 9] = data.tangents[i * 4 + 3]
            interleaved[o + 10] = data.uvs[i * 2]
            interleaved[o + 11] = data.uvs[i * 2 + 1]
        }
        val vb: FloatBuffer = ByteBuffer.allocateDirect(interleaved.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()
        vb.put(interleaved).position(0)
        val ib: IntBuffer = ByteBuffer.allocateDirect(data.indices.size * 4)
            .order(ByteOrder.nativeOrder()).asIntBuffer()
        ib.put(data.indices).position(0)

        GLES30.glGenVertexArrays(1, vao, 0)
        GLES30.glGenBuffers(2, buffers, 0)
        GLES30.glBindVertexArray(vao[0])
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, buffers[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, interleaved.size * 4, vb, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, buffers[1])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, data.indices.size * 4, ib, GLES30.GL_STATIC_DRAW)

        val stride = 12 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, stride, 6 * 4)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 2, GLES30.GL_FLOAT, false, stride, 10 * 4)
        GLES30.glBindVertexArray(0)
    }

    fun draw() {
        GLES30.glBindVertexArray(vao[0])
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
    }

    fun dispose() {
        GLES30.glDeleteBuffers(2, buffers, 0)
        GLES30.glDeleteVertexArrays(1, vao, 0)
    }
}

/** An off-screen target. HDR when [halfFloat], plain depth when colour is not wanted. */
/**
 * An offscreen render target.
 *
 * [stencil] is not cosmetic. Every 3D pass in this game renders into one of
 * these rather than into the default framebuffer, so the stencil bits
 * requested from EGL never come into it — the portal pass masks against *this*
 * attachment. Asking for stencil swaps the plain depth texture for a packed
 * `GL_DEPTH24_STENCIL8`, which is a required renderable format in ES 3.0.
 */
class GlTarget(
    val width: Int,
    val height: Int,
    halfFloat: Boolean,
    depth: Boolean,
    colour: Boolean = true,
    stencil: Boolean = false
) {

    val fbo = IntArray(1)
    val colourTex = IntArray(1)
    val depthTex = IntArray(1)
    /** False when a half-float target was requested but the device refused it. */
    var isHdr = false
        private set

    init {
        GLES30.glGenFramebuffers(1, fbo, 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo[0])
        if (colour) {
            GLES30.glGenTextures(1, colourTex, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, colourTex[0])
            val internal = if (halfFloat) GLES30.GL_RGBA16F else GLES30.GL_RGBA8
            val type = if (halfFloat) GLES30.GL_HALF_FLOAT else GLES30.GL_UNSIGNED_BYTE
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, internal, width, height, 0, GLES30.GL_RGBA, type, null)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glFramebufferTexture2D(
                GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, colourTex[0], 0
            )
            // The PBR shader also writes a velocity output at location 1 for
            // the motion-blur/TAA pass. This target has no second attachment,
            // so map that output to NONE explicitly rather than leaving it to
            // driver discretion.
            GLES30.glDrawBuffers(2, intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_NONE), 0)
        } else {
            GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0)
            GLES30.glReadBuffer(GLES30.GL_NONE)
        }
        if (depth) {
            GLES30.glGenTextures(1, depthTex, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depthTex[0])
            if (stencil) {
                GLES30.glTexImage2D(
                    GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH24_STENCIL8, width, height, 0,
                    GLES30.GL_DEPTH_STENCIL, GLES30.GL_UNSIGNED_INT_24_8, null
                )
            } else {
                GLES30.glTexImage2D(
                    GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, width, height, 0,
                    GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null
                )
            }
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glFramebufferTexture2D(
                GLES30.GL_FRAMEBUFFER,
                if (stencil) GLES30.GL_DEPTH_STENCIL_ATTACHMENT else GLES30.GL_DEPTH_ATTACHMENT,
                GLES30.GL_TEXTURE_2D, depthTex[0], 0
            )
        }
        var st = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        isHdr = halfFloat && colour && st == GLES30.GL_FRAMEBUFFER_COMPLETE

        // RGBA16F is only guaranteed colour-renderable from ES 3.2 (or with
        // EXT_color_buffer_half_float). Falling back to RGBA8 costs highlight
        // range, but the alternative on those devices is a black screen.
        if (st != GLES30.GL_FRAMEBUFFER_COMPLETE && halfFloat && colour) {
            Log.w(TAG, "RGBA16F target rejected (status $st); falling back to RGBA8")
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, colourTex[0])
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, width, height, 0,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null
            )
            GLES30.glFramebufferTexture2D(
                GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, colourTex[0], 0
            )
            st = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
            isHdr = false
        }
        if (st != GLES30.GL_FRAMEBUFFER_COMPLETE) Log.e(TAG, "framebuffer incomplete: $st")
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    fun bind() {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo[0])
        GLES30.glViewport(0, 0, width, height)
    }

    fun dispose() {
        GLES30.glDeleteFramebuffers(1, fbo, 0)
        if (colourTex[0] != 0) GLES30.glDeleteTextures(1, colourTex, 0)
        if (depthTex[0] != 0) GLES30.glDeleteTextures(1, depthTex, 0)
    }
}

/** Draws a full-screen triangle with no vertex buffer at all. */
class FullScreenQuad {
    private val vao = IntArray(1)

    init { GLES30.glGenVertexArrays(1, vao, 0) }

    fun draw() {
        GLES30.glBindVertexArray(vao[0])
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
    }

    fun dispose() = GLES30.glDeleteVertexArrays(1, vao, 0)
}
