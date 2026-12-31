package com.cuppasoup.tardis.world

import com.cuppasoup.tardis.console.Controls
import com.cuppasoup.tardis.math.Mat4
import com.cuppasoup.tardis.math.PI
import com.cuppasoup.tardis.math.TAU
import com.cuppasoup.tardis.math.Vec3
import com.cuppasoup.tardis.mesh.Part
import com.cuppasoup.tardis.mesh.PartSink
import com.cuppasoup.tardis.mesh.ProfilePoint
import com.cuppasoup.tardis.render.Materials
import com.cuppasoup.tardis.room.RoomLight
import kotlin.math.cos
import kotlin.math.sin

/**
 * The box, and the doors that belong to it.
 *
 * [shell] is the police box, and it lives in the destination. The two leaves do
 * **not**: they hang in the console room, hinged on the jambs of the interior
 * doorway, and they swing back into the room.
 *
 * That split is not a rendering trick, it is the show's own anatomy. Since 2005
 * there are no secondary doors — the police box doors open directly into the
 * console room, and they open inwards. So there is one pair of doors, they are
 * on the room's side of the doorway, and their outward face is what the
 * universe sees when they are shut.
 *
 * It also falls out cleanly: shut, the leaves sit just inside the aperture and
 * occlude the portal by ordinary depth testing, so no special case is needed to
 * stop you seeing through a closed door.
 */
class PoliceBoxModel(
    val shell: List<Part>,
    val leftLeaf: List<Part>,
    val rightLeaf: List<Part>,
    val lights: List<RoomLight>,
    /** Hinge axis for each leaf, in world space. */
    val leftHinge: Vec3,
    val rightHinge: Vec3
) {
    val triangleCount: Int
        get() = shell.sumOf { it.mesh.triangleCount } +
            leftLeaf.sumOf { it.mesh.triangleCount } +
            rightLeaf.sumOf { it.mesh.triangleCount }

    /**
     * Transform for a leaf at [open] (0 shut, 1 fully open).
     *
     * Inward, into the console room. Because the leaves are already room
     * geometry, swinging them that way moves them further from the portal
     * plane rather than through it — the arrangement the show uses turns out
     * to be the one that renders cleanly too.
     */
    fun leafTransform(hinge: Vec3, sign: Float, open: Float, out: Mat4 = Mat4()): Mat4 {
        out.identity()
        out.translate(hinge.x, hinge.y, hinge.z)
        out.rotateY(sign * open * PoliceBox.DOOR_SWING)
        out.translate(-hinge.x, -hinge.y, -hinge.z)
        return out
    }
}

/**
 * The police box, built to the prop rather than to what is convenient.
 *
 * 1.535 m square and 3.05 m to the top of the lamp. Those proportions are the
 * whole point: the box is the constraint the doorway was designed around, and
 * getting it a head too narrow — which it was — makes the silhouette wrong,
 * and the silhouette is the thing anyone recognises from across a field.
 *
 * This is the 2010 exterior: white window frames, black back-lit signs, the
 * St John Ambulance badge on the right door and the telephone notice on the
 * left. Lightly worn rather than battered.
 *
 * Everything is real geometry — panels, glazing bars, even the lettering. At
 * this size the silhouette of a frame against the sky is most of what reads,
 * and a normal map gives itself away the moment you walk past it.
 */
object PoliceBox {

    /** Footprint, outside the corner posts. */
    const val WIDTH = 1.430f
    const val DEPTH = 1.430f

    /** Top of the kerb the box stands on. */
    const val PLINTH_TOP = 0.075f

    /** Height of the panelled body, from the kerb to the underside of the signs. */
    const val BODY_HEIGHT = 2.100f

    /** Depth of the lit sign band above the body. */
    const val SIGN_HEIGHT = 0.230f

    /** Top of the body, where the sign band starts. */
    const val BODY_TOP = PLINTH_TOP + BODY_HEIGHT

    /** Top of the sign band, where the roof stack starts. */
    const val SIGN_TOP = BODY_TOP + SIGN_HEIGHT

    /** Top of the roof stack. */
    const val ROOF_TOP = 2.560f

    /** Top of the lamp — the reference overall height. */
    const val LAMP_TOP = 2.700f

    /** Corner post section. */
    const val POST = 0.09f

    /** Fully-open swing angle. */
    const val DOOR_SWING = 105f * (PI / 180f)

    /**
     * Which way each leaf turns to open **inward**.
     *
     * Real police boxes open outwards. The TARDIS does not, and never has —
     * the Doctor pushes, and the show made a running joke of it: the "PULL TO
     * OPEN" on the front is an instruction for the telephone panel, not for
     * the doors, which is the point the ship itself makes in The Doctor's Wife.
     *
     * This is why the leaves live in the console room rather than in the box
     * (see [PoliceBoxModel]), and it is what an earlier version of this file
     * got backwards for the convenience of the portal clip.
     */
    const val LEFT_LEAF_SIGN = 1f
    const val RIGHT_LEAF_SIGN = -1f

    /** Thickness of a door leaf. */
    const val DOOR_THICKNESS = 0.062f

    /**
     * How far a shut leaf's outer face sits behind the portal plane.
     *
     * It has to clear the leaf's own joinery, not just the leaf. The panel
     * frames stand [PROUD] off the face and the badge and notice stand off
     * that again, and anything poking past the plane is sliced off by the
     * oblique clip — which is what stripped the shut doors back to bare slabs
     * the first time. Setting them into the reveal is also what a door in a
     * frame actually does.
     */
    private const val DOOR_CLEARANCE = 0.078f

    /** Clear width between the corner posts — what the faces have to fit into. */
    const val CLEAR_WIDTH = WIDTH - POST * 2f

    private const val FACE_INSET = 0.052f

    /**
     * Frame members, from the plan's cutting list.
     *
     * The verticals are 90 mm stock and the horizontals are 140–190 mm, so a
     * rail is close to twice the width of a stile. Building both the same — as
     * this file did — is a large part of why the joinery read as drawn on: on
     * the real box the horizontals are visibly the heavier member.
     */
    private const val STILE = 0.090f
    private const val RAIL = 0.165f
    private const val PROUD = 0.035f

    /**
     * Where the joinery in a column of height [h] sits.
     *
     * Shared so the door furniture lands on the panels rather than floating
     * across the rails — the handle belongs at the top of the lower panel and
     * the notices in the middle of the upper one, and hand-picked offsets drift
     * the moment the proportions change.
     */
    private class ColumnLayout(val h: Float) {
        /**
         * A Mackenzie Trench face is two vertical sections, each of **four**
         * regularly spaced panels. On the TARDIS the top position is glazed,
         * which leaves three panels below the window — not the two an earlier
         * version of this file had.
         */
        val windowH = h * 0.20f
        val panelH = (h - RAIL * 5f - windowH) * (1f / 3f)
        val bottom = -h * 0.5f

        /** Centre of each of the three panels, bottom upward. */
        val panelY = FloatArray(3) { bottom + RAIL * (it + 1) + panelH * (it + 0.5f) }
        val windowY = bottom + RAIL * 4f + panelH * 3f + windowH * 0.5f

        /** The panel the door furniture lives on: second from the top. */
        val plaqueY get() = panelY[2]
        val handleY get() = panelY[1] + panelH * 0.34f

        /** Rail centres, bottom upward: sill, two intermediates, window sill, head. */
        val railY = FloatArray(5) { i ->
            if (i < 4) bottom + RAIL * (i + 0.5f) + panelH * i
            else bottom + RAIL * 4.5f + panelH * 3f + windowH
        }
    }

    fun build(): PoliceBoxModel {
        val s = PartSink("box_")
        val lights = ArrayList<RoomLight>()
        val o = Doorway.EXTERIOR_ORIGIN

        s.push()
        s.translate(o.x, o.y, o.z)

        plinth(s)
        corners(s)
        // Three solid faces; the fourth is the doors.
        for (i in 1..3) {
            s.push()
            s.rotateY(i * PI * 0.5f)
            solidFace(s)
            s.pop()
        }
        doorSurround(s)
        signBand(s, lights)
        roof(s)
        lamp(s, lights)

        s.pop()
        val shell = s.build()

        // The leaves hang in the *console room*, not in the box. Their hinges
        // are the jambs of the interior doorway, and they swing back into the
        // room from there.
        val inside = Doorway.interiorPortal()
        val jamb = Doorway.WIDTH * 0.5f
        val zPlane = inside.position.z - DOOR_CLEARANCE
        val leftHinge = Vec3(inside.position.x - jamb, inside.position.y, zPlane)
        val rightHinge = Vec3(inside.position.x + jamb, inside.position.y, zPlane)

        return PoliceBoxModel(
            shell,
            leaf("box_leafL_", -1f, leftHinge),
            leaf("box_leafR_", 1f, rightHinge),
            lights, leftHinge, rightHinge
        )
    }

    // ---------------------------------------------------------------- shell

    /** A shallow kerb so the box sits on the ground rather than floating on it. */
    private fun plinth(s: PartSink) {
        s.push().translate(0f, PLINTH_TOP * 0.5f, 0f)
        s.m(Materials.STEEL_DARK).box(WIDTH + 0.075f, PLINTH_TOP, DEPTH + 0.075f)
        s.pop()
    }

    private fun corners(s: PartSink) {
        for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) {
            s.push()
            s.translate(
                sx * (WIDTH - POST) * 0.5f,
                PLINTH_TOP + BODY_HEIGHT * 0.5f,
                sz * (DEPTH - POST) * 0.5f
            )
            s.m(Materials.PAINT_BLUE).roundedBox(POST, BODY_HEIGHT, POST, 0.010f, 2)
            s.pop()
        }
    }

    /**
     * One of the three solid faces: two panelled columns side by side.
     *
     * The columns are the same builder the door leaves use, because on the real
     * box they are the same joinery — which is why a police box reads as a
     * police box from any side, and why the doors are hard to pick out until
     * they open.
     */
    private fun solidFace(s: PartSink) {
        val w = CLEAR_WIDTH
        val h = BODY_HEIGHT
        s.push()
        s.translate(0f, PLINTH_TOP + h * 0.5f, DEPTH * 0.5f - FACE_INSET)

        // Backing slab behind both columns.
        s.m(Materials.PAINT_BLUE).box(w + 0.02f, h, 0.04f)
        for (sx in intArrayOf(-1, 1)) {
            s.push().translate(sx * w * 0.25f, 0f, 0.02f)
            panelledColumn(s, w * 0.5f, h)
            s.pop()
        }
        s.pop()
    }

    /**
     * One column of joinery: a window over two stacked panels.
     *
     * Built centred on the origin, growing forward in +z. This is the unit the
     * whole box is made of — three faces carry two of them, and each door leaf
     * is one.
     */
    private fun panelledColumn(s: PartSink, w: Float, h: Float, glazed: Boolean = true) {
        val m = Materials.PAINT_BLUE
        val l = ColumnLayout(h)

        // Rails and stiles, with a moulded edge rather than a square one. The
        // chamfer is what catches the light along a frame and turns a drawn-on
        // rectangle into joinery you can see the depth of.
        for (y in l.railY) {
            s.push().translate(0f, y, PROUD * 0.5f)
            s.m(m).roundedBox(w, RAIL, PROUD, 0.007f, 2)
            s.pop()
        }
        for (sx in intArrayOf(-1, 1)) {
            s.push().translate(sx * (w - STILE) * 0.5f, 0f, PROUD * 0.5f)
            s.m(m).roundedBox(STILE, h, PROUD, 0.007f, 2)
            s.pop()
        }
        // No filler inside the panel openings: the frame already stands proud
        // of the backing slab, and that *is* the recess. Adding a raised field
        // in the opening turns each panel into a glossy boss instead.

        // The window sits between the top two rails. The back of a door gets
        // the joinery but not a second sheet of glass — there is only one pane
        // in the opening, and it is already there.
        s.push().translate(0f, l.windowY, 0f)
        if (glazed) {
            window(s, w - STILE * 2f, l.windowH)
        } else {
            for (sx in intArrayOf(-1, 1)) {
                s.push().translate(sx * (w - RAIL) * 0.25f, 0f, PROUD * 0.5f)
                s.m(m).box(STILE * 0.6f, l.windowH, PROUD)
                s.pop()
            }
        }
        s.pop()
    }

    /**
     * A window: six frosted panes in a white frame.
     *
     * The glow through the glass does a lot of work — it is most of why the box
     * reads as occupied rather than as a prop standing in a field.
     */
    private fun window(s: PartSink, w: Float, h: Float) {
        val bar = 0.022f
        val glassZ = 0.010f

        // Glazing behind, set back so the bars stand in front of it.
        s.push().translate(0f, 0f, glassZ * 0.5f)
        s.m(Materials.WINDOW_FROSTED).box(w - bar, h - bar, glassZ)
        s.pop()

        val fz = glassZ + PROUD * 0.5f
        val white = Materials.PAINT_WHITE_TRIM
        // Perimeter frame.
        for (sy in intArrayOf(-1, 1)) {
            s.push().translate(0f, sy * (h - bar) * 0.5f, fz)
            s.m(white).box(w, bar, PROUD)
            s.pop()
        }
        for (sx in intArrayOf(-1, 1)) {
            s.push().translate(sx * (w - bar) * 0.5f, 0f, fz)
            s.m(white).box(bar, h, PROUD)
            s.pop()
        }
        // Four panes, not six. The plan gives two full-height outer lights
        // (103 x 350) and two half-height middle ones (103 x 175), so it is
        // three columns wide with a transom across the centre column only.
        for (k in intArrayOf(-1, 1)) {
            s.push().translate(k * w / 6f, 0f, fz)
            s.m(white).box(bar, h - bar * 2f, PROUD)
            s.pop()
        }
        s.push().translate(0f, 0f, fz)
        s.m(white).box(w / 3f - bar, bar, PROUD)
        s.pop()
    }

    /** The door face's fixed parts: the frame the leaves shut into. */
    private fun doorSurround(s: PartSink) {
        val w = CLEAR_WIDTH
        val h = BODY_HEIGHT
        val openW = Doorway.WIDTH
        val openH = Doorway.HEIGHT
        s.push()
        s.translate(0f, PLINTH_TOP + h * 0.5f, DEPTH * 0.5f - FACE_INSET)

        // Reveals down each side of the opening.
        val side = (w - openW) * 0.5f
        if (side > 0.001f) {
            for (sx in intArrayOf(-1, 1)) {
                s.push().translate(sx * (openW + side) * 0.5f, 0f, 0f)
                s.m(Materials.PAINT_BLUE).box(side, h, 0.06f)
                s.pop()
            }
        }
        // Head, from the top of the opening up to the top of the body.
        val openTop = -h * 0.5f + openH
        if (h * 0.5f - openTop > 0.001f) {
            s.push().translate(0f, (openTop + h * 0.5f) * 0.5f, 0f)
            s.m(Materials.PAINT_BLUE).box(openW, h * 0.5f - openTop, 0.06f)
            s.pop()
        }

        // Threshold plate, worn where every foot has crossed it.
        s.push().translate(0f, -h * 0.5f + 0.012f, 0.03f)
        s.m(Materials.BRASS_WORN).box(openW, 0.024f, 0.12f)
        s.pop()
        s.pop()
    }

    /**
     * One door leaf.
     *
     * Built in world space around its hinge so the renderer only has to rotate
     * it; the geometry never moves relative to the transform it is given.
     */
    private fun leaf(prefix: String, sign: Float, hinge: Vec3): List<Part> {
        val s = PartSink(prefix)
        val leafW = Doorway.WIDTH * 0.5f
        val openH = Doorway.HEIGHT

        s.push()
        // Centre of the leaf: half its width inboard of its hinge, and set
        // back from the doorway plane by its own thickness so the shut door
        // sits inside the room rather than in the aperture itself.
        s.translate(
            hinge.x - sign * leafW * 0.5f,
            hinge.y,
            hinge.z - DOOR_THICKNESS * 0.5f
        )

        // The leaf itself, then the same joinery as every other face. The
        // outward side is the one the world sees when the doors are shut, so
        // it is the side that carries the police box.
        s.m(Materials.PAINT_BLUE).box(leafW - 0.006f, openH, DOOR_THICKNESS)
        s.push().translate(0f, 0f, DOOR_THICKNESS * 0.5f)
        panelledColumn(s, leafW - 0.006f, openH)
        s.pop()

        // And again on the back, which faces the console room — an open door
        // shows its inside face for as long as it stands open, and a blank slab
        // there undoes the joinery on every other surface of the ship.
        s.push()
        s.translate(0f, 0f, -DOOR_THICKNESS * 0.5f)
        s.rotateY(PI)
        panelledColumn(s, leafW - 0.006f, openH, glazed = false)
        s.pop()

        val faceZ = DOOR_THICKNESS * 0.5f + PROUD
        val l = ColumnLayout(openH)
        // The notices sit on the upper panel, under the window, where they are
        // at eye height rather than round your knees.
        val handleY = l.handleY

        if (sign < 0f) {
            // Left door: the telephone notice.
            telephoneNotice(s, 0f, l.plaqueY, faceZ)
        } else {
            // Right door: the St John Ambulance badge, and the lock.
            stJohnBadge(s, 0f, l.plaqueY, faceZ)
            s.push().translate(-0.155f, handleY - 0.085f, faceZ + 0.004f)
            s.m(Materials.BRASS_WORN).lathe(
                listOf(
                    ProfilePoint(0.030f, 0f, true), ProfilePoint(0.028f, 0.010f),
                    ProfilePoint(0.011f, 0.014f, true), ProfilePoint(0.010f, 0.018f)
                ), 18
            )
            s.pop()
        }

        // Handle on the leading edge of each leaf.
        s.push()
        s.translate(-sign * (leafW * 0.5f - 0.075f), handleY, faceZ)
        s.rotateX(PI * 0.5f)
        s.m(Materials.BRASS).lathe(
            listOf(
                ProfilePoint(0.028f, 0f, true), ProfilePoint(0.028f, 0.016f),
                ProfilePoint(0.013f, 0.028f, true), ProfilePoint(0.012f, 0.080f),
                ProfilePoint(0.018f, 0.090f, true), ProfilePoint(0.016f, 0.104f)
            ), 18
        )
        s.pop()

        // Hinge knuckles on the outer edge.
        for (k in 0 until 3) {
            s.push()
            s.translate(sign * (leafW * 0.5f - 0.010f), (k - 1) * openH * 0.34f, 0f)
            s.rotateX(PI * 0.5f)
            s.m(Materials.BRASS_WORN).lathe(
                listOf(ProfilePoint(0.020f, -0.042f, true), ProfilePoint(0.020f, 0.042f)), 12
            )
            s.pop()
        }
        s.pop()
        return s.build()
    }

    /**
     * The notice on the left door.
     *
     * The two headline lines are real letters. The small print underneath is
     * fine bars, because at 12 mm cap height nothing would be readable anyway
     * and suggesting the block of text is more honest than extruding words
     * nobody can resolve.
     */
    private fun telephoneNotice(s: PartSink, x: Float, y: Float, z: Float) {
        val w = 0.285f
        val h = 0.345f
        s.push().translate(x, y, z)
        // White plate in a thin dark surround.
        s.m(Materials.SIGN_BLACK).box(w + 0.018f, h + 0.018f, 0.008f)
        s.push().translate(0f, 0f, 0.008f)
        s.m(Materials.PAINT_WHITE_TRIM).box(w, h, 0.006f)
        s.pop()

        val cap = 0.026f
        s.push().translate(0f, h * 0.5f - 0.055f, 0.012f)
        Lettering.text(s, "POLICE", cap, 0.004f, Materials.SIGN_BLACK, tracking = 0.95f)
        s.pop()
        s.push().translate(0f, h * 0.5f - 0.098f, 0.012f)
        Lettering.text(s, "TELEPHONE", cap * 0.82f, 0.004f, Materials.SIGN_BLACK, tracking = 0.92f)
        s.pop()

        // The body of the notice, suggested.
        for (k in 0 until 7) {
            val lw = w * (if (k % 3 == 2) 0.52f else 0.80f)
            s.push().translate(0f, h * 0.5f - 0.140f - k * 0.022f, 0.012f)
            s.m(Materials.SIGN_BLACK).box(lw, 0.007f, 0.003f)
            s.pop()
        }

        s.push().translate(0f, -h * 0.5f + 0.032f, 0.012f)
        Lettering.text(s, "PULL TO OPEN", 0.021f, 0.004f, Materials.SIGN_BLACK, tracking = 0.9f)
        s.pop()
        s.pop()
    }

    /**
     * The St John Ambulance badge on the right door.
     *
     * An eight-pointed cross: four arms, each notched between its neighbours.
     * Built as one extruded polygon rather than four overlapping quads so the
     * silhouette stays clean where the arms meet.
     */
    private fun stJohnBadge(s: PartSink, x: Float, y: Float, z: Float) {
        val r = 0.082f
        s.push()
        s.translate(x, y, z)
        // Turn the frame so local +Y points out of the door. Everything below is
        // then built with the same conventions as any other flat disc in the
        // project, instead of a lathe quietly lying on its back.
        s.rotateX(PI * 0.5f)

        // A dark roundel rather than a square plate — it is a badge, not a sign.
        s.m(Materials.SIGN_BLACK).disc(r * 1.30f, 0f, 28, true)

        // Eight points, not four: each arm carries a V-notch in its outer edge,
        // which is the whole difference between a Maltese cross and a plus sign.
        //
        // Built as eight convex quads rather than one polygon, because a
        // Maltese cross is deeply concave and MeshBuilder.prism fans its caps
        // from the first vertex — which folds a concave outline into a bowtie.
        val spread = 38f * (PI / 180f)
        val inner = 13f * (PI / 180f)
        val rIn = r * 0.16f
        val lift = 0.004f
        val n = Vec3(0f, 1f, 0f)
        fun p(angle: Float, radius: Float) = Vec3(cos(angle) * radius, lift, sin(angle) * radius)

        val b = s.m(Materials.PAINT_WHITE_TRIM)
        for (k in 0 until 4) {
            val a = k * (TAU / 4f) + PI * 0.25f
            // The notch has to bite deep enough to actually read as two points
            // per arm; shallow, it closes up and the cross reverts to four.
            val notch = p(a, r * 0.52f)
            val mid = p(a, rIn)
            // Each arm is two convex halves, wound to face +Y — which, given
            // how MeshBuilder emits a quad, means running from the outer edge
            // back in towards the middle.
            b.face(notch, p(a - spread, r), p(a - inner, rIn), mid, n)
            b.face(p(a + inner, rIn), p(a + spread, r), notch, mid, n)
        }
        s.pop()
    }

    // ----------------------------------------------------------------- top

    /** The lit fascia on all four faces. */
    private fun signBand(s: PartSink, lights: MutableList<RoomLight>) {
        val y = BODY_TOP + SIGN_HEIGHT * 0.5f
        val inner = CLEAR_WIDTH - 0.05f

        // The lettering has to fit the face it is on, so tighten the tracking
        // until it does rather than letting it run under the corner posts.
        val cap = 0.088f
        val text = "POLICE PUBLIC CALL BOX"
        val natural = Lettering.width(text, cap)
        val tracking = minOf(1f, (inner * 0.94f) / natural)

        for (i in 0 until 4) {
            s.push()
            s.rotateY(i * PI * 0.5f)
            s.translate(0f, y, DEPTH * 0.5f - 0.012f)

            // Black ground, recessed inside a proud blue surround.
            //
            // The surround has to be four bars, not a slab: as a slab it sits
            // in front of the black panel and buries both the sign and its
            // lettering, which is exactly what it did the first time.
            val gh = SIGN_HEIGHT - 0.062f
            s.m(Materials.SIGN_BLACK).box(inner, gh, 0.020f)
            // Soffit under the frieze, which overhangs the body all round.
            s.push().translate(0f, -SIGN_HEIGHT * 0.5f - 0.012f, 0.028f)
            s.m(Materials.PAINT_BLUE).box(CLEAR_WIDTH + 0.10f, 0.024f, 0.075f)
            s.pop()
            val bar = (SIGN_HEIGHT - gh) * 0.5f
            for (sy in intArrayOf(-1, 1)) {
                s.push().translate(0f, sy * (SIGN_HEIGHT - bar) * 0.5f, 0.014f)
                s.m(Materials.PAINT_BLUE).box(CLEAR_WIDTH + 0.02f, bar, 0.022f)
                s.pop()
            }
            for (sx in intArrayOf(-1, 1)) {
                s.push().translate(sx * (inner + 0.025f) * 0.5f, 0f, 0.014f)
                s.m(Materials.PAINT_BLUE).box(CLEAR_WIDTH + 0.02f - inner, SIGN_HEIGHT, 0.022f)
                s.pop()
            }
            // White lettering standing off the black.
            s.push().translate(0f, -cap * 0.5f, 0.012f)
            Lettering.text(s, text, cap, 0.006f, Materials.SIGN_WHITE, tracking)
            s.pop()
            s.pop()
        }

        lights.add(
            RoomLight(
                Vec3(
                    Doorway.EXTERIOR_ORIGIN.x,
                    Doorway.EXTERIOR_ORIGIN.y + y,
                    Doorway.EXTERIOR_ORIGIN.z + DEPTH * 0.5f + 0.40f
                ),
                Vec3(0.95f, 0.86f, 0.66f), 2.8f
            )
        )
    }

    /** A square footprint for the roof tiers. */
    private fun square(half: Float): List<FloatArray> = listOf(
        floatArrayOf(-half, -half), floatArrayOf(half, -half),
        floatArrayOf(half, half), floatArrayOf(-half, half)
    )

    /**
     * The roof: nested tiers with tapered sides.
     *
     * Four steps rather than the flat slabs it had before. The taper is what
     * gives the box its "wedding cake" top, and it catches the sun on four
     * separate angles, which is a good deal of what makes the silhouette read
     * as built rather than extruded.
     */
    private fun roof(s: PartSink) {
        val tiers = arrayOf(
            //   half-width, height, taper
            floatArrayOf(0.812f, 0.070f, 0.965f),
            floatArrayOf(0.772f, 0.095f, 0.930f),
            floatArrayOf(0.706f, 0.075f, 0.930f),
            floatArrayOf(0.648f, 0.065f, 0.900f)
        )
        var y = SIGN_TOP
        for (t in tiers) {
            s.push().translate(0f, y + t[1] * 0.5f, 0f)
            s.m(Materials.PAINT_BLUE).prism(square(t[0]), t[1], 0.006f, 0.006f, taper = t[2])
            s.pop()
            y += t[1]
        }
        // The apex block the lamp stands on.
        s.push().translate(0f, ROOF_TOP - 0.018f, 0f)
        s.m(Materials.PAINT_BLUE).box(0.150f, 0.036f, 0.150f)
        s.pop()
    }

    /** The Mackenzie Trench lamp: tapered base, ribbed glass, cage, cap, finial. */
    private fun lamp(s: PartSink, lights: MutableList<RoomLight>) {
        s.push().translate(0f, ROOF_TOP, 0f)

        s.m(Materials.BRASS_WORN).lathe(
            listOf(
                ProfilePoint(0.082f, 0f, true), ProfilePoint(0.076f, 0.024f),
                ProfilePoint(0.058f, 0.034f, true), ProfilePoint(0.056f, 0.046f)
            ), 20
        )
        s.m(Materials.LAMP_GLOW).lathe(
            listOf(
                ProfilePoint(0.054f, 0.046f, true), ProfilePoint(0.058f, 0.085f),
                ProfilePoint(0.054f, 0.150f, true), ProfilePoint(0.046f, 0.172f)
            ), 20
        )
        // Cage bars over the glass — they are what make it read as a lamp.
        for (k in 0 until 4) {
            s.push()
            s.rotateY(k * PI * 0.5f + PI * 0.25f)
            s.translate(0.057f, 0.108f, 0f)
            s.m(Materials.BRASS_WORN).box(0.009f, 0.128f, 0.009f)
            s.pop()
        }
        // Domed cap and finial.
        s.push().translate(0f, 0.172f, 0f)
        s.m(Materials.BRASS_WORN).lathe(
            listOf(
                ProfilePoint(0.052f, 0f, true), ProfilePoint(0.046f, 0.018f),
                ProfilePoint(0.026f, 0.036f, true), ProfilePoint(0.012f, 0.046f)
            ), 20
        )
        s.push().translate(0f, 0.046f, 0f)
        s.m(Materials.BRASS).lathe(
            listOf(
                ProfilePoint(0.014f, 0f, true), ProfilePoint(0.019f, 0.014f),
                ProfilePoint(0.010f, 0.030f, true), ProfilePoint(0.004f, 0.052f)
            ), 14
        )
        s.pop()
        s.pop()
        s.pop()

        lights.add(
            RoomLight(
                Vec3(
                    Doorway.EXTERIOR_ORIGIN.x,
                    Doorway.EXTERIOR_ORIGIN.y + ROOF_TOP + 0.11f,
                    Doorway.EXTERIOR_ORIGIN.z
                ),
                Vec3(5.5f, 4.6f, 3.2f), 5.0f
            )
        )
    }
}
