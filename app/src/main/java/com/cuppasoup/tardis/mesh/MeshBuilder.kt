package com.cuppasoup.tardis.mesh

import com.cuppasoup.tardis.math.Aabb
import com.cuppasoup.tardis.math.Mat4
import com.cuppasoup.tardis.math.PI
import com.cuppasoup.tardis.math.TAU
import com.cuppasoup.tardis.math.Vec3
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Growable primitive arrays. Kotlin's ArrayList<Float> boxes; a console has a lot of vertices. */
class FloatBuf(capacity: Int = 4096) {
    var a = FloatArray(capacity)
        private set
    var n = 0
        private set

    fun add(v: Float) {
        if (n == a.size) a = a.copyOf(a.size * 2)
        a[n++] = v
    }

    fun add(x: Float, y: Float) { add(x); add(y) }
    fun add(x: Float, y: Float, z: Float) { add(x); add(y); add(z) }
    fun add(x: Float, y: Float, z: Float, w: Float) { add(x); add(y); add(z); add(w) }
    operator fun get(i: Int): Float = a[i]
    operator fun set(i: Int, v: Float) { a[i] = v }
    fun toArray(): FloatArray = a.copyOf(n)
    fun clear() { n = 0 }
}

class IntBuf(capacity: Int = 4096) {
    var a = IntArray(capacity)
        private set
    var n = 0
        private set

    fun add(v: Int) {
        if (n == a.size) a = a.copyOf(a.size * 2)
        a[n++] = v
    }

    fun add(x: Int, y: Int, z: Int) { add(x); add(y); add(z) }
    operator fun get(i: Int): Int = a[i]
    fun toArray(): IntArray = a.copyOf(n)
    fun clear() { n = 0 }
}

/** A 2D point on a lathe profile, with a flag for whether the seam is hard. */
class ProfilePoint(
    @JvmField val r: Float,
    @JvmField val y: Float,
    /** True when this vertex starts a new smoothing group — gives crisp machined edges. */
    @JvmField val hard: Boolean = false
)

/**
 * Finished geometry for one material.
 *
 * Interleaving happens later, in the GL layer; keeping the streams separate here
 * makes the builder operations (welding, tangent generation, recomputing
 * normals) far simpler to write correctly.
 */
class MeshData(
    val positions: FloatArray,
    val normals: FloatArray,
    val tangents: FloatArray,
    val uvs: FloatArray,
    val indices: IntArray
) {
    val vertexCount: Int get() = positions.size / 3
    val triangleCount: Int get() = indices.size / 3

    val bounds: Aabb by lazy {
        val b = Aabb()
        var i = 0
        while (i < positions.size) {
            b.grow(positions[i], positions[i + 1], positions[i + 2])
            i += 3
        }
        b
    }
}

/**
 * Builds meshes in code, OpenSCAD-style, with a transform stack.
 *
 * Everything visible in this game is authored through here: there are no model
 * files. A lathe with a hand-written profile is how you get a knurled brass
 * knob with a chamfered collar and a machined groove, and it costs a few dozen
 * bytes of source rather than a megabyte of FBX.
 */
class MeshBuilder {

    private val pos = FloatBuf()
    private val nrm = FloatBuf()
    private val uv = FloatBuf(2048)
    private val idx = IntBuf()

    private val stack = ArrayList<Mat4>()
    private var xf = Mat4()

    private val tmpA = Vec3()
    private val tmpB = Vec3()

    // ------------------------------------------------------------- transform

    fun push(): MeshBuilder { stack.add(xf.copy()); return this }

    fun pop(): MeshBuilder {
        if (stack.isNotEmpty()) xf = stack.removeAt(stack.size - 1)
        return this
    }

    fun loadIdentity(): MeshBuilder { xf.identity(); return this }

    /**
     * Adopts an externally owned transform. Lets one shared transform stack
     * drive several builders at once, which is how a single authoring pass can
     * emit brass, glass and bakelite into separate meshes without having to
     * keep three stacks in step by hand.
     */
    fun setTransform(m: Mat4): MeshBuilder { xf.set(m); return this }

    fun currentTransform(): Mat4 = xf
    fun translate(x: Float, y: Float, z: Float): MeshBuilder { xf.translate(x, y, z); return this }
    fun rotateX(a: Float): MeshBuilder { xf.rotateX(a); return this }
    fun rotateY(a: Float): MeshBuilder { xf.rotateY(a); return this }
    fun rotateZ(a: Float): MeshBuilder { xf.rotateZ(a); return this }
    fun scale(x: Float, y: Float, z: Float): MeshBuilder { xf.scale(x, y, z); return this }
    fun scale(s: Float): MeshBuilder { xf.scale(s, s, s); return this }
    fun mul(m: Mat4): MeshBuilder { xf.mul(m); return this }

    /** Places the current frame at [at] looking along [dir] — used to aim controls at the pilot. */
    fun aim(at: Vec3, dir: Vec3, up: Vec3 = Vec3(0f, 1f, 0f)): MeshBuilder {
        val f = dir.normalised()
        val r = f.cross(up).normalise()
        if (r.lengthSq() < 1e-6f) r.set(1f, 0f, 0f)
        val u = r.cross(f)
        val m = Mat4()
        m.m[0] = r.x; m.m[1] = r.y; m.m[2] = r.z
        m.m[4] = u.x; m.m[5] = u.y; m.m[6] = u.z
        m.m[8] = f.x; m.m[9] = f.y; m.m[10] = f.z
        m.m[12] = at.x; m.m[13] = at.y; m.m[14] = at.z
        xf.mul(m)
        return this
    }

    // ------------------------------------------------------------- emission

    private fun vertex(px: Float, py: Float, pz: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float): Int {
        tmpA.set(px, py, pz)
        xf.transformPoint(tmpA, tmpB)
        pos.add(tmpB.x, tmpB.y, tmpB.z)
        tmpA.set(nx, ny, nz)
        xf.transformDirection(tmpA, tmpB)
        tmpB.normalise()
        nrm.add(tmpB.x, tmpB.y, tmpB.z)
        uv.add(u, v)
        return pos.n / 3 - 1
    }

    private fun tri(a: Int, b: Int, c: Int) { idx.add(a, b, c) }

    private fun quad(a: Int, b: Int, c: Int, d: Int) { idx.add(a, b, c); idx.add(a, c, d) }

    val vertexCount: Int get() = pos.n / 3

    // ------------------------------------------------------------ primitives

    /**
     * Surface of revolution about the Y axis.
     *
     * The single most useful operation in here — every knob, dial, boss,
     * collar, ring, tube and the whole time rotor is a lathe. Profile runs
     * bottom to top in (radius, y). Points flagged `hard` split the normal so
     * chamfers and machined shoulders read crisply instead of smearing.
     */
    fun lathe(
        profile: List<ProfilePoint>,
        segments: Int = 48,
        arcFrom: Float = 0f,
        arcTo: Float = TAU,
        uScale: Float = 1f,
        vScale: Float = 1f
    ): MeshBuilder {
        if (profile.size < 2) return this
        val closed = abs((arcTo - arcFrom) - TAU) < 1e-4f
        val cols = if (closed) segments else segments + 1

        // Arc length along the profile gives a v coordinate that does not
        // stretch over long sections.
        val vs = FloatArray(profile.size)
        var total = 0f
        for (i in 1 until profile.size) {
            val dr = profile[i].r - profile[i - 1].r
            val dy = profile[i].y - profile[i - 1].y
            total += sqrt(dr * dr + dy * dy)
            vs[i] = total
        }
        if (total > 1e-6f) for (i in vs.indices) vs[i] /= total

        // Segment the profile into smoothing groups at hard points.
        val groups = ArrayList<IntArray>()
        var start = 0
        for (i in 1 until profile.size) {
            if (profile[i].hard && i > start) {
                groups.add(intArrayOf(start, i))
                start = i
            }
        }
        groups.add(intArrayOf(start, profile.size - 1))

        for (g in groups) {
            val lo = g[0]
            val hi = g[1]
            val rows = hi - lo + 1
            val base = vertexCount
            for (ri in 0 until rows) {
                val p = profile[lo + ri]
                // Profile tangent, then the normal is that rotated 90 degrees.
                val prev = profile[maxOf(lo, lo + ri - 1)]
                val next = profile[minOf(hi, lo + ri + 1)]
                var tr = next.r - prev.r
                var ty = next.y - prev.y
                val tl = sqrt(tr * tr + ty * ty)
                if (tl > 1e-9f) { tr /= tl; ty /= tl } else { tr = 0f; ty = 1f }
                val nR = ty
                val nY = -tr
                for (ci in 0 until cols) {
                    val t = ci.toFloat() / segments
                    val ang = arcFrom + (arcTo - arcFrom) * t
                    val c = cos(ang)
                    val s = sin(ang)
                    vertex(
                        p.r * c, p.y, p.r * s,
                        nR * c, nY, nR * s,
                        t * uScale, vs[lo + ri] * vScale
                    )
                }
            }
            for (ri in 0 until rows - 1) {
                for (ci in 0 until segments) {
                    val c0 = ci
                    val c1 = if (closed) (ci + 1) % cols else ci + 1
                    val a = base + ri * cols + c0
                    val b = base + ri * cols + c1
                    val cc = base + (ri + 1) * cols + c1
                    val d = base + (ri + 1) * cols + c0
                    // Columns sweep x = cos, z = sin, which is clockwise seen
                    // from above, so the outward-facing order is a, d, cc, b.
                    quad(a, d, cc, b)
                }
            }
        }
        return this
    }

    /** Flat disc in the XZ plane facing +Y (or -Y when [up] is false). */
    fun disc(radius: Float, y: Float, segments: Int = 48, up: Boolean = true, innerRadius: Float = 0f): MeshBuilder {
        val ny = if (up) 1f else -1f
        if (innerRadius <= 1e-5f) {
            val centre = vertex(0f, y, 0f, 0f, ny, 0f, 0.5f, 0.5f)
            val base = vertexCount
            for (i in 0..segments) {
                val t = i.toFloat() / segments
                val ang = t * TAU
                val c = cos(ang); val s = sin(ang)
                vertex(radius * c, y, radius * s, 0f, ny, 0f, 0.5f + 0.5f * c, 0.5f + 0.5f * s)
            }
            for (i in 0 until segments) {
                if (up) tri(centre, base + i + 1, base + i) else tri(centre, base + i, base + i + 1)
            }
        } else {
            val base = vertexCount
            for (i in 0..segments) {
                val t = i.toFloat() / segments
                val ang = t * TAU
                val c = cos(ang); val s = sin(ang)
                vertex(innerRadius * c, y, innerRadius * s, 0f, ny, 0f, t, 0f)
                vertex(radius * c, y, radius * s, 0f, ny, 0f, t, 1f)
            }
            for (i in 0 until segments) {
                val a = base + i * 2
                val b = base + i * 2 + 1
                val c = base + (i + 1) * 2 + 1
                val d = base + (i + 1) * 2
                if (up) quad(a, d, c, b) else quad(a, b, c, d)
            }
        }
        return this
    }

    fun cylinder(radius: Float, height: Float, segments: Int = 32, capTop: Boolean = true, capBottom: Boolean = true): MeshBuilder {
        lathe(listOf(ProfilePoint(radius, -height * 0.5f), ProfilePoint(radius, height * 0.5f)), segments)
        if (capTop) disc(radius, height * 0.5f, segments, true)
        if (capBottom) disc(radius, -height * 0.5f, segments, false)
        return this
    }

    fun cone(r0: Float, r1: Float, height: Float, segments: Int = 32, caps: Boolean = true): MeshBuilder {
        lathe(listOf(ProfilePoint(r0, -height * 0.5f), ProfilePoint(r1, height * 0.5f)), segments)
        if (caps) {
            if (r1 > 1e-5f) disc(r1, height * 0.5f, segments, true)
            if (r0 > 1e-5f) disc(r0, -height * 0.5f, segments, false)
        }
        return this
    }

    /** Box with hard edges and per-face planar UVs. */
    fun box(w: Float, h: Float, d: Float): MeshBuilder {
        val x = w * 0.5f; val y = h * 0.5f; val z = d * 0.5f
        // +X, -X, +Y, -Y, +Z, -Z
        face(Vec3(x, -y, z), Vec3(x, -y, -z), Vec3(x, y, -z), Vec3(x, y, y * 0f + z), Vec3(1f, 0f, 0f))
        face(Vec3(-x, -y, -z), Vec3(-x, -y, z), Vec3(-x, y, z), Vec3(-x, y, -z), Vec3(-1f, 0f, 0f))
        face(Vec3(-x, y, z), Vec3(x, y, z), Vec3(x, y, -z), Vec3(-x, y, -z), Vec3(0f, 1f, 0f))
        face(Vec3(-x, -y, -z), Vec3(x, -y, -z), Vec3(x, -y, z), Vec3(-x, -y, z), Vec3(0f, -1f, 0f))
        face(Vec3(-x, -y, z), Vec3(x, -y, z), Vec3(x, y, z), Vec3(-x, y, z), Vec3(0f, 0f, 1f))
        face(Vec3(x, -y, -z), Vec3(-x, -y, -z), Vec3(-x, y, -z), Vec3(x, y, -z), Vec3(0f, 0f, -1f))
        return this
    }

    /** A single quad with an explicit normal. */
    fun face(a: Vec3, b: Vec3, c: Vec3, d: Vec3, n: Vec3): MeshBuilder {
        val i0 = vertex(a.x, a.y, a.z, n.x, n.y, n.z, 0f, 0f)
        val i1 = vertex(b.x, b.y, b.z, n.x, n.y, n.z, 1f, 0f)
        val i2 = vertex(c.x, c.y, c.z, n.x, n.y, n.z, 1f, 1f)
        val i3 = vertex(d.x, d.y, d.z, n.x, n.y, n.z, 0f, 1f)
        quad(i0, i1, i2, i3)
        return this
    }

    /**
     * Box with rounded, shaded edges.
     *
     * Real objects have no perfectly sharp edges — the highlight that runs
     * along a chamfer is most of what sells metal as metal, so almost every
     * panel and housing in the console uses this rather than [box].
     */
    fun roundedBox(w: Float, h: Float, d: Float, radius: Float, segments: Int = 3): MeshBuilder {
        val seg = maxOf(1, segments)
        val r = minOf(radius, w * 0.5f, h * 0.5f, d * 0.5f)
        val ix = w * 0.5f - r
        val iy = h * 0.5f - r
        val iz = d * 0.5f - r

        // A rounded box is a sphere cut into eight octants and pushed apart.
        // Each quadrant of longitude and each hemisphere of latitude is
        // sampled end to end, so that the samples on a shared boundary exist
        // twice — once per side, at the same angle but with different offsets —
        // and the flat face between them really is flat. Which corner a sample
        // belongs to is taken from its index, never from the sign of a sine,
        // because sin(PI) is not zero in floating point.
        val per = seg + 1
        val cols = 4 * per + 1
        val rows = 2 * per
        val base = vertexCount
        val cornerX = floatArrayOf(ix, -ix, -ix, ix)
        val cornerZ = floatArrayOf(iz, iz, -iz, -iz)
        val quarter = PI * 0.5f

        for (ri in 0 until rows) {
            val lower = ri >= per
            val phi = ((if (lower) 1 else 0) + (ri % per).toFloat() / seg) * quarter
            val oy = if (lower) -iy else iy
            val sp = sin(phi)
            val cp = cos(phi)
            for (ci in 0 until cols) {
                // The last column closes the seam: the first column again, with u = 1.
                val closing = ci == cols - 1
                val q = if (closing) 0 else ci / per
                val theta = if (closing) 0f else (q + (ci % per).toFloat() / seg) * quarter
                val nx = sp * cos(theta)
                val nz = sp * sin(theta)
                vertex(
                    cornerX[q] + nx * r, oy + cp * r, cornerZ[q] + nz * r,
                    nx, cp, nz,
                    ci.toFloat() / (cols - 1), ri.toFloat() / (rows - 1)
                )
            }
        }
        for (ri in 0 until rows - 1) {
            for (ci in 0 until cols - 1) {
                val a = base + ri * cols + ci
                val b = base + ri * cols + ci + 1
                val c = base + (ri + 1) * cols + ci + 1
                val dd = base + (ri + 1) * cols + ci
                quad(a, b, c, dd)
            }
        }

        // The first and last rows are the outlines of the top and bottom
        // faces, not the faces themselves.
        val top = iy + r
        if (ix > 1e-7f && iz > 1e-7f) {
            face(Vec3(-ix, top, iz), Vec3(ix, top, iz), Vec3(ix, top, -iz), Vec3(-ix, top, -iz), Vec3(0f, 1f, 0f))
            face(Vec3(-ix, -top, -iz), Vec3(ix, -top, -iz), Vec3(ix, -top, iz), Vec3(-ix, -top, iz), Vec3(0f, -1f, 0f))
        }
        return this
    }

    fun sphere(radius: Float, rings: Int = 24, segments: Int = 32): MeshBuilder {
        val base = vertexCount
        for (ri in 0..rings) {
            val v = ri.toFloat() / rings
            val phi = v * PI
            // Pin the poles: sin(PI) is a hair below zero in floating point,
            // which would turn the last row inside out by a few nanometres.
            val sp = if (ri == 0 || ri == rings) 0f else sin(phi)
            val cp = if (ri == 0) 1f else if (ri == rings) -1f else cos(phi)
            for (ci in 0..segments) {
                val u = ci.toFloat() / segments
                val theta = u * TAU
                val nx = sp * cos(theta); val ny = cp; val nz = sp * sin(theta)
                vertex(nx * radius, ny * radius, nz * radius, nx, ny, nz, u, v)
            }
        }
        val cols = segments + 1
        for (ri in 0 until rings) for (ci in 0 until segments) {
            val a = base + ri * cols + ci
            val b = base + ri * cols + ci + 1
            val c = base + (ri + 1) * cols + ci + 1
            val d = base + (ri + 1) * cols + ci
            quad(a, b, c, d)
        }
        return this
    }

    fun torus(major: Float, minor: Float, majorSeg: Int = 48, minorSeg: Int = 16, arc: Float = TAU): MeshBuilder {
        val base = vertexCount
        val closed = abs(arc - TAU) < 1e-4f
        val cols = if (closed) majorSeg else majorSeg + 1
        for (i in 0 until cols) {
            val u = i.toFloat() / majorSeg
            val a = u * arc
            val ca = cos(a); val sa = sin(a)
            for (j in 0..minorSeg) {
                val v = j.toFloat() / minorSeg
                val b = v * TAU
                val cb = cos(b); val sb = sin(b)
                val nx = cb * ca; val ny = sb; val nz = cb * sa
                vertex((major + minor * cb) * ca, minor * sb, (major + minor * cb) * sa, nx, ny, nz, u, v)
            }
        }
        val stride = minorSeg + 1
        for (i in 0 until majorSeg) {
            val i0 = i % cols
            val i1 = (i + 1) % cols
            for (j in 0 until minorSeg) {
                val a = base + i0 * stride + j
                val b = base + i1 * stride + j
                val c = base + i1 * stride + j + 1
                val d = base + i0 * stride + j + 1
                quad(a, d, c, b)
            }
        }
        return this
    }

    /**
     * Extrudes a closed 2D polygon (XZ plane) along Y, with optional top and
     * bottom chamfers. This is how the hexagonal console body and its plinth
     * are made.
     *
     * The outline may be listed either way round; it is put in order here.
     * Corners that turn sharply are shaded as arrises, with each wall keeping
     * its own normal, so a square post is lit like a post and not like a
     * column. Gentle turns — the arcs at the corners of a [plate] — are
     * smoothed.
     */
    fun prism(
        poly: List<FloatArray>,
        height: Float,
        chamferTop: Float = 0f,
        chamferBottom: Float = 0f,
        capTop: Boolean = true,
        capBottom: Boolean = true,
        taper: Float = 1f
    ): MeshBuilder {
        val n = poly.size
        if (n < 3) return this
        val pts = ordered(poly)
        val hy = height * 0.5f

        // Rings from bottom to top: (y, inset along the vertex's own radius, scale).
        val ringY = floatArrayOf(-hy, -hy + chamferBottom, hy - chamferTop, hy)
        val ringInset = floatArrayOf(chamferBottom, 0f, 0f, chamferTop)
        val ringScale = floatArrayOf(1f, 1f, taper, taper)

        fun px(ring: Int, i: Int): Float {
            val p = pts[i % n]
            val len = sqrt(p[0] * p[0] + p[1] * p[1]).coerceAtLeast(1e-6f)
            return p[0] * ringScale[ring] - p[0] / len * ringInset[ring]
        }
        fun pz(ring: Int, i: Int): Float {
            val p = pts[i % n]
            val len = sqrt(p[0] * p[0] + p[1] * p[1]).coerceAtLeast(1e-6f)
            return p[1] * ringScale[ring] - p[1] / len * ringInset[ring]
        }

        var perimeter = 0f
        val along = FloatArray(n + 1)
        for (i in 0 until n) {
            val p = pts[i]; val q = pts[(i + 1) % n]
            perimeter += sqrt((q[0] - p[0]) * (q[0] - p[0]) + (q[1] - p[1]) * (q[1] - p[1]))
            along[i + 1] = perimeter
        }
        if (perimeter < 1e-9f) return this

        for (r in 0 until 3) {
            if (abs(ringY[r + 1] - ringY[r]) < 1e-6f && abs(ringInset[r] - ringInset[r + 1]) < 1e-6f) continue
            // The true normal of each wall, from where its corners actually are.
            val wall = Array(n) { i ->
                val ax = px(r, i); val az = pz(r, i)
                val bx = px(r + 1, i); val bz = pz(r + 1, i)
                val cx = px(r + 1, i + 1); val cz = pz(r + 1, i + 1)
                val ux = bx - ax; val uy = ringY[r + 1] - ringY[r]; val uz = bz - az
                val vx = cx - ax; val vy = ringY[r + 1] - ringY[r]; val vz = cz - az
                val g = Vec3(uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx)
                if (g.lengthSq() < 1e-18f) {
                    // A wall of no height (a chamfer that closes to a point): fall
                    // back on the outline's own outward direction.
                    val p = pts[i]; val q = pts[(i + 1) % n]
                    g.set(q[1] - p[1], 0f, -(q[0] - p[0]))
                }
                g.normalise()
            }
            for (i in 0 until n) {
                val prev = wall[(i - 1 + n) % n]
                val here = wall[i]
                val next = wall[(i + 1) % n]
                // Smooth across a corner only where the walls barely turn.
                val nStart = if (prev.dot(here) > 0.866f) (prev + here).normalise() else here
                val nEnd = if (next.dot(here) > 0.866f) (next + here).normalise() else here
                val u0 = along[i] / perimeter
                val u1 = along[i + 1] / perimeter
                val a = vertex(px(r, i), ringY[r], pz(r, i), nStart.x, nStart.y, nStart.z, u0, r / 3f)
                val b = vertex(px(r + 1, i), ringY[r + 1], pz(r + 1, i), nStart.x, nStart.y, nStart.z, u0, (r + 1) / 3f)
                val c = vertex(px(r + 1, i + 1), ringY[r + 1], pz(r + 1, i + 1), nEnd.x, nEnd.y, nEnd.z, u1, (r + 1) / 3f)
                val d = vertex(px(r, i + 1), ringY[r], pz(r, i + 1), nEnd.x, nEnd.y, nEnd.z, u1, r / 3f)
                quad(a, b, c, d)
            }
        }

        if (capTop) polygonCap(n, hy, true) { i -> floatArrayOf(px(3, i), pz(3, i)) }
        if (capBottom) polygonCap(n, -hy, false) { i -> floatArrayOf(px(0, i), pz(0, i)) }
        return this
    }

    /**
     * Returns the outline in the order the rest of this file assumes: angle
     * increasing from +x towards +z, as [regularPolygon] lists it.
     */
    private fun ordered(poly: List<FloatArray>): List<FloatArray> {
        var twiceArea = 0f
        for (i in poly.indices) {
            val p = poly[i]; val q = poly[(i + 1) % poly.size]
            twiceArea += p[0] * q[1] - q[0] * p[1]
        }
        return if (twiceArea < 0f) poly.reversed() else poly
    }

    /** A fan over an outline already at its final size, facing up or down. */
    private fun polygonCap(n: Int, y: Float, up: Boolean, at: (Int) -> FloatArray) {
        val ny = if (up) 1f else -1f
        var cx = 0f; var cz = 0f; var maxR = 1e-6f
        for (i in 0 until n) {
            val p = at(i)
            cx += p[0]; cz += p[1]
            maxR = maxOf(maxR, sqrt(p[0] * p[0] + p[1] * p[1]))
        }
        cx /= n; cz /= n
        val centre = vertex(cx, y, cz, 0f, ny, 0f, 0.5f + cx / (2f * maxR), 0.5f + cz / (2f * maxR))
        val base = vertexCount
        for (i in 0 until n) {
            val p = at(i)
            vertex(p[0], y, p[1], 0f, ny, 0f, 0.5f + p[0] / (2f * maxR), 0.5f + p[1] / (2f * maxR))
        }
        for (i in 0 until n) {
            val a = base + i
            val b = base + (i + 1) % n
            // The outline runs clockwise seen from above.
            if (up) tri(centre, b, a) else tri(centre, a, b)
        }
    }

    /**
     * A closed frame between two coplanar polygons: top face, outer wall and
     * inner wall. This is what makes a bezel read as a raised rim around a
     * recessed panel rather than a flat plate lying on top of it.
     *
     * Both outlines must have the same number of points and go the same way
     * round. Every wall is flat-shaded.
     */
    fun ring(outer: List<FloatArray>, inner: List<FloatArray>, y0: Float, y1: Float): MeshBuilder {
        val n = minOf(outer.size, inner.size)
        if (n < 3) return this
        var twiceArea = 0f
        for (i in 0 until n) {
            val p = outer[i]; val q = outer[(i + 1) % n]
            twiceArea += p[0] * q[1] - q[0] * p[1]
        }
        val flip = twiceArea < 0f
        fun o(i: Int) = if (flip) outer[(n - (i % n)) % n] else outer[i % n]
        fun v(i: Int) = if (flip) inner[(n - (i % n)) % n] else inner[i % n]

        for (i in 0 until n) {
            val u0 = i.toFloat() / n
            val u1 = (i + 1).toFloat() / n
            val oa = o(i); val ob = o(i + 1)
            val va = v(i); val vb = v(i + 1)

            // Top face.
            val t0 = vertex(oa[0], y1, oa[1], 0f, 1f, 0f, u0, 0f)
            val t1 = vertex(va[0], y1, va[1], 0f, 1f, 0f, u0, 1f)
            val t2 = vertex(vb[0], y1, vb[1], 0f, 1f, 0f, u1, 1f)
            val t3 = vertex(ob[0], y1, ob[1], 0f, 1f, 0f, u1, 0f)
            quad(t0, t1, t2, t3)

            // Outer wall, facing away from the middle.
            var ex = ob[0] - oa[0]; var ez = ob[1] - oa[1]
            var el = sqrt(ex * ex + ez * ez).coerceAtLeast(1e-9f)
            ex /= el; ez /= el
            val w0 = vertex(oa[0], y0, oa[1], ez, 0f, -ex, u0, 0f)
            val w1 = vertex(oa[0], y1, oa[1], ez, 0f, -ex, u0, 1f)
            val w2 = vertex(ob[0], y1, ob[1], ez, 0f, -ex, u1, 1f)
            val w3 = vertex(ob[0], y0, ob[1], ez, 0f, -ex, u1, 0f)
            quad(w0, w1, w2, w3)

            // Inner wall, facing the hole.
            ex = vb[0] - va[0]; ez = vb[1] - va[1]
            el = sqrt(ex * ex + ez * ez).coerceAtLeast(1e-9f)
            ex /= el; ez /= el
            val h0 = vertex(va[0], y0, va[1], -ez, 0f, ex, u0, 0f)
            val h1 = vertex(va[0], y1, va[1], -ez, 0f, ex, u0, 1f)
            val h2 = vertex(vb[0], y1, vb[1], -ez, 0f, ex, u1, 1f)
            val h3 = vertex(vb[0], y0, vb[1], -ez, 0f, ex, u1, 0f)
            quad(h0, h3, h2, h1)
        }
        return this
    }

    /**
     * Sweeps a circular cross-section along a polyline — cables, conduit, the
     * pipework under the console, and the curved struts of the room.
     */
    fun tube(path: List<Vec3>, radius: Float, segments: Int = 12, capEnds: Boolean = true, radiusEnd: Float = -1f): MeshBuilder {
        if (path.size < 2) return this
        val rEnd = if (radiusEnd < 0f) radius else radiusEnd
        val base = vertexCount
        // Arc length along the sweep, normalised by circumference, so texel
        // density along the tube matches density around it.
        val arc = FloatArray(path.size)
        for (i in 1 until path.size) arc[i] = arc[i - 1] + path[i].distance(path[i - 1])
        val circumference = (TAU * ((radius + rEnd) * 0.5f)).coerceAtLeast(1e-4f)
        // Parallel transport a frame along the path to avoid twisting.
        var normal = Vec3(0f, 1f, 0f)
        val firstDir = (path[1] - path[0]).normalise()
        if (abs(firstDir.dot(normal)) > 0.95f) normal = Vec3(1f, 0f, 0f)
        var binormal = firstDir.cross(normal).normalise()
        normal = binormal.cross(firstDir).normalise()

        for (i in path.indices) {
            val prev = path[maxOf(0, i - 1)]
            val next = path[minOf(path.size - 1, i + 1)]
            val dir = (next - prev).normalise()
            // Re-orthogonalise the frame against the new direction.
            binormal = dir.cross(normal).normalise()
            if (binormal.lengthSq() < 1e-6f) binormal = dir.cross(Vec3(1f, 0f, 0f)).normalise()
            normal = binormal.cross(dir).normalise()
            val t = i.toFloat() / (path.size - 1)
            val vCoord = arc[i] / circumference
            val r = radius + (rEnd - radius) * t
            for (s in 0..segments) {
                val a = s.toFloat() / segments * TAU
                val ca = cos(a); val sa = sin(a)
                val nx = normal.x * ca + binormal.x * sa
                val ny = normal.y * ca + binormal.y * sa
                val nz = normal.z * ca + binormal.z * sa
                val p = path[i]
                vertex(p.x + nx * r, p.y + ny * r, p.z + nz * r, nx, ny, nz, s.toFloat() / segments, vCoord)
            }
        }
        val cols = segments + 1
        for (i in 0 until path.size - 1) for (s in 0 until segments) {
            val a = base + i * cols + s
            val b = base + i * cols + s + 1
            val c = base + (i + 1) * cols + s + 1
            val d = base + (i + 1) * cols + s
            quad(a, b, c, d)
        }
        if (capEnds) {
            // Flat caps oriented along the end tangents.
            capRing(base, cols, path[0], (path[0] - path[1]).normalise(), reversed = true)
            capRing(base + (path.size - 1) * cols, cols, path[path.size - 1], (path[path.size - 1] - path[path.size - 2]).normalise(), reversed = false)
        }
        return this
    }

    private fun capRing(ringBase: Int, cols: Int, centrePt: Vec3, outward: Vec3, reversed: Boolean) {
        // Emit a fresh centre vertex in world space; the ring vertices are
        // already transformed, so bypass the transform stack here.
        pos.add(centrePt.x, centrePt.y, centrePt.z)
        nrm.add(outward.x, outward.y, outward.z)
        uv.add(0.5f, 0.5f)
        val c = vertexCount - 1
        // The ring runs the same way round at both ends of the tube, so one
        // of the two caps has to be fanned the other way to face out of it.
        for (s in 0 until cols - 1) {
            if (reversed) tri(c, ringBase + s + 1, ringBase + s) else tri(c, ringBase + s, ringBase + s + 1)
        }
    }

    /** A flat rounded plate lying in XZ — panel faces, bezels, escutcheons. */
    fun plate(w: Float, d: Float, thickness: Float, corner: Float = 0.01f, segments: Int = 4): MeshBuilder {
        val poly = ArrayList<FloatArray>()
        val hx = w * 0.5f - corner
        val hz = d * 0.5f - corner
        val quads = arrayOf(
            floatArrayOf(hx, hz, 0f), floatArrayOf(-hx, hz, PI * 0.5f),
            floatArrayOf(-hx, -hz, PI), floatArrayOf(hx, -hz, PI * 1.5f)
        )
        for (q in quads) {
            for (s in 0..segments) {
                val a = q[2] + (s.toFloat() / segments) * PI * 0.5f
                poly.add(floatArrayOf(q[0] + cos(a) * corner, q[1] + sin(a) * corner))
            }
        }
        prism(poly, thickness, corner * 0.4f, corner * 0.4f)
        return this
    }

    /** Regular n-gon in the XZ plane, for the console's hexagonal footprint. */
    fun regularPolygon(sides: Int, radius: Float, rotation: Float = 0f): List<FloatArray> {
        val out = ArrayList<FloatArray>(sides)
        for (i in 0 until sides) {
            val a = rotation + i.toFloat() / sides * TAU
            out.add(floatArrayOf(cos(a) * radius, sin(a) * radius))
        }
        return out
    }

    // --------------------------------------------------------------- finish

    /**
     * Generates per-vertex tangents from the UVs so normal maps orient
     * correctly. Standard accumulate-then-orthonormalise; the w component
     * carries the bitangent handedness.
     */
    private fun buildTangents(p: FloatArray, n: FloatArray, t: FloatArray, indices: IntArray): FloatArray {
        val count = p.size / 3
        val tan = FloatArray(count * 3)
        val bit = FloatArray(count * 3)
        var i = 0
        while (i < indices.size) {
            val i0 = indices[i]; val i1 = indices[i + 1]; val i2 = indices[i + 2]
            val x0 = p[i0 * 3]; val y0 = p[i0 * 3 + 1]; val z0 = p[i0 * 3 + 2]
            val x1 = p[i1 * 3]; val y1 = p[i1 * 3 + 1]; val z1 = p[i1 * 3 + 2]
            val x2 = p[i2 * 3]; val y2 = p[i2 * 3 + 1]; val z2 = p[i2 * 3 + 2]
            val u0 = t[i0 * 2]; val v0 = t[i0 * 2 + 1]
            val u1 = t[i1 * 2]; val v1 = t[i1 * 2 + 1]
            val u2 = t[i2 * 2]; val v2 = t[i2 * 2 + 1]
            val e1x = x1 - x0; val e1y = y1 - y0; val e1z = z1 - z0
            val e2x = x2 - x0; val e2y = y2 - y0; val e2z = z2 - z0
            val du1 = u1 - u0; val dv1 = v1 - v0
            val du2 = u2 - u0; val dv2 = v2 - v0
            val det = du1 * dv2 - du2 * dv1
            val r = if (abs(det) < 1e-9f) 0f else 1f / det
            val tx = (e1x * dv2 - e2x * dv1) * r
            val ty = (e1y * dv2 - e2y * dv1) * r
            val tz = (e1z * dv2 - e2z * dv1) * r
            val bx = (e2x * du1 - e1x * du2) * r
            val by = (e2y * du1 - e1y * du2) * r
            val bz = (e2z * du1 - e1z * du2) * r
            for (k in intArrayOf(i0, i1, i2)) {
                tan[k * 3] += tx; tan[k * 3 + 1] += ty; tan[k * 3 + 2] += tz
                bit[k * 3] += bx; bit[k * 3 + 1] += by; bit[k * 3 + 2] += bz
            }
            i += 3
        }
        val out = FloatArray(count * 4)
        for (k in 0 until count) {
            val nx = n[k * 3]; val ny = n[k * 3 + 1]; val nz = n[k * 3 + 2]
            var tx = tan[k * 3]; var ty = tan[k * 3 + 1]; var tz = tan[k * 3 + 2]
            // Gram-Schmidt against the normal.
            val d = nx * tx + ny * ty + nz * tz
            tx -= nx * d; ty -= ny * d; tz -= nz * d
            var l = sqrt(tx * tx + ty * ty + tz * tz)
            if (l < 1e-8f) {
                // Degenerate UVs: pick any axis perpendicular to the normal.
                if (abs(nx) < 0.9f) { tx = 1f - nx * nx; ty = -nx * ny; tz = -nx * nz }
                else { tx = -ny * nx; ty = 1f - ny * ny; tz = -ny * nz }
                l = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-8f)
            }
            tx /= l; ty /= l; tz /= l
            val cx = ny * tz - nz * ty
            val cy = nz * tx - nx * tz
            val cz = nx * ty - ny * tx
            val hand = if (cx * bit[k * 3] + cy * bit[k * 3 + 1] + cz * bit[k * 3 + 2] < 0f) -1f else 1f
            out[k * 4] = tx; out[k * 4 + 1] = ty; out[k * 4 + 2] = tz; out[k * 4 + 3] = hand
        }
        return out
    }

    fun build(): MeshData {
        val p = pos.toArray()
        val n = nrm.toArray()
        val t = uv.toArray()
        val ind = idx.toArray()
        return MeshData(p, n, buildTangents(p, n, t, ind), t, ind)
    }

    fun isEmpty(): Boolean = idx.n == 0

    fun clear(): MeshBuilder {
        pos.clear(); nrm.clear(); uv.clear(); idx.clear()
        stack.clear(); xf.identity()
        return this
    }

    // ------------------------------------------------- measured surfaces

    /**
     * A flat quad whose normal comes from its own winding and whose texture
     * coordinates are given, not assumed.
     *
     * [face] stretches one 0..1 square over every quad whatever its size, so a
     * procedural grain comes out coarse on a wide board and fine on a narrow
     * one. Joinery cannot live with that: the grain has to run at one scale
     * along every member. So the caller passes coordinates in metres — `u`
     * along the grain, `v` across it — and the material's tiling does the rest.
     *
     * Wind the corners counter-clockwise as seen from the side the surface
     * faces. The normal is derived from that, which removes the whole class of
     * mistake where a hand-written normal disagrees with the winding and the
     * surface is lit from behind.
     */
    fun quadUv(
        a: Vec3, b: Vec3, c: Vec3, d: Vec3,
        ua: Float, va: Float, ub: Float, vb: Float,
        uc: Float, vc: Float, ud: Float, vd: Float
    ): MeshBuilder {
        var nx = (b.y - a.y) * (c.z - a.z) - (b.z - a.z) * (c.y - a.y)
        var ny = (b.z - a.z) * (c.x - a.x) - (b.x - a.x) * (c.z - a.z)
        var nz = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)
        var l = sqrt(nx * nx + ny * ny + nz * nz)
        if (l < 1e-12f) {
            // a and b coincide (a triangle passed as a quad): use the other corner.
            nx = (c.y - a.y) * (d.z - a.z) - (c.z - a.z) * (d.y - a.y)
            ny = (c.z - a.z) * (d.x - a.x) - (c.x - a.x) * (d.z - a.z)
            nz = (c.x - a.x) * (d.y - a.y) - (c.y - a.y) * (d.x - a.x)
            l = sqrt(nx * nx + ny * ny + nz * nz)
        }
        if (l < 1e-12f) return this
        nx /= l; ny /= l; nz /= l
        val i0 = vertex(a.x, a.y, a.z, nx, ny, nz, ua, va)
        val i1 = vertex(b.x, b.y, b.z, nx, ny, nz, ub, vb)
        val i2 = vertex(c.x, c.y, c.z, nx, ny, nz, uc, vc)
        val i3 = vertex(d.x, d.y, d.z, nx, ny, nz, ud, vd)
        quad(i0, i1, i2, i3)
        return this
    }

    /** A triangle with given texture coordinates; normal from the winding, as [quadUv]. */
    fun triUv(
        a: Vec3, b: Vec3, c: Vec3,
        ua: Float, va: Float, ub: Float, vb: Float, uc: Float, vc: Float
    ): MeshBuilder {
        var nx = (b.y - a.y) * (c.z - a.z) - (b.z - a.z) * (c.y - a.y)
        var ny = (b.z - a.z) * (c.x - a.x) - (b.x - a.x) * (c.z - a.z)
        var nz = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)
        val l = sqrt(nx * nx + ny * ny + nz * nz)
        if (l < 1e-12f) return this
        nx /= l; ny /= l; nz /= l
        val i0 = vertex(a.x, a.y, a.z, nx, ny, nz, ua, va)
        val i1 = vertex(b.x, b.y, b.z, nx, ny, nz, ub, vb)
        val i2 = vertex(c.x, c.y, c.z, nx, ny, nz, uc, vc)
        tri(i0, i1, i2)
        return this
    }

    /**
     * A smooth-shaded strip between two rows of points, for mouldings.
     *
     * [near] and [far] are the same profile at the two ends of a run, each
     * with a normal per point, so a quadrant bead or a rounded edge shades as
     * a curve instead of as facets. `u` runs along the moulding in metres.
     */
    fun strip(
        near: List<Vec3>, far: List<Vec3>, normals: List<Vec3>,
        uNear: Float, uFar: Float
    ): MeshBuilder {
        val n = minOf(near.size, far.size, normals.size)
        if (n < 2) return this

        // Which way round the caller listed the profile decides the winding,
        // and it is easy to get backwards. The supplied normals say which side
        // is the outside, so let them settle it rather than trusting the order.
        val e1 = far[0] - near[0]
        val e2 = near[1] - near[0]
        val g = e1.cross(e2)
        val outward = g.dot(normals[0]) + g.dot(normals[1])
        val flip = outward < 0f

        val base = vertexCount
        var v = 0f
        for (i in 0 until n) {
            if (i > 0) v += near[i].distance(near[i - 1])
            val nn = normals[i]
            vertex(near[i].x, near[i].y, near[i].z, nn.x, nn.y, nn.z, uNear, v)
            vertex(far[i].x, far[i].y, far[i].z, nn.x, nn.y, nn.z, uFar, v)
        }
        for (i in 0 until n - 1) {
            val a = base + i * 2
            val b = base + i * 2 + 1
            val c = base + (i + 1) * 2 + 1
            val d = base + (i + 1) * 2
            if (flip) quad(a, d, c, b) else quad(a, b, c, d)
        }
        return this
    }
}
