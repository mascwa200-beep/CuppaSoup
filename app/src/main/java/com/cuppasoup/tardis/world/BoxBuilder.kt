package com.cuppasoup.tardis.world

import com.cuppasoup.tardis.math.PI
import com.cuppasoup.tardis.math.Vec3
import com.cuppasoup.tardis.mesh.Part
import com.cuppasoup.tardis.mesh.PartSink
import com.cuppasoup.tardis.mesh.ProfilePoint
import com.cuppasoup.tardis.render.Material
import com.cuppasoup.tardis.render.Materials
import com.cuppasoup.tardis.room.RoomLight
import com.cuppasoup.tardis.world.BoxPlan as P
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Builds the police box from [BoxPlan].
 *
 * Every surface is placed by the plan's own coordinates, in the frame of the
 * face it belongs to: `x` across the face from its centreline, `y` up from the
 * ground, `z` out from the box's axis. The four faces are the same drawing
 * turned through a quarter each, which is how the real thing is made and why
 * it reads as a police box from any side.
 *
 * The carpentry is exact. What stands on it — lamp, lettering, badge, handles,
 * glass — is not in the plans and is built from photographs.
 */
internal object BoxBuilder {

    /**
     * The doorway's plane: the middle of the doors' thickness.
     *
     * A shut door has to hide the doorway from both sides, so the plane that
     * joins the two places must lie inside the door itself, between the face
     * the world sees and the face the console room sees. The leaves are 45 mm
     * thick; this is their mid-plane, which is also the middle of the 5 mm
     * sheet their panels are cut from.
     */
    const val D_PLANE = P.D_WALL - P.WALL_THICKNESS * 0.5f

    /**
     * How far a leaf swings: square to the doorway, and no further.
     *
     * The hinge is on the leaf's inside face at its outer edge, so at ninety
     * degrees the leaf lies along the side of the doorway with its thickness
     * inside the opening. Any further and it would have to pass through the
     * wall it is hung on.
     */
    const val DOOR_SWING = 89f * (PI / 180f)

    /** Which way each leaf turns to open inward; see [PoliceBox.LEFT_LEAF_SIGN]. */
    const val LEFT_LEAF_SIGN = 1f
    const val RIGHT_LEAF_SIGN = -1f

    /**
     * A leaf's hinge line, in the console room.
     *
     * On the inside face of the leaf at its outer edge, which is where a door
     * that opens inward is hung. [roomX] and [roomZ] locate the doorway plane's
     * centre in the room; [side] is -1 for the left leaf and +1 for the right.
     */
    fun hinge(side: Int, roomX: Float, roomZ: Float): Vec3 =
        Vec3(roomX + side * P.X_LEAF_EDGE, 0f, roomZ + (P.D_WALL_INNER - D_PLANE))

    /** A hair of daylight where the two leaves meet, and under and over them. */
    private const val MEETING_GAP = 0.0015f
    private const val SILL_GAP = 0.003f
    private const val HEAD_GAP = 0.002f

    private val BLUE get() = Materials.PAINT_BLUE
    private val WHITE get() = Materials.PAINT_WHITE_TRIM

    /** The panel openings as (bottom, top) pairs, lowest first. */
    private val OPENINGS: List<FloatArray> = P.Y_PANEL.map { floatArrayOf(it, it + P.PANEL_HEIGHT) }

    // ====================================================================
    //  The shell: everything that stays outside
    // ====================================================================

    fun shell(lights: MutableList<RoomLight>): List<Part> {
        val s = PartSink("box_")
        val j = Joiner(s)
        val o = Doorway.EXTERIOR_ORIGIN

        s.push()
        s.translate(o.x, o.y, o.z)

        for (i in 0 until 4) {
            s.push()
            s.rotateY(i * PI * 0.5f)
            // Each face draws its grain from a different stretch of board.
            j.grainShiftU = i * 0.371f
            j.grainShiftV = i * 0.613f

            baseSide(j)
            for (mirror in booleanArrayOf(false, true)) {
                j.mirrorX = mirror
                postFace(j)
                cornerBead(j)
                if (i != 0) wallHalf(j)
            }
            j.mirrorX = false
            postCorner(j)
            headBead(j)
            if (i == 0) doorReveals(j) else centreStrip(j, P.BASE_TOP, P.Y_DOOR_TOP)
            signBox(j, s)
            roofSide(j)
            s.pop()
        }
        j.grainShiftU = 0f
        j.grainShiftV = 0f
        roofTop(j)
        lamp(s, lights, o)

        s.pop()
        return s.build()
    }

    /** One side of the base: its face, its bevel, and a quarter of its top. */
    private fun baseSide(j: Joiner) {
        val h = P.BASE_HALF
        val d = P.D_POST
        j.front(BLUE, -h, h, 0f, P.BASE_FACE_TOP, h, Grain.X)
        // The bevel is a trapezoid: it narrows from the base to the body, and
        // its ends are the mitres it shares with the neighbouring sides.
        j.quad(
            BLUE,
            Vec3(-h, P.BASE_FACE_TOP, h), Vec3(h, P.BASE_FACE_TOP, h),
            Vec3(d, P.BASE_TOP, d), Vec3(-d, P.BASE_TOP, d), Grain.X
        )
        // The top, as the triangle between this side and the axis. Most of it
        // is under the box; the ledge in front of the walls and the threshold
        // under the doors are the parts that show.
        j.quad(
            BLUE,
            Vec3(-d, P.BASE_TOP, d), Vec3(d, P.BASE_TOP, d),
            Vec3(0f, P.BASE_TOP, 0f), Vec3(0f, P.BASE_TOP, 0f), Grain.X
        )
    }

    /**
     * The face of a corner post, as seen on this side of the box.
     *
     * Built for the post at the +x end; the caller mirrors it for the other.
     * A post has two outer faces, and each belongs to the side it faces, so
     * between them the four sides build all eight.
     *
     * The face is not one plane. A 12 mm strip along its inner edge is routed
     * 3 mm deep the whole height; at the top that routing spreads to a margin
     * round the end of the sign box and then across the whole width, leaving a
     * neck that the roof sits on.
     */
    private fun postFace(j: Joiner) {
        val a = P.X_POST_INNER
        val d = P.D_POST
        val low = d - P.POST_REBATE_DEPTH
        val strip = a + P.POST_REBATE_WIDTH
        val edge = d - P.POST_CHAMFER
        val y0 = P.BASE_TOP
        val yDoor = P.Y_DOOR_TOP
        val yNeck = P.Y_SIGN_TOP - P.SIGN_FRAME
        val yTop = P.Y_POST_TOP
        val margin = P.X_SIGN_END + P.SIGN_FRAME

        // The reveal beside the bead: the post's inner side, facing the doors.
        j.left(BLUE, a, y0, yTop, P.D_WALL, low, Grain.Y)

        // Shaft: routed strip, the step up out of it, and the face proper.
        j.front(BLUE, a, strip, y0, yDoor, low, Grain.Y)
        j.left(BLUE, strip, y0, yDoor, low, d, Grain.Y)
        j.front(BLUE, strip, edge, y0, yDoor, d, Grain.Y)

        // Shoulder: the routing widens to clear the sign box.
        j.front(BLUE, a, margin, yDoor, yNeck, low, Grain.Y)
        j.up(BLUE, strip, margin, yDoor, low, d, Grain.Y)
        j.left(BLUE, margin, yDoor, yNeck, low, d, Grain.Y)
        j.front(BLUE, margin, edge, yDoor, yNeck, d, Grain.Y)

        // Neck: routed right across, with a ledge where the face stops.
        j.up(BLUE, margin, edge, yNeck, low, d, Grain.Y)
        j.front(BLUE, a, low, yNeck, yTop, low, Grain.Y)
    }

    /**
     * What a post has only one of: the chamfer down its outer corner, the
     * little ledge at the top of that chamfer, and the top of the post itself.
     * Built for the +x, +z corner; four quarter-turns make the other three.
     */
    private fun postCorner(j: Joiner) {
        val a = P.X_POST_INNER
        val d = P.D_POST
        val low = d - P.POST_REBATE_DEPTH
        val edge = d - P.POST_CHAMFER
        val y0 = P.BASE_TOP
        val yNeck = P.Y_SIGN_TOP - P.SIGN_FRAME
        val yTop = P.Y_POST_TOP

        j.quad(
            BLUE,
            Vec3(edge, y0, d), Vec3(d, y0, edge), Vec3(d, yNeck, edge), Vec3(edge, yNeck, d), Grain.Y
        )
        // The ledge between the chamfered shaft and the square neck.
        j.quad(
            BLUE,
            Vec3(edge, yNeck, d), Vec3(d, yNeck, edge), Vec3(low, yNeck, edge), Vec3(low, yNeck, low), Grain.Y
        )
        j.quad(
            BLUE,
            Vec3(edge, yNeck, d), Vec3(low, yNeck, low), Vec3(edge, yNeck, low), Vec3(edge, yNeck, low), Grain.Y
        )
        // The neck's own corner needs no chamfer; its two faces meet square.
        j.up(BLUE, a, low, yTop, a, low, Grain.X)
    }

    /**
     * The bead in the corner between a wall and a post.
     *
     * Thirty wide and twenty proud: a square edge for the first ten, then a
     * cove scooped out of the outer corner, then flat to the post. Its top end
     * is cut on the mitre it shares with the bead across the head.
     */
    private fun cornerBead(j: Joiner) {
        val profile = beadProfile()
        val y0 = P.BASE_TOP
        for (run in profile) {
            val near = ArrayList<Vec3>()
            val far = ArrayList<Vec3>()
            val normals = ArrayList<Vec3>()
            for (p in run) {
                val x = P.X_BEAD + p[0]
                val z = P.D_WALL + p[1]
                near.add(Vec3(x, y0, z))
                // The mitre: the further from the free edge, the higher it runs.
                far.add(Vec3(x, P.Y_DOOR_TOP + p[0], z))
                normals.add(Vec3(p[2], 0f, p[3]))
            }
            j.moulding(BLUE, near, far, normals, y0, P.Y_DOOR_TOP)
        }
    }

    /** The same bead across the head of the opening, mitred into both corners. */
    private fun headBead(j: Joiner) {
        for (run in beadProfile()) {
            val near = ArrayList<Vec3>()
            val far = ArrayList<Vec3>()
            val normals = ArrayList<Vec3>()
            for (p in run) {
                val y = P.Y_DOOR_TOP + p[0]
                val z = P.D_WALL + p[1]
                val reach = P.X_BEAD + p[0]
                near.add(Vec3(-reach, y, z))
                far.add(Vec3(reach, y, z))
                normals.add(Vec3(0f, p[2], p[3]))
            }
            j.moulding(BLUE, near, far, normals, -P.X_BEAD, P.X_BEAD)
        }
    }

    /**
     * The bead's section, as runs of (across, proud, normal across, normal proud).
     *
     * `across` is measured from the bead's free edge towards the post. Three
     * runs, because the square edge, the cove and the flat meet at hard arrises
     * and must not be smoothed into one another.
     */
    private fun beadProfile(): List<List<FloatArray>> {
        val half = P.BEAD_PROUD * 0.5f
        val edge = listOf(
            floatArrayOf(0f, 0f, -1f, 0f),
            floatArrayOf(0f, half, -1f, 0f)
        )
        val cove = ArrayList<FloatArray>()
        val steps = 6
        for (k in 0..steps) {
            val t = k.toFloat() / steps * (PI * 0.5f)
            val across = P.BEAD_FLAT * sin(t)
            val proud = P.BEAD_PROUD - half * cos(t)
            // The cove faces the centre it was struck from.
            var nx = -across / (P.BEAD_FLAT * P.BEAD_FLAT)
            var nz = (P.BEAD_PROUD - proud) / (half * half)
            val l = sqrt(nx * nx + nz * nz).coerceAtLeast(1e-9f)
            nx /= l; nz /= l
            cove.add(floatArrayOf(across, proud, nx, nz))
        }
        val flat = listOf(
            floatArrayOf(P.BEAD_FLAT, P.BEAD_PROUD, 0f, 1f),
            floatArrayOf(P.X_POST_INNER - P.X_BEAD, P.BEAD_PROUD, 0f, 1f)
        )
        return listOf(edge, cove, flat)
    }

    /**
     * The strip that covers the meeting of two leaves: 45 wide, 15 proud, with
     * its two front corners rounded to a 5 mm radius.
     */
    private fun centreStrip(j: Joiner, y0: Float, y1: Float) {
        val w = P.X_STRIP
        val r = P.STRIP_RADIUS
        val zf = P.D_WALL
        val top = zf + P.STRIP_PROUD
        val steps = 4

        fun run(points: List<FloatArray>) {
            val near = points.map { Vec3(it[0], y0, it[1]) }
            val far = points.map { Vec3(it[0], y1, it[1]) }
            val normals = points.map { Vec3(it[2], 0f, it[3]) }
            j.moulding(BLUE, near, far, normals, y0, y1)
        }

        for (side in intArrayOf(-1, 1)) {
            val sx = side.toFloat()
            run(listOf(floatArrayOf(sx * w, zf, sx, 0f), floatArrayOf(sx * w, top - r, sx, 0f)))
            val arc = ArrayList<FloatArray>()
            for (k in 0..steps) {
                val t = k.toFloat() / steps * (PI * 0.5f)
                arc.add(floatArrayOf(sx * (w - r + r * cos(t)), top - r + r * sin(t), sx * cos(t), sin(t)))
            }
            run(arc)
        }
        run(listOf(floatArrayOf(-(w - r), top, 0f, 1f), floatArrayOf(w - r, top, 0f, 1f)))
    }

    /**
     * Half of a fixed wall: frame, four recesses, three panels and a window.
     * Built for +x; mirrored for the other half.
     */
    private fun wallHalf(j: Joiner) {
        panelledFace(j, 0f, P.X_POST_INNER, P.BASE_TOP, P.Y_SIGN_BOTTOM, P.D_WALL, Furniture.NONE)
    }

    /**
     * The sides and head of the door opening, between the back of the beads
     * and the doorway's plane.
     *
     * With the doors open these are the only solid things between the edge of
     * the bead and the edge of the view into the ship. Without them a glancing
     * look through the doorway would slip past the bead and see the empty
     * inside of a wooden box — the one thing that must never be visible.
     */
    private fun doorReveals(j: Joiner) {
        val x = P.X_BEAD
        j.left(BLUE, x, P.BASE_TOP, P.Y_DOOR_TOP, D_PLANE, P.D_WALL, Grain.Y)
        j.right(BLUE, -x, P.BASE_TOP, P.Y_DOOR_TOP, D_PLANE, P.D_WALL, Grain.Y)
        j.down(BLUE, -x, x, P.Y_DOOR_TOP, D_PLANE, P.D_WALL, Grain.X)
    }

    /**
     * A sign box: a frame 20 mm wide round a panel set 10 mm into it.
     *
     * It runs past the inner edges of both posts and stands 37 mm proud of
     * them, which is why the ends of the two neighbouring sign boxes show as
     * blocks outside the posts when a face is seen square on.
     */
    private fun signBox(j: Joiner, s: PartSink) {
        val x = P.X_SIGN_END
        val y0 = P.Y_SIGN_BOTTOM
        val y1 = P.Y_SIGN_TOP
        val zf = P.D_SIGN
        val f = P.SIGN_FRAME
        val zs = zf - P.SIGN_INSET
        val zPost = P.D_POST - P.POST_REBATE_DEPTH
        val a = P.X_POST_INNER

        // Frame: two long members with the short ones between them.
        j.front(BLUE, -x, x, y0, y0 + f, zf, Grain.X)
        j.front(BLUE, -x, x, y1 - f, y1, zf, Grain.X)
        j.front(BLUE, -x, -x + f, y0 + f, y1 - f, zf, Grain.Y)
        j.front(BLUE, x - f, x, y0 + f, y1 - f, zf, Grain.Y)
        // The rebate the sign sits in.
        j.up(BLUE, -x + f, x - f, y0 + f, zs, zf, Grain.X)
        j.down(BLUE, -x + f, x - f, y1 - f, zs, zf, Grain.X)
        j.right(BLUE, -x + f, y0 + f, y1 - f, zs, zf, Grain.Y)
        j.left(BLUE, x - f, y0 + f, y1 - f, zs, zf, Grain.Y)
        // The sign.
        j.front(Materials.SIGN_BLACK, -x + f, x - f, y0 + f, y1 - f, zs, Grain.X)

        // Ends, where the box stands clear of the posts.
        j.right(BLUE, x, y0, y1, zPost, zf, Grain.Y)
        j.left(BLUE, -x, y0, y1, zPost, zf, Grain.Y)
        // Underside and top: deep between the posts, shallow over them.
        j.down(BLUE, -a, a, y0, P.D_WALL + P.BEAD_PROUD, zf, Grain.X)
        j.up(BLUE, -a, a, y1, P.D_FASCIA, zf, Grain.X)
        for (side in intArrayOf(-1, 1)) {
            val xa = if (side < 0) -x else a
            val xb = if (side < 0) -a else x
            j.down(BLUE, xa, xb, y0, zPost, zf, Grain.X)
            j.up(BLUE, xa, xb, y1, zPost, zf, Grain.X)
        }

        // The fascia above it, between the posts, up to their tops.
        j.front(BLUE, -a, a, y1, P.Y_POST_TOP, P.D_FASCIA, Grain.X)

        signLettering(s, (y0 + y1) * 0.5f, zs)
    }

    /**
     * POLICE and BOX in large capitals, with PUBLIC over CALL small between
     * them — the arrangement every police box and every version of the prop
     * has carried, and not the single line of equal letters this had before.
     */
    private fun signLettering(s: PartSink, yMid: Float, z: Float) {
        val width = P.SIGN_PANEL_HALF * 2f
        val height = P.SIGN_PANEL_HEIGHT
        val big = height * SIGN_BIG_CAP
        val small = height * SIGN_SMALL_CAP
        val lift = 0.0006f

        fun word(text: String, centre: Float, baseline: Float, cap: Float, span: Float) {
            val natural = Lettering.width(text, cap)
            val tracking = if (natural > 1e-6f) span / natural else 1f
            s.push()
            s.translate(centre * width, yMid + baseline, z + lift)
            Lettering.text(s, text, cap, 0.0004f, Materials.SIGN_WHITE, tracking)
            s.pop()
        }

        word("POLICE", SIGN_POLICE_CENTRE, -big * 0.5f, big, SIGN_POLICE_SPAN * width)
        word("BOX", SIGN_BOX_CENTRE, -big * 0.5f, big, SIGN_BOX_SPAN * width)
        val gap = small * SIGN_SMALL_LEADING
        word("PUBLIC", SIGN_SMALL_CENTRE, gap * 0.5f, small, SIGN_PUBLIC_SPAN * width)
        word("CALL", SIGN_SMALL_CENTRE, -gap * 0.5f - small, small, SIGN_CALL_SPAN * width)
    }

    // Layout of the sign, as fractions of the lettered panel: each word's
    // centre and the width of its ink across the panel, and the capital
    // heights against the panel's height. Measured off a television frame of
    // the prop with its signs lit (Hide, 2013); provisional until measured
    // again from several frames.
    private const val SIGN_BIG_CAP = 0.54f
    private const val SIGN_SMALL_CAP = 0.215f
    private const val SIGN_SMALL_LEADING = 0.47f
    private const val SIGN_POLICE_CENTRE = -0.2295f
    private const val SIGN_POLICE_SPAN = 0.2795f
    private const val SIGN_SMALL_CENTRE = 0.052f
    private const val SIGN_PUBLIC_SPAN = 0.1726f
    private const val SIGN_CALL_SPAN = 0.1273f
    private const val SIGN_BOX_CENTRE = 0.2735f
    private const val SIGN_BOX_SPAN = 0.1675f

    /** One side of the roof stack: post-top deck, cap faces, two tiers, one pitch. */
    private fun roofSide(j: Joiner) {
        val a = P.X_POST_INNER
        val cap = P.X_CAP_OUTER
        val lower = P.D_TIER_LOWER
        val upper = P.D_TIER_UPPER
        val box = P.LAMP_BOX_HALF

        // The deck the roof stands on: top of the fascia, back to the lower tier.
        j.up(BLUE, -a, a, P.Y_POST_TOP, lower, P.D_FASCIA, Grain.X)

        // Corner post cap at the +x end: its two outward faces and its top.
        j.front(BLUE, a, cap, P.Y_POST_TOP, P.Y_CAP_TOP, cap, Grain.Y)
        j.right(BLUE, cap, P.Y_POST_TOP, P.Y_CAP_TOP, a, cap, Grain.Y)
        j.up(BLUE, a, cap, P.Y_CAP_TOP, a, cap, Grain.X)
        // The cap stands 20 mm proud of the tier on both sides, so a sliver of
        // each of its inward faces shows too.
        j.left(BLUE, a, P.Y_POST_TOP, P.Y_CAP_TOP, lower, cap, Grain.Y)
        j.back(BLUE, lower, cap, P.Y_POST_TOP, P.Y_CAP_TOP, a, Grain.Y)

        // Lower tier, and the ledge on top of it.
        j.front(BLUE, -lower, lower, P.Y_POST_TOP, P.Y_TIER_LOWER_TOP, lower, Grain.X)
        j.quad(
            BLUE,
            Vec3(-lower, P.Y_TIER_LOWER_TOP, lower), Vec3(lower, P.Y_TIER_LOWER_TOP, lower),
            Vec3(upper, P.Y_TIER_LOWER_TOP, upper), Vec3(-upper, P.Y_TIER_LOWER_TOP, upper), Grain.X
        )

        // Upper tier.
        j.front(BLUE, -upper, upper, P.Y_TIER_LOWER_TOP, P.Y_TIER_UPPER_TOP, upper, Grain.X)

        // The pitch, from the eaves up to the foot of the lamp box.
        j.quad(
            BLUE,
            Vec3(-upper, P.Y_TIER_UPPER_TOP, upper), Vec3(upper, P.Y_TIER_UPPER_TOP, upper),
            Vec3(box, P.Y_PITCH_TOP, box), Vec3(-box, P.Y_PITCH_TOP, box), Grain.X
        )

        // Lamp box.
        j.front(BLUE, -box, box, P.Y_PITCH_TOP, P.Y_LAMP_BOX_TOP, box, Grain.X)
    }

    private fun roofTop(j: Joiner) {
        val box = P.LAMP_BOX_HALF
        j.up(BLUE, -box, box, P.Y_LAMP_BOX_TOP, -box, box, Grain.X)
    }

    /**
     * The lamp.
     *
     * A placeholder carried over from the previous model, moved to stand on
     * the plan's lamp box. The real one is a cut-down brass anchor lantern and
     * is the next thing to be rebuilt from photographs.
     */
    private fun lamp(s: PartSink, lights: MutableList<RoomLight>, o: Vec3) {
        s.push().translate(0f, P.Y_LAMP_BOX_TOP, 0f)

        s.m(Materials.BRASS_WORN).lathe(
            listOf(
                ProfilePoint(0.074f, 0f, true), ProfilePoint(0.070f, 0.022f),
                ProfilePoint(0.058f, 0.032f, true), ProfilePoint(0.056f, 0.044f)
            ), 24
        )
        s.m(Materials.LAMP_GLOW).lathe(
            listOf(
                ProfilePoint(0.052f, 0.044f, true), ProfilePoint(0.056f, 0.085f),
                ProfilePoint(0.052f, 0.150f, true), ProfilePoint(0.046f, 0.172f)
            ), 24
        )
        for (k in 0 until 4) {
            s.push()
            s.rotateY(k * PI * 0.5f + PI * 0.25f)
            s.translate(0.057f, 0.108f, 0f)
            s.m(Materials.BRASS_WORN).box(0.008f, 0.128f, 0.008f)
            s.pop()
        }
        s.push().translate(0f, 0.172f, 0f)
        s.m(Materials.BRASS_WORN).lathe(
            listOf(
                ProfilePoint(0.058f, 0f, true), ProfilePoint(0.052f, 0.014f),
                ProfilePoint(0.026f, 0.030f, true), ProfilePoint(0.008f, 0.038f)
            ), 24
        )
        s.pop()
        s.pop()

        lights.add(
            RoomLight(Vec3(o.x, o.y + P.Y_LAMP_BOX_TOP + 0.11f, o.z), Vec3(5.5f, 4.6f, 3.2f), 5.0f)
        )
        // The signs glow, and spill a little onto whoever stands at the doors.
        lights.add(
            RoomLight(
                Vec3(o.x, o.y + (P.Y_SIGN_BOTTOM + P.Y_SIGN_TOP) * 0.5f, o.z + P.D_SIGN + 0.40f),
                Vec3(0.95f, 0.90f, 0.80f), 2.8f
            )
        )
    }

    // ====================================================================
    //  Panelled faces, shared by the walls and the doors
    // ====================================================================

    /** What, if anything, a face carries in its second opening from the top. */
    internal enum class Furniture { NONE, NOTICE, BADGE }

    /**
     * One half of a face, from [xNear] at the centre out to [xFar].
     *
     * The frame, then each opening: its chamfered recess and whatever lies at
     * the bottom of it — a panel in three, the window in the top one.
     */
    private fun panelledFace(
        j: Joiner, xNear: Float, xFar: Float, yBottom: Float, yTop: Float, zFace: Float,
        furniture: Furniture
    ) {
        val x0 = P.X_PANEL_NEAR
        val x1 = P.X_PANEL_FAR
        val zPanel = zFace - P.PANEL_RECESS
        j.frame(BLUE, xNear, xFar, yBottom, yTop, x0, x1, OPENINGS, zFace)

        for ((i, o) in OPENINGS.withIndex()) {
            when {
                i == P.PANEL_WINDOW -> {
                    val zBars = zFace - P.CHAMFER - P.MUNTIN_SETBACK
                    j.recess(BLUE, x0, x1, o[0], o[1], zFace, zBars)
                    window(j, zBars, zPanel)
                }
                i == P.PANEL_NOTICE && furniture == Furniture.NOTICE -> {
                    val zDoor = zFace - P.CHAMFER - P.MUNTIN_SETBACK
                    j.recess(BLUE, x0, x1, o[0], o[1], zFace, zDoor)
                    noticeDoor(j, o[0], o[1], zDoor)
                }
                else -> {
                    j.recess(BLUE, x0, x1, o[0], o[1], zFace, zPanel)
                    j.front(BLUE, x0, x1, o[0], o[1], zPanel, Grain.Y)
                }
            }
        }
    }

    /**
     * A window: six panes in white bars.
     *
     * The bars are 12 wide and 10 deep, their faces 2 mm behind the bottom of
     * the chamfer, and the glass lies at the back of them — where the panel
     * would be if this opening had one.
     */
    private fun window(j: Joiner, zBars: Float, zGlass: Float) {
        val x0 = P.X_PANEL_NEAR
        val x1 = P.X_PANEL_FAR
        val y0 = P.Y_PANEL[P.PANEL_WINDOW]
        val y1 = y0 + P.PANEL_HEIGHT
        val w = P.PANE_WIDTH
        val h = P.PANE_HEIGHT

        // Uprights run the full height; the short horizontals sit between them.
        var x = x0
        for (px in P.X_PANE) {
            j.front(WHITE, x, px, y0, y1, zBars, Grain.Y)
            x = px + w
        }
        j.front(WHITE, x, x1, y0, y1, zBars, Grain.Y)
        for (px in P.X_PANE) {
            var y = y0
            for (py in P.Y_PANE) {
                j.front(WHITE, px, px + w, y, py, zBars, Grain.X)
                y = py + h
            }
            j.front(WHITE, px, px + w, y, y1, zBars, Grain.X)
        }

        for (px in P.X_PANE) for (py in P.Y_PANE) {
            // The four sides of the bars round this pane, then the pane.
            j.up(WHITE, px, px + w, py, zGlass, zBars, Grain.X)
            j.down(WHITE, px, px + w, py + h, zGlass, zBars, Grain.X)
            j.right(WHITE, px, py, py + h, zGlass, zBars, Grain.Y)
            j.left(WHITE, px + w, py, py + h, zGlass, zBars, Grain.Y)
            j.front(Materials.WINDOW_FROSTED, px, px + w, py, py + h, zGlass, Grain.Y)
        }
    }

    /**
     * The telephone notice: a little door in a 35 mm frame, its lettered face
     * set 5 mm into that frame.
     */
    private fun noticeDoor(j: Joiner, y0: Float, y1: Float, zFace: Float) {
        val x0 = P.X_PANEL_NEAR
        val x1 = P.X_PANEL_FAR
        val f = P.NOTICE_FRAME
        val zSign = zFace - P.NOTICE_INSET

        j.front(BLUE, x0, x1, y0, y0 + f, zFace, Grain.X)
        j.front(BLUE, x0, x1, y1 - f, y1, zFace, Grain.X)
        j.front(BLUE, x0, x0 + f, y0 + f, y1 - f, zFace, Grain.Y)
        j.front(BLUE, x1 - f, x1, y0 + f, y1 - f, zFace, Grain.Y)

        j.up(BLUE, x0 + f, x1 - f, y0 + f, zSign, zFace, Grain.X)
        j.down(BLUE, x0 + f, x1 - f, y1 - f, zSign, zFace, Grain.X)
        j.right(BLUE, x0 + f, y0 + f, y1 - f, zSign, zFace, Grain.Y)
        j.left(BLUE, x1 - f, y0 + f, y1 - f, zSign, zFace, Grain.Y)

        j.front(Materials.SIGN_LIT, x0 + f, x1 - f, y0 + f, y1 - f, zSign, Grain.X)
    }

    // ====================================================================
    //  The doors
    // ====================================================================

    /**
     * One leaf, in the console room.
     *
     * Authored in the same coordinates as the rest of the box — the sink is
     * moved so that the plan's doorway plane lands on the room's — which means
     * a door is drawn from the same numbers whichever side it is seen from.
     *
     * [side] is -1 for the left leaf as you face the box, +1 for the right.
     * The left carries the telephone notice and the strip that covers the
     * meeting of the two; the right carries the badge, the handle and the lock.
     */
    fun leaf(prefix: String, side: Int, roomX: Float, roomZ: Float): List<Part> {
        val s = PartSink(prefix)
        val j = Joiner(s)

        s.push()
        // Plan to room: the doorway plane onto the room's, the base's top onto
        // the room's floor.
        s.translate(roomX, -P.BASE_TOP, roomZ - D_PLANE)

        val left = side < 0
        val xa = MEETING_GAP
        val xb = P.X_LEAF_EDGE
        val y0 = P.BASE_TOP + SILL_GAP
        val y1 = P.Y_DOOR_TOP - HEAD_GAP

        j.mirrorX = left
        j.grainShiftU = if (left) 0.91f else 1.47f
        j.grainShiftV = if (left) 0.23f else 0.58f

        // Outside face, then the same joinery again on the inside: the leaf
        // is a sheet between two frames, so its two faces are alike.
        panelledFace(j, xa, xb, y0, y1, P.D_WALL, if (left) Furniture.NOTICE else Furniture.BADGE)
        j.mirrorZ = true
        j.mirrorZAbout = D_PLANE
        panelledFace(j, xa, xb, y0, y1, P.D_WALL, Furniture.NONE)
        j.mirrorZ = false

        // The four edges of the leaf.
        j.left(BLUE, xa, y0, y1, P.D_WALL_INNER, P.D_WALL, Grain.Y)
        j.right(BLUE, xb, y0, y1, P.D_WALL_INNER, P.D_WALL, Grain.Y)
        j.up(BLUE, xa, xb, y1, P.D_WALL_INNER, P.D_WALL, Grain.X)
        j.down(BLUE, xa, xb, y0, P.D_WALL_INNER, P.D_WALL, Grain.X)

        j.mirrorX = false
        if (left) {
            centreStrip(j, y0, y1)
            noticeFurniture(s)
        } else {
            badge(s)
            handleAndLock(s)
        }

        s.pop()
        return s.build()
    }

    /** Lettering and pull for the telephone notice. Mirrored coordinates: the left leaf. */
    private fun noticeFurniture(s: PartSink) {
        val cx = -(P.X_PANEL_NEAR + P.X_PANEL_FAR) * 0.5f
        val yb = P.Y_PANEL[P.PANEL_NOTICE] + P.NOTICE_FRAME
        val z = P.D_WALL - P.CHAMFER - P.MUNTIN_SETBACK - P.NOTICE_INSET + 0.0006f
        val h = P.NOTICE_HEIGHT

        fun line(text: String, fromTop: Float, cap: Float, spacing: Float = 0.06f) {
            s.push()
            s.translate(cx, yb + h - fromTop * h - cap, z)
            val natural = Lettering.width(text, cap, Lettering.Face.SERIF, 1f, spacing)
            val fit = minOf(1f, P.NOTICE_WIDTH * 0.90f / natural.coerceAtLeast(1e-6f))
            Lettering.text(s, text, cap, 0.0004f, Materials.SIGN_BLACK, fit, Lettering.Face.SERIF, spacing)
            s.pop()
        }
        // Wording as it stands on the prop. Sizes are provisional.
        line("POLICE TELEPHONE", 0.070f, 0.015f)
        line("FREE", 0.170f, 0.026f)
        line("FOR USE OF", 0.270f, 0.013f)
        line("PUBLIC", 0.340f, 0.026f)
        line("ADVICE & ASSISTANCE", 0.485f, 0.0105f)
        line("OBTAINABLE IMMEDIATELY", 0.540f, 0.0105f)
        line("OFFICER & CARS", 0.655f, 0.0105f)
        line("RESPOND TO ALL CALLS", 0.710f, 0.0105f)
        line("PULL TO OPEN", 0.830f, 0.024f)

        // The little door's pull, on the edge nearest the middle of the box.
        s.push()
        s.translate(-(P.X_PANEL_NEAR + P.NOTICE_FRAME * 0.5f), yb + h * 0.5f, P.D_WALL - P.CHAMFER - P.MUNTIN_SETBACK)
        pull(s, 0.130f, 0.006f, 0.022f)
        s.pop()
    }

    /** The St John Ambulance badge, on the panel of the right leaf. */
    private fun badge(s: PartSink) {
        val cx = (P.X_PANEL_NEAR + P.X_PANEL_FAR) * 0.5f
        val cy = P.Y_PANEL[P.PANEL_NOTICE] + P.PANEL_HEIGHT * 0.5f
        val r = P.BADGE_DIAMETER * 0.5f
        s.push()
        s.translate(cx, cy, P.D_WALL - P.PANEL_RECESS)
        // Turn the frame so local +y points out of the door.
        s.rotateX(PI * 0.5f)

        s.m(Materials.PAINT_WHITE_TRIM).disc(r, 0.0010f, 40, true)
        s.m(Materials.SIGN_BLACK).disc(r * 0.90f, 0.0014f, 40, true)

        // The eight-pointed cross, as eight convex quads round the centre.
        val reach = r * 0.74f
        val spread = 38f * (PI / 180f)
        val inner = 13f * (PI / 180f)
        val rIn = reach * 0.16f
        val lift = 0.0018f
        val n = Vec3(0f, 1f, 0f)
        fun p(angle: Float, radius: Float) = Vec3(cos(angle) * radius, lift, sin(angle) * radius)
        val b = s.m(Materials.PAINT_WHITE_TRIM)
        for (k in 0 until 4) {
            val a = k * (PI * 0.5f) + PI * 0.25f
            val notch = p(a, reach * 0.52f)
            val mid = p(a, rIn)
            b.face(notch, p(a - spread, reach), p(a - inner, rIn), mid, n)
            b.face(p(a + inner, rIn), p(a + spread, reach), notch, mid, n)
        }
        s.pop()
    }

    /** The door handle and the lock, both on the right leaf's meeting stile. */
    private fun handleAndLock(s: PartSink) {
        val x = (P.X_STRIP + P.X_PANEL_NEAR - P.CHAMFER) * 0.5f
        val yPanel = P.Y_PANEL[P.PANEL_NOTICE] + P.PANEL_HEIGHT * 0.5f
        s.push()
        s.translate(x, yPanel, P.D_WALL)
        pull(s, 0.150f, 0.008f, 0.034f)
        s.pop()

        // The lock, in the rail below.
        val yRail = (P.Y_PANEL[P.PANEL_NOTICE - 1] + P.PANEL_HEIGHT + P.Y_PANEL[P.PANEL_NOTICE]) * 0.5f
        s.push()
        s.translate(x, yRail, P.D_WALL)
        s.rotateX(PI * 0.5f)
        s.m(Materials.BRASS_WORN).lathe(
            listOf(
                ProfilePoint(0.019f, 0f, true), ProfilePoint(0.019f, 0.003f),
                ProfilePoint(0.017f, 0.005f, true), ProfilePoint(0.012f, 0.005f),
                ProfilePoint(0.012f, 0.009f, true), ProfilePoint(0f, 0.009f)
            ), 28
        )
        s.pop()
    }

    /**
     * A plain bar pull standing off the surface on two short legs.
     * Built upright, centred on the origin, growing in +z.
     */
    private fun pull(s: PartSink, length: Float, radius: Float, standoff: Float) {
        val half = length * 0.5f
        val bend = radius * 2.2f
        val path = ArrayList<Vec3>()
        path.add(Vec3(0f, -half, 0f))
        path.add(Vec3(0f, -half, standoff - bend))
        for (k in 1..4) {
            val t = k / 4f * (PI * 0.5f)
            path.add(Vec3(0f, -half + bend * (1f - cos(t)), standoff - bend + bend * sin(t)))
        }
        for (k in 4 downTo 0) {
            val t = k / 4f * (PI * 0.5f)
            path.add(Vec3(0f, half - bend * (1f - cos(t)), standoff - bend + bend * sin(t)))
        }
        path.add(Vec3(0f, half, 0f))
        s.m(Materials.CHROME).tube(path, radius, 12, capEnds = false)
        for (sy in intArrayOf(-1, 1)) {
            s.push().translate(0f, sy * half, 0f).rotateX(PI * 0.5f)
            s.m(Materials.CHROME).lathe(
                listOf(ProfilePoint(radius * 2.1f, 0f, true), ProfilePoint(radius * 1.9f, 0.003f), ProfilePoint(radius, 0.004f)), 16
            )
            s.pop()
        }
    }
}
