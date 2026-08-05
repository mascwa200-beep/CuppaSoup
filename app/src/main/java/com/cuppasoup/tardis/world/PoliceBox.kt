package com.cuppasoup.tardis.world

import com.cuppasoup.tardis.console.Controls
import com.cuppasoup.tardis.math.Mat4
import com.cuppasoup.tardis.math.PI
import com.cuppasoup.tardis.math.Vec3
import com.cuppasoup.tardis.mesh.Part
import com.cuppasoup.tardis.mesh.PartSink
import com.cuppasoup.tardis.mesh.ProfilePoint
import com.cuppasoup.tardis.render.Materials
import com.cuppasoup.tardis.room.RoomLight

/**
 * The box, with its doors able to swing.
 *
 * [shell] is everything fixed. The two leaves are separate so the renderer can
 * hinge them, because the doors are what gate the portal: shut, the box is
 * ordinary geometry and there is nothing to render through.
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
     * The doors open outward, away from the ship, which keeps them clear of
     * the portal plane at every angle — a leaf swinging inward would pass
     * through the aperture and get sliced by the oblique clip.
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
 * A 1960s Metropolitan Police public call box.
 *
 * Built to the real thing's proportions rather than to what is convenient:
 * 1.37 m square, a shade under three metres to the top of the lamp. That size
 * is the whole point — it is the constraint the doorway had to be designed
 * around, and it is what makes the room on the other side land.
 *
 * The panelling is real geometry: a recessed face with proud stiles and rails
 * over it. On a box this small the frame's silhouette against the sky is most
 * of what the eye reads, and a normal map gives itself away the moment you
 * walk past it.
 */
object PoliceBox {

    /** Footprint, outside the corner posts. */
    const val WIDTH = 1.37f
    const val DEPTH = 1.37f

    /** Top of the panelled body, under the roof stack. */
    const val BODY_HEIGHT = 2.30f

    /** Depth of the lit sign band above the body. */
    const val SIGN_HEIGHT = 0.30f

    /** Top of the roof slab. */
    const val ROOF_TOP = 2.86f

    /** Top of the lamp. */
    const val LAMP_TOP = 3.06f

    /** Corner post section. */
    const val POST = 0.10f

    /** How far the door leaves sit in front of the portal plane. */
    const val DOOR_PLANE_INSET = 0.06f

    /** Fully-open swing angle. */
    const val DOOR_SWING = 105f * (PI / 180f)

    /**
     * Which way each leaf turns to open outward.
     *
     * Outward matters: a leaf swinging into the box would pass through the
     * portal plane and be sliced in half by the oblique clip the moment anyone
     * looked out through the doors. A test holds both leaves to it.
     */
    const val LEFT_LEAF_SIGN = -1f
    const val RIGHT_LEAF_SIGN = 1f

    private const val FACE_INSET = 0.035f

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

        // Hinges on the outer edge of each leaf, on the door plane.
        val leafW = (Doorway.WIDTH) * 0.5f
        val zPlane = o.z + DEPTH * 0.5f - DOOR_PLANE_INSET
        val leftHinge = Vec3(o.x - leafW, o.y, zPlane)
        val rightHinge = Vec3(o.x + leafW, o.y, zPlane)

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
        s.push().translate(0f, 0.035f, 0f)
        s.m(Materials.STEEL_DARK).box(WIDTH + 0.07f, 0.07f, DEPTH + 0.07f)
        s.pop()
    }

    private fun corners(s: PartSink) {
        for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) {
            s.push()
            s.translate(sx * (WIDTH - POST) * 0.5f, BODY_HEIGHT * 0.5f + 0.07f, sz * (DEPTH - POST) * 0.5f)
            s.m(Materials.PAINT_BLUE).roundedBox(POST, BODY_HEIGHT, POST, 0.012f, 2)
            s.pop()
        }
    }

    /**
     * One panelled face: a recessed slab with a proud frame over it.
     *
     * Two columns by two rows, the upper row taller, which is the arrangement
     * on the real box and the reason it reads as a door even from behind.
     */
    private fun solidFace(s: PartSink) {
        val w = WIDTH - POST * 2f
        val h = BODY_HEIGHT
        s.push()
        s.translate(0f, h * 0.5f + 0.07f, DEPTH * 0.5f - FACE_INSET)

        // Recessed backing.
        s.m(Materials.PAINT_BLUE).box(w + 0.02f, h, 0.04f)
        frame(s, w, h)
        s.pop()
    }

    /** The proud stiles, rails and muntin that make the panels read. */
    private fun frame(s: PartSink, w: Float, h: Float) {
        val bar = 0.070f
        val proud = 0.030f
        val m = Materials.PAINT_BLUE
        // Top and bottom rails, and the mid rail dividing the two panel rows.
        // The mid rail sits above centre so the lower panels are the shorter pair.
        val midY = h * 0.5f - h * 0.58f
        for (y in floatArrayOf(h * 0.5f - bar * 0.5f, -h * 0.5f + bar * 0.5f, midY)) {
            s.push().translate(0f, y, proud * 0.5f + 0.02f)
            s.m(m).box(w, bar, proud)
            s.pop()
        }
        // Outer stiles and the centre muntin.
        for (x in floatArrayOf(-w * 0.5f + bar * 0.5f, w * 0.5f - bar * 0.5f, 0f)) {
            s.push().translate(x, 0f, proud * 0.5f + 0.02f)
            s.m(m).box(bar, h, proud)
            s.pop()
        }
    }

    /** The door face's fixed parts: the frame the leaves shut into. */
    private fun doorSurround(s: PartSink) {
        val w = WIDTH - POST * 2f
        val h = BODY_HEIGHT
        val openW = Doorway.WIDTH
        val openH = Doorway.HEIGHT
        s.push()
        s.translate(0f, h * 0.5f + 0.07f, DEPTH * 0.5f - FACE_INSET)

        // Reveals down each side of the opening and a head above it.
        val side = (w - openW) * 0.5f
        if (side > 0.001f) {
            for (sx in intArrayOf(-1, 1)) {
                s.push().translate(sx * (openW + side) * 0.5f, 0f, 0f)
                s.m(Materials.PAINT_BLUE).box(side, h, 0.06f)
                s.pop()
            }
        }
        // Head: from the top of the opening up to the top of the body.
        val openTop = -h * 0.5f + openH
        s.push().translate(0f, (openTop + h * 0.5f) * 0.5f, 0f)
        s.m(Materials.PAINT_BLUE).box(openW, h * 0.5f - openTop, 0.06f)
        s.pop()

        // Threshold plate.
        s.push().translate(0f, -h * 0.5f + 0.012f, 0.02f)
        s.m(Materials.BRASS_WORN).box(openW, 0.024f, 0.10f)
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
        val o = Doorway.EXTERIOR_ORIGIN

        s.push()
        // Centre of the leaf: half its width inboard of the hinge.
        s.translate(o.x + sign * leafW * 0.5f, o.y + openH * 0.5f + 0.07f, hinge.z + DOOR_PLANE_INSET * 0.5f)

        s.m(Materials.PAINT_BLUE).box(leafW - 0.006f, openH, DOOR_PLANE_INSET)

        // Two stacked panels per leaf, framed the same way as the solid faces.
        val bar = 0.062f
        val proud = 0.026f
        val midY = openH * 0.5f - openH * 0.58f
        for (y in floatArrayOf(openH * 0.5f - bar * 0.5f, -openH * 0.5f + bar * 0.5f, midY)) {
            s.push().translate(0f, y, DOOR_PLANE_INSET * 0.5f + proud * 0.5f)
            s.m(Materials.PAINT_BLUE).box(leafW - 0.006f, bar, proud)
            s.pop()
        }
        for (x in floatArrayOf(-(leafW - bar) * 0.5f, (leafW - bar) * 0.5f)) {
            s.push().translate(x, 0f, DOOR_PLANE_INSET * 0.5f + proud * 0.5f)
            s.m(Materials.PAINT_BLUE).box(bar, openH, proud)
            s.pop()
        }

        // Handle on the leading edge, and a keyhole escutcheon on the right leaf.
        s.push()
        s.translate(-sign * (leafW * 0.5f - 0.09f), -0.02f, DOOR_PLANE_INSET * 0.5f + 0.03f)
        s.rotateX(PI * 0.5f)
        s.m(Materials.BRASS).lathe(
            listOf(
                ProfilePoint(0.030f, 0f, true), ProfilePoint(0.030f, 0.018f),
                ProfilePoint(0.014f, 0.030f, true), ProfilePoint(0.013f, 0.085f),
                ProfilePoint(0.019f, 0.095f, true), ProfilePoint(0.017f, 0.110f)
            ), 18
        )
        s.pop()
        if (sign > 0f) {
            s.push().translate(-0.16f, -0.02f, DOOR_PLANE_INSET * 0.5f + 0.012f)
            s.m(Materials.BRASS).box(0.045f, 0.075f, 0.010f)
            s.pop()
        }

        // The phone panel: a small hinged door in the left leaf's upper panel,
        // with its "PULL TO OPEN" plate. It is the detail everyone checks for.
        if (sign < 0f) {
            s.push().translate(0.01f, openH * 0.22f, DOOR_PLANE_INSET * 0.5f + 0.014f)
            s.m(Materials.PAINT_BLUE).box(0.30f, 0.34f, 0.028f)
            s.push().translate(0f, 0f, 0.020f)
            s.m(Materials.BRASS_WORN).box(0.26f, 0.30f, 0.006f)
            s.pop()
            s.push().translate(0.10f, 0f, 0.022f)
            Controls.screw(s, 0.008f, Materials.BRASS)
            s.pop()
            s.pop()
            // The instruction plate below it.
            s.push().translate(0.01f, openH * 0.22f - 0.24f, DOOR_PLANE_INSET * 0.5f + 0.016f)
            s.m(Materials.SIGN_LIT).box(0.30f, 0.13f, 0.008f)
            s.pop()
        }

        // Hinge knuckles on the outer edge.
        for (k in 0 until 3) {
            s.push()
            s.translate(sign * (leafW * 0.5f - 0.012f), (k - 1) * openH * 0.34f, 0f)
            s.rotateX(PI * 0.5f)
            s.m(Materials.BRASS_WORN).lathe(
                listOf(ProfilePoint(0.022f, -0.045f, true), ProfilePoint(0.022f, 0.045f)), 12
            )
            s.pop()
        }
        s.pop()
        return s.build()
    }

    // ----------------------------------------------------------------- top

    /** The lit fascia on all four faces. */
    private fun signBand(s: PartSink, lights: MutableList<RoomLight>) {
        val y = BODY_HEIGHT + 0.07f + SIGN_HEIGHT * 0.5f
        for (i in 0 until 4) {
            s.push()
            s.rotateY(i * PI * 0.5f)
            s.translate(0f, y, DEPTH * 0.5f - 0.012f)
            // Recessed lit panel with a proud surround.
            s.m(Materials.SIGN_LIT).box(WIDTH - POST * 2f - 0.04f, SIGN_HEIGHT - 0.075f, 0.020f)
            s.push().translate(0f, 0f, 0.016f)
            s.m(Materials.PAINT_BLUE).box(WIDTH - POST * 2f, SIGN_HEIGHT, 0.018f)
            s.pop()
            s.pop()
        }
        // The fascia is genuinely lit, so it throws a little light of its own.
        lights.add(
            RoomLight(
                Vec3(
                    Doorway.EXTERIOR_ORIGIN.x,
                    Doorway.EXTERIOR_ORIGIN.y + y,
                    Doorway.EXTERIOR_ORIGIN.z + DEPTH * 0.5f + 0.35f
                ),
                Vec3(0.85f, 0.72f, 0.50f), 2.6f
            )
        )
    }

    private fun roof(s: PartSink) {
        val base = BODY_HEIGHT + SIGN_HEIGHT + 0.07f
        // Two tapering tiers with a fillet under them.
        s.push().translate(0f, base + 0.035f, 0f)
        s.m(Materials.PAINT_BLUE).box(WIDTH + 0.10f, 0.070f, DEPTH + 0.10f)
        s.pop()
        s.push().translate(0f, base + 0.115f, 0f)
        s.m(Materials.PAINT_BLUE).box(WIDTH + 0.02f, 0.090f, DEPTH + 0.02f)
        s.pop()
        s.push().translate(0f, base + 0.195f, 0f)
        s.m(Materials.PAINT_BLUE).box(WIDTH - 0.16f, 0.075f, DEPTH - 0.16f)
        s.pop()
        // Roof slab.
        s.push().translate(0f, ROOF_TOP - 0.030f, 0f)
        s.m(Materials.PAINT_BLUE).box(WIDTH - 0.30f, 0.060f, DEPTH - 0.30f)
        s.pop()
    }

    private fun lamp(s: PartSink, lights: MutableList<RoomLight>) {
        s.push().translate(0f, ROOF_TOP, 0f)
        // Base flange, glass, cap.
        s.m(Materials.BRASS_WORN).lathe(
            listOf(
                ProfilePoint(0.085f, 0f, true), ProfilePoint(0.080f, 0.022f),
                ProfilePoint(0.062f, 0.030f, true), ProfilePoint(0.060f, 0.042f)
            ), 20
        )
        s.m(Materials.LAMP_GLOW).lathe(
            listOf(
                ProfilePoint(0.058f, 0.042f, true), ProfilePoint(0.062f, 0.075f),
                ProfilePoint(0.058f, 0.132f, true), ProfilePoint(0.050f, 0.152f)
            ), 20
        )
        // Cage bars over the glass — they are what make it read as a lamp.
        for (k in 0 until 4) {
            s.push()
            s.rotateY(k * PI * 0.5f + PI * 0.25f)
            s.translate(0.061f, 0.097f, 0f)
            s.m(Materials.BRASS_WORN).box(0.010f, 0.115f, 0.010f)
            s.pop()
        }
        s.push().translate(0f, 0.152f, 0f)
        s.m(Materials.BRASS_WORN).lathe(
            listOf(
                ProfilePoint(0.056f, 0f, true), ProfilePoint(0.050f, 0.018f),
                ProfilePoint(0.020f, 0.038f, true), ProfilePoint(0.014f, 0.048f)
            ), 20
        )
        s.pop()
        s.pop()

        lights.add(
            RoomLight(
                Vec3(
                    Doorway.EXTERIOR_ORIGIN.x,
                    Doorway.EXTERIOR_ORIGIN.y + ROOF_TOP + 0.10f,
                    Doorway.EXTERIOR_ORIGIN.z
                ),
                Vec3(5.5f, 4.6f, 3.2f), 5.0f
            )
        )
    }
}
