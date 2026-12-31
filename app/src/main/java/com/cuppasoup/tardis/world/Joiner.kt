package com.cuppasoup.tardis.world

import com.cuppasoup.tardis.math.Vec3
import com.cuppasoup.tardis.mesh.PartSink
import com.cuppasoup.tardis.render.Material
import kotlin.math.abs
import kotlin.math.sqrt

/** Which way the grain of a member runs, in the frame it is being built in. */
internal enum class Grain { X, Y, Z }

/**
 * Joinery, built the way a drawing describes it: by where each face is.
 *
 * The police box is flat boards meeting at exact depths — a door face here, a
 * panel twenty millimetres behind it, an eight millimetre chamfer between — and
 * the plans give every one of those planes as a number. Assembling it out of
 * overlapping boxes cannot hold that: boxes bury faces inside each other,
 * leave coplanar skins fighting for the same pixels, and cannot make a chamfer
 * at all. So this emits the visible surfaces themselves, one quad per plane,
 * each placed by its coordinates.
 *
 * Two things come for free from doing it this way. Normals are taken from the
 * winding, so a face cannot be lit from behind. And texture coordinates are
 * real distances along and across the grain, so the paint's wood grain runs at
 * one scale down every stile and along every rail instead of stretching to
 * fit whatever rectangle it landed on.
 *
 * Works in the frame the [PartSink] currently holds. [mirrorX] and [mirrorZ]
 * reflect whatever is built while they are set, which is how one description
 * of half a face becomes the other half, and how the outside of a door becomes
 * its inside.
 */
internal class Joiner(private val s: PartSink) {

    /** Reflect in the plane x = 0. */
    var mirrorX = false

    /** Reflect in the plane z = [mirrorZAbout]. */
    var mirrorZ = false
    var mirrorZAbout = 0f

    /**
     * Slides the grain, so that the four faces of the box are not four prints
     * of the same board.
     */
    var grainShiftU = 0f
    var grainShiftV = 0f

    private fun place(p: Vec3): Vec3 = Vec3(
        if (mirrorX) -p.x else p.x,
        p.y,
        if (mirrorZ) 2f * mirrorZAbout - p.z else p.z
    )

    /**
     * One flat surface. Corners counter-clockwise as seen from outside.
     *
     * The grain axis is projected into the plane of the quad, so a chamfer
     * carries its board's grain round the edge rather than breaking it.
     */
    fun quad(mat: Material, a: Vec3, b: Vec3, c: Vec3, d: Vec3, grain: Grain) {
        var pa = place(a); var pb = place(b); var pc = place(c); var pd = place(d)
        if (mirrorX != mirrorZ) {
            // A single reflection turns the winding over; put it back.
            val t = pb; pb = pd; pd = t
        }

        var nx = (pb.y - pa.y) * (pc.z - pa.z) - (pb.z - pa.z) * (pc.y - pa.y)
        var ny = (pb.z - pa.z) * (pc.x - pa.x) - (pb.x - pa.x) * (pc.z - pa.z)
        var nz = (pb.x - pa.x) * (pc.y - pa.y) - (pb.y - pa.y) * (pc.x - pa.x)
        val nl = sqrt(nx * nx + ny * ny + nz * nz)
        if (nl < 1e-12f) return
        nx /= nl; ny /= nl; nz /= nl

        // Tangent: the grain axis with its out-of-plane part removed.
        var tx = if (grain == Grain.X) 1f else 0f
        var ty = if (grain == Grain.Y) 1f else 0f
        var tz = if (grain == Grain.Z) 1f else 0f
        val along = tx * nx + ty * ny + tz * nz
        tx -= nx * along; ty -= ny * along; tz -= nz * along
        var tl = sqrt(tx * tx + ty * ty + tz * tz)
        if (tl < 1e-4f) {
            // The surface is square-on to its own grain (the end of a board).
            // Any in-plane direction will do; end grain has none to speak of.
            if (abs(nx) < 0.9f) { tx = 1f - nx * nx; ty = -nx * ny; tz = -nx * nz }
            else { tx = -ny * nx; ty = 1f - ny * ny; tz = -ny * nz }
            tl = sqrt(tx * tx + ty * ty + tz * tz)
        }
        tx /= tl; ty /= tl; tz /= tl
        val bx = ny * tz - nz * ty
        val by = nz * tx - nx * tz
        val bz = nx * ty - ny * tx

        fun u(p: Vec3) = p.x * tx + p.y * ty + p.z * tz + grainShiftU
        fun v(p: Vec3) = p.x * bx + p.y * by + p.z * bz + grainShiftV

        s.m(mat).quadUv(pa, pb, pc, pd, u(pa), v(pa), u(pb), v(pb), u(pc), v(pc), u(pd), v(pd))
    }

    // --------------------------------------------------- axis-aligned faces

    /** Faces +Z. */
    fun front(mat: Material, x0: Float, x1: Float, y0: Float, y1: Float, z: Float, grain: Grain) =
        quad(mat, Vec3(x0, y0, z), Vec3(x1, y0, z), Vec3(x1, y1, z), Vec3(x0, y1, z), grain)

    /** Faces -Z. */
    fun back(mat: Material, x0: Float, x1: Float, y0: Float, y1: Float, z: Float, grain: Grain) =
        quad(mat, Vec3(x1, y0, z), Vec3(x0, y0, z), Vec3(x0, y1, z), Vec3(x1, y1, z), grain)

    /** Faces +X. */
    fun right(mat: Material, x: Float, y0: Float, y1: Float, z0: Float, z1: Float, grain: Grain) =
        quad(mat, Vec3(x, y0, z1), Vec3(x, y0, z0), Vec3(x, y1, z0), Vec3(x, y1, z1), grain)

    /** Faces -X. */
    fun left(mat: Material, x: Float, y0: Float, y1: Float, z0: Float, z1: Float, grain: Grain) =
        quad(mat, Vec3(x, y0, z0), Vec3(x, y0, z1), Vec3(x, y1, z1), Vec3(x, y1, z0), grain)

    /** Faces +Y. */
    fun up(mat: Material, x0: Float, x1: Float, y: Float, z0: Float, z1: Float, grain: Grain) =
        quad(mat, Vec3(x0, y, z1), Vec3(x1, y, z1), Vec3(x1, y, z0), Vec3(x0, y, z0), grain)

    /** Faces -Y. */
    fun down(mat: Material, x0: Float, x1: Float, y: Float, z0: Float, z1: Float, grain: Grain) =
        quad(mat, Vec3(x0, y, z0), Vec3(x1, y, z0), Vec3(x1, y, z1), Vec3(x0, y, z1), grain)

    /**
     * A rectangular block given by its extents, with any of its six faces left
     * off where they would only be buried against a neighbour.
     */
    fun block(
        mat: Material,
        x0: Float, x1: Float, y0: Float, y1: Float, z0: Float, z1: Float,
        grain: Grain,
        front: Boolean = true, back: Boolean = true,
        left: Boolean = true, right: Boolean = true,
        top: Boolean = true, bottom: Boolean = true
    ) {
        if (front) front(mat, x0, x1, y0, y1, z1, grain)
        if (back) back(mat, x0, x1, y0, y1, z0, grain)
        if (right) right(mat, x1, y0, y1, z0, z1, grain)
        if (left) left(mat, x0, y0, y1, z0, z1, grain)
        if (top) up(mat, x0, x1, y1, z0, z1, grain)
        if (bottom) down(mat, x0, x1, y0, z0, z1, grain)
    }

    // ------------------------------------------------------------ panelling

    /**
     * The four sloping and four square sides of a panel recess.
     *
     * The opening is given as the flat of the panel. From the frame's face at
     * [zFace] an 8 mm chamfer runs in to that outline, then a square wall drops
     * to the panel at [zFloor]. The floor itself is the caller's business,
     * because it is not always a panel: one in four is a window.
     */
    fun recess(
        mat: Material,
        x0: Float, x1: Float, y0: Float, y1: Float,
        zFace: Float, zFloor: Float,
        chamfer: Float = BoxPlan.CHAMFER
    ) {
        val zc = zFace - chamfer
        val ox0 = x0 - chamfer; val ox1 = x1 + chamfer
        val oy0 = y0 - chamfer; val oy1 = y1 + chamfer

        // Chamfers, mitred at the corners: sill, head, then the two sides.
        quad(mat, Vec3(ox0, oy0, zFace), Vec3(ox1, oy0, zFace), Vec3(x1, y0, zc), Vec3(x0, y0, zc), Grain.X)
        quad(mat, Vec3(x0, y1, zc), Vec3(x1, y1, zc), Vec3(ox1, oy1, zFace), Vec3(ox0, oy1, zFace), Grain.X)
        quad(mat, Vec3(ox0, oy0, zFace), Vec3(x0, y0, zc), Vec3(x0, y1, zc), Vec3(ox0, oy1, zFace), Grain.Y)
        quad(mat, Vec3(x1, y0, zc), Vec3(ox1, oy0, zFace), Vec3(ox1, oy1, zFace), Vec3(x1, y1, zc), Grain.Y)

        // Square walls down to the floor.
        if (zc - zFloor > 1e-5f) {
            up(mat, x0, x1, y0, zFloor, zc, Grain.X)
            down(mat, x0, x1, y1, zFloor, zc, Grain.X)
            right(mat, x0, y0, y1, zFloor, zc, Grain.Y)
            left(mat, x1, y0, y1, zFloor, zc, Grain.Y)
        }
    }

    /**
     * The face of a framed leaf: two stiles the full height, and the rails
     * between them, with a hole left for each opening.
     *
     * [openings] are the flats of the panels as (y0, y1) pairs, lowest first;
     * the frame stops a chamfer's width short of each all round.
     */
    fun frame(
        mat: Material,
        xNear: Float, xFar: Float, yBottom: Float, yTop: Float,
        panelX0: Float, panelX1: Float, openings: List<FloatArray>,
        zFace: Float,
        chamfer: Float = BoxPlan.CHAMFER
    ) {
        val ix0 = panelX0 - chamfer
        val ix1 = panelX1 + chamfer
        // Stiles run through; rails are cut between them, as on a real door.
        front(mat, xNear, ix0, yBottom, yTop, zFace, Grain.Y)
        front(mat, ix1, xFar, yBottom, yTop, zFace, Grain.Y)
        var y = yBottom
        for (o in openings) {
            val top = o[0] - chamfer
            if (top - y > 1e-5f) front(mat, ix0, ix1, y, top, zFace, Grain.X)
            y = o[1] + chamfer
        }
        if (yTop - y > 1e-5f) front(mat, ix0, ix1, y, yTop, zFace, Grain.X)
    }

    // ------------------------------------------------------------ mouldings

    /**
     * Runs a moulding profile between two ends.
     *
     * [near] and [far] are the same profile at each end; they need not be
     * square to the run, which is what lets two mouldings meet in a mitre.
     * Shaded smooth across the profile, so a cove reads as a cove.
     */
    fun moulding(mat: Material, near: List<Vec3>, far: List<Vec3>, normals: List<Vec3>, uNear: Float, uFar: Float) {
        val n = near.map { place(it) }
        val f = far.map { place(it) }
        val nn = normals.map {
            Vec3(if (mirrorX) -it.x else it.x, it.y, if (mirrorZ) -it.z else it.z)
        }
        s.m(mat).strip(n, f, nn, uNear + grainShiftU, uFar + grainShiftU)
    }
}
