package com.cuppasoup.tardis.math

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

const val PI = 3.14159265358979323846f
const val TAU = PI * 2f
const val DEG = PI / 180f

fun clamp(v: Float, lo: Float, hi: Float): Float = if (v < lo) lo else if (v > hi) hi else v
fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
fun saturate(v: Float): Float = clamp(v, 0f, 1f)

/** Smooth Hermite step, the workhorse of every easing curve in here. */
fun smoothstep(e0: Float, e1: Float, x: Float): Float {
    val t = saturate((x - e0) / (e1 - e0))
    return t * t * (3f - 2f * t)
}

/**
 * Mutable 3-vector.
 *
 * Deliberately mutable with in-place operators: the renderer touches these
 * thousands of times a frame and allocation on the render thread is how you
 * get a GC pause in the middle of a camera move.
 */
class Vec3(@JvmField var x: Float = 0f, @JvmField var y: Float = 0f, @JvmField var z: Float = 0f) {

    constructor(s: Float) : this(s, s, s)
    constructor(o: Vec3) : this(o.x, o.y, o.z)

    fun set(x: Float, y: Float, z: Float): Vec3 { this.x = x; this.y = y; this.z = z; return this }
    fun set(o: Vec3): Vec3 = set(o.x, o.y, o.z)
    fun copy(): Vec3 = Vec3(x, y, z)

    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    operator fun times(o: Vec3) = Vec3(x * o.x, y * o.y, z * o.z)
    operator fun div(s: Float) = Vec3(x / s, y / s, z / s)
    operator fun unaryMinus() = Vec3(-x, -y, -z)

    fun addI(o: Vec3): Vec3 { x += o.x; y += o.y; z += o.z; return this }
    fun subI(o: Vec3): Vec3 { x -= o.x; y -= o.y; z -= o.z; return this }
    fun mulI(s: Float): Vec3 { x *= s; y *= s; z *= s; return this }
    fun maddI(o: Vec3, s: Float): Vec3 { x += o.x * s; y += o.y * s; z += o.z * s; return this }

    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun length(): Float = sqrt(x * x + y * y + z * z)
    fun lengthSq(): Float = x * x + y * y + z * z
    fun distance(o: Vec3): Float {
        val dx = x - o.x; val dy = y - o.y; val dz = z - o.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    fun normalise(): Vec3 {
        val l = length()
        if (l > 1e-9f) { x /= l; y /= l; z /= l }
        return this
    }

    fun normalised(): Vec3 = copy().normalise()

    fun lerpI(o: Vec3, t: Float): Vec3 {
        x += (o.x - x) * t; y += (o.y - y) * t; z += (o.z - z) * t
        return this
    }

    fun minI(o: Vec3): Vec3 { x = min(x, o.x); y = min(y, o.y); z = min(z, o.z); return this }
    fun maxI(o: Vec3): Vec3 { x = max(x, o.x); y = max(y, o.y); z = max(z, o.z); return this }

    override fun toString(): String = "($x, $y, $z)"

    companion object {
        fun zero() = Vec3(0f, 0f, 0f)
        fun one() = Vec3(1f, 1f, 1f)
        fun up() = Vec3(0f, 1f, 0f)
        fun lerp(a: Vec3, b: Vec3, t: Float) = Vec3(
            a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t
        )
    }
}

/**
 * Column-major 4x4, laid out exactly as OpenGL wants it so a matrix can be
 * handed to glUniformMatrix4fv with no transpose and no copy.
 *
 * m[column * 4 + row].
 */
class Mat4 {

    @JvmField val m = FloatArray(16)

    init { identity() }

    fun identity(): Mat4 {
        java.util.Arrays.fill(m, 0f)
        m[0] = 1f; m[5] = 1f; m[10] = 1f; m[15] = 1f
        return this
    }

    fun set(o: Mat4): Mat4 { System.arraycopy(o.m, 0, m, 0, 16); return this }
    fun copy(): Mat4 = Mat4().set(this)

    fun setTranslation(x: Float, y: Float, z: Float): Mat4 {
        identity(); m[12] = x; m[13] = y; m[14] = z; return this
    }

    fun setScale(x: Float, y: Float, z: Float): Mat4 {
        identity(); m[0] = x; m[5] = y; m[10] = z; return this
    }

    fun setRotationX(a: Float): Mat4 {
        identity()
        val c = cos(a); val s = sin(a)
        m[5] = c; m[6] = s; m[9] = -s; m[10] = c
        return this
    }

    fun setRotationY(a: Float): Mat4 {
        identity()
        val c = cos(a); val s = sin(a)
        m[0] = c; m[2] = -s; m[8] = s; m[10] = c
        return this
    }

    fun setRotationZ(a: Float): Mat4 {
        identity()
        val c = cos(a); val s = sin(a)
        m[0] = c; m[1] = s; m[4] = -s; m[5] = c
        return this
    }

    /** Rotation about an arbitrary normalised axis (Rodrigues). */
    fun setAxisAngle(ax: Float, ay: Float, az: Float, angle: Float): Mat4 {
        identity()
        val c = cos(angle); val s = sin(angle); val t = 1f - c
        m[0] = t * ax * ax + c;      m[1] = t * ax * ay + s * az; m[2] = t * ax * az - s * ay
        m[4] = t * ax * ay - s * az; m[5] = t * ay * ay + c;      m[6] = t * ay * az + s * ax
        m[8] = t * ax * az + s * ay; m[9] = t * ay * az - s * ax; m[10] = t * az * az + c
        return this
    }

    /** this = this * o */
    fun mul(o: Mat4): Mat4 {
        val r = FloatArray(16)
        for (c in 0 until 4) {
            val o0 = o.m[c * 4]; val o1 = o.m[c * 4 + 1]
            val o2 = o.m[c * 4 + 2]; val o3 = o.m[c * 4 + 3]
            for (row in 0 until 4) {
                r[c * 4 + row] = m[row] * o0 + m[4 + row] * o1 + m[8 + row] * o2 + m[12 + row] * o3
            }
        }
        System.arraycopy(r, 0, m, 0, 16)
        return this
    }

    fun translate(x: Float, y: Float, z: Float): Mat4 = mul(TMP1.setTranslation(x, y, z))
    fun scale(x: Float, y: Float, z: Float): Mat4 = mul(TMP1.setScale(x, y, z))
    fun scale(s: Float): Mat4 = mul(TMP1.setScale(s, s, s))
    fun rotateX(a: Float): Mat4 = mul(TMP1.setRotationX(a))
    fun rotateY(a: Float): Mat4 = mul(TMP1.setRotationY(a))
    fun rotateZ(a: Float): Mat4 = mul(TMP1.setRotationZ(a))
    fun rotateAxis(ax: Float, ay: Float, az: Float, a: Float): Mat4 = mul(TMP1.setAxisAngle(ax, ay, az, a))

    fun transformPoint(v: Vec3, out: Vec3 = Vec3()): Vec3 = out.set(
        m[0] * v.x + m[4] * v.y + m[8] * v.z + m[12],
        m[1] * v.x + m[5] * v.y + m[9] * v.z + m[13],
        m[2] * v.x + m[6] * v.y + m[10] * v.z + m[14]
    )

    fun transformDirection(v: Vec3, out: Vec3 = Vec3()): Vec3 = out.set(
        m[0] * v.x + m[4] * v.y + m[8] * v.z,
        m[1] * v.x + m[5] * v.y + m[9] * v.z,
        m[2] * v.x + m[6] * v.y + m[10] * v.z
    )

    fun setPerspective(fovYRadians: Float, aspect: Float, near: Float, far: Float): Mat4 {
        java.util.Arrays.fill(m, 0f)
        val f = 1f / tan(fovYRadians * 0.5f)
        m[0] = f / aspect
        m[5] = f
        m[10] = (far + near) / (near - far)
        m[11] = -1f
        m[14] = (2f * far * near) / (near - far)
        return this
    }

    fun setOrtho(l: Float, r: Float, b: Float, t: Float, n: Float, f: Float): Mat4 {
        identity()
        m[0] = 2f / (r - l)
        m[5] = 2f / (t - b)
        m[10] = -2f / (f - n)
        m[12] = -(r + l) / (r - l)
        m[13] = -(t + b) / (t - b)
        m[14] = -(f + n) / (f - n)
        return this
    }

    fun setLookAt(eye: Vec3, target: Vec3, up: Vec3): Mat4 {
        val fz = (target - eye).normalise()
        val fx = fz.cross(up).normalise()
        // Guard the degenerate case where the camera looks straight up the
        // world axis; without this the basis collapses and the view flips.
        if (fx.lengthSq() < 1e-8f) fx.set(1f, 0f, 0f)
        val fy = fx.cross(fz)
        identity()
        m[0] = fx.x; m[4] = fx.y; m[8] = fx.z
        m[1] = fy.x; m[5] = fy.y; m[9] = fy.z
        m[2] = -fz.x; m[6] = -fz.y; m[10] = -fz.z
        m[12] = -fx.dot(eye)
        m[13] = -fy.dot(eye)
        m[14] = fz.dot(eye)
        return this
    }

    /** General inverse. Used for view->world and the TAA reprojection matrices. */
    fun invert(): Mat4 {
        val a = m
        val inv = FloatArray(16)
        inv[0] = a[5]*a[10]*a[15] - a[5]*a[11]*a[14] - a[9]*a[6]*a[15] + a[9]*a[7]*a[14] + a[13]*a[6]*a[11] - a[13]*a[7]*a[10]
        inv[4] = -a[4]*a[10]*a[15] + a[4]*a[11]*a[14] + a[8]*a[6]*a[15] - a[8]*a[7]*a[14] - a[12]*a[6]*a[11] + a[12]*a[7]*a[10]
        inv[8] = a[4]*a[9]*a[15] - a[4]*a[11]*a[13] - a[8]*a[5]*a[15] + a[8]*a[7]*a[13] + a[12]*a[5]*a[11] - a[12]*a[7]*a[9]
        inv[12] = -a[4]*a[9]*a[14] + a[4]*a[10]*a[13] + a[8]*a[5]*a[14] - a[8]*a[6]*a[13] - a[12]*a[5]*a[10] + a[12]*a[6]*a[9]
        inv[1] = -a[1]*a[10]*a[15] + a[1]*a[11]*a[14] + a[9]*a[2]*a[15] - a[9]*a[3]*a[14] - a[13]*a[2]*a[11] + a[13]*a[3]*a[10]
        inv[5] = a[0]*a[10]*a[15] - a[0]*a[11]*a[14] - a[8]*a[2]*a[15] + a[8]*a[3]*a[14] + a[12]*a[2]*a[11] - a[12]*a[3]*a[10]
        inv[9] = -a[0]*a[9]*a[15] + a[0]*a[11]*a[13] + a[8]*a[1]*a[15] - a[8]*a[3]*a[13] - a[12]*a[1]*a[11] + a[12]*a[3]*a[9]
        inv[13] = a[0]*a[9]*a[14] - a[0]*a[10]*a[13] - a[8]*a[1]*a[14] + a[8]*a[2]*a[13] + a[12]*a[1]*a[10] - a[12]*a[2]*a[9]
        inv[2] = a[1]*a[6]*a[15] - a[1]*a[7]*a[14] - a[5]*a[2]*a[15] + a[5]*a[3]*a[14] + a[13]*a[2]*a[7] - a[13]*a[3]*a[6]
        inv[6] = -a[0]*a[6]*a[15] + a[0]*a[7]*a[14] + a[4]*a[2]*a[15] - a[4]*a[3]*a[14] - a[12]*a[2]*a[7] + a[12]*a[3]*a[6]
        inv[10] = a[0]*a[5]*a[15] - a[0]*a[7]*a[13] - a[4]*a[1]*a[15] + a[4]*a[3]*a[13] + a[12]*a[1]*a[7] - a[12]*a[3]*a[5]
        inv[14] = -a[0]*a[5]*a[14] + a[0]*a[6]*a[13] + a[4]*a[1]*a[14] - a[4]*a[2]*a[13] - a[12]*a[1]*a[6] + a[12]*a[2]*a[5]
        inv[3] = -a[1]*a[6]*a[11] + a[1]*a[7]*a[10] + a[5]*a[2]*a[11] - a[5]*a[3]*a[10] - a[9]*a[2]*a[7] + a[9]*a[3]*a[6]
        inv[7] = a[0]*a[6]*a[11] - a[0]*a[7]*a[10] - a[4]*a[2]*a[11] + a[4]*a[3]*a[10] + a[8]*a[2]*a[7] - a[8]*a[3]*a[6]
        inv[11] = -a[0]*a[5]*a[11] + a[0]*a[7]*a[9] + a[4]*a[1]*a[11] - a[4]*a[3]*a[9] - a[8]*a[1]*a[7] + a[8]*a[3]*a[5]
        inv[15] = a[0]*a[5]*a[10] - a[0]*a[6]*a[9] - a[4]*a[1]*a[10] + a[4]*a[2]*a[9] + a[8]*a[1]*a[6] - a[8]*a[2]*a[5]

        var det = a[0]*inv[0] + a[1]*inv[4] + a[2]*inv[8] + a[3]*inv[12]
        if (abs(det) < 1e-12f) return identity()
        det = 1f / det
        for (i in 0 until 16) m[i] = inv[i] * det
        return this
    }

    /**
     * Inverse-transpose of the upper 3x3, written into a 9-float array in
     * column-major order for the normal matrix uniform. Non-uniform scale on
     * the console parts makes this mandatory — without it the bevels shade
     * wrong.
     *
     * The transpose matters as much as the inverse. For a pure rotation the
     * inverse-transpose is the rotation itself; leave the transpose off and
     * every normal on a turned part is rotated the opposite way to the part,
     * which lights it from the wrong side. That is exactly what this did until
     * a test compared it with [transformDirection].
     */
    fun normalMatrix(out: FloatArray) {
        val a00 = m[0]; val a01 = m[1]; val a02 = m[2]
        val a10 = m[4]; val a11 = m[5]; val a12 = m[6]
        val a20 = m[8]; val a21 = m[9]; val a22 = m[10]
        val b01 = a22 * a11 - a12 * a21
        val b11 = -a22 * a10 + a12 * a20
        val b21 = a21 * a10 - a11 * a20
        var det = a00 * b01 + a01 * b11 + a02 * b21
        if (abs(det) < 1e-12f) {
            out[0] = 1f; out[1] = 0f; out[2] = 0f
            out[3] = 0f; out[4] = 1f; out[5] = 0f
            out[6] = 0f; out[7] = 0f; out[8] = 1f
            return
        }
        det = 1f / det
        // The inverse, laid down transposed.
        out[0] = b01 * det
        out[3] = (-a22 * a01 + a02 * a21) * det
        out[6] = (a12 * a01 - a02 * a11) * det
        out[1] = b11 * det
        out[4] = (a22 * a00 - a02 * a20) * det
        out[7] = (-a12 * a00 + a02 * a10) * det
        out[2] = b21 * det
        out[5] = (-a21 * a00 + a01 * a20) * det
        out[8] = (a11 * a00 - a01 * a10) * det
    }

    companion object {
        private val TMP1 = Mat4()
    }
}

/** Unit quaternion, for camera orientation and any rotation that gets blended. */
class Quat(@JvmField var x: Float = 0f, @JvmField var y: Float = 0f, @JvmField var z: Float = 0f, @JvmField var w: Float = 1f) {

    fun setAxisAngle(axis: Vec3, angle: Float): Quat {
        val h = angle * 0.5f
        val s = sin(h)
        x = axis.x * s; y = axis.y * s; z = axis.z * s; w = cos(h)
        return this
    }

    fun normalise(): Quat {
        val l = sqrt(x * x + y * y + z * z + w * w)
        if (l > 1e-9f) { x /= l; y /= l; z /= l; w /= l }
        return this
    }

    fun toMatrix(out: Mat4): Mat4 {
        out.identity()
        val xx = x * x; val yy = y * y; val zz = z * z
        val xy = x * y; val xz = x * z; val yz = y * z
        val wx = w * x; val wy = w * y; val wz = w * z
        out.m[0] = 1f - 2f * (yy + zz); out.m[1] = 2f * (xy + wz);      out.m[2] = 2f * (xz - wy)
        out.m[4] = 2f * (xy - wz);      out.m[5] = 1f - 2f * (xx + zz); out.m[6] = 2f * (yz + wx)
        out.m[8] = 2f * (xz + wy);      out.m[9] = 2f * (yz - wx);      out.m[10] = 1f - 2f * (xx + yy)
        return out
    }

    companion object {
        /** Shortest-arc spherical interpolation. Cinematic camera moves depend on it. */
        fun slerp(a: Quat, b: Quat, t: Float, out: Quat): Quat {
            var bx = b.x; var by = b.y; var bz = b.z; var bw = b.w
            var d = a.x * bx + a.y * by + a.z * bz + a.w * bw
            if (d < 0f) { d = -d; bx = -bx; by = -by; bz = -bz; bw = -bw }
            if (d > 0.9995f) {
                out.x = lerp(a.x, bx, t); out.y = lerp(a.y, by, t)
                out.z = lerp(a.z, bz, t); out.w = lerp(a.w, bw, t)
                return out.normalise()
            }
            val theta = acos(clamp(d, -1f, 1f))
            val sinTheta = sin(theta)
            val wa = sin((1f - t) * theta) / sinTheta
            val wb = sin(t * theta) / sinTheta
            out.x = a.x * wa + bx * wb; out.y = a.y * wa + by * wb
            out.z = a.z * wa + bz * wb; out.w = a.w * wa + bw * wb
            return out
        }
    }
}

/** Axis-aligned bounds, used for frustum culling and for fitting shadow maps. */
class Aabb {
    @JvmField val min = Vec3(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE)
    @JvmField val max = Vec3(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)

    fun reset(): Aabb {
        min.set(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE)
        max.set(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        return this
    }

    fun grow(x: Float, y: Float, z: Float): Aabb {
        if (x < min.x) min.x = x; if (y < min.y) min.y = y; if (z < min.z) min.z = z
        if (x > max.x) max.x = x; if (y > max.y) max.y = y; if (z > max.z) max.z = z
        return this
    }

    fun grow(v: Vec3): Aabb = grow(v.x, v.y, v.z)

    fun centre(out: Vec3 = Vec3()): Vec3 =
        out.set((min.x + max.x) * 0.5f, (min.y + max.y) * 0.5f, (min.z + max.z) * 0.5f)

    fun radius(): Float {
        val dx = (max.x - min.x) * 0.5f
        val dy = (max.y - min.y) * 0.5f
        val dz = (max.z - min.z) * 0.5f
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    val isValid: Boolean get() = max.x >= min.x
}
