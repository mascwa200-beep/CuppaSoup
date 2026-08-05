package com.cuppasoup.tardis.world

import com.cuppasoup.tardis.math.Vec3
import com.cuppasoup.tardis.render.Portal
import com.cuppasoup.tardis.room.ConsoleRoomBuilder
import com.cuppasoup.tardis.math.TAU
import kotlin.math.cos
import kotlin.math.sin

/**
 * The doors, and the one fact both sides of them have to agree on.
 *
 * There is exactly one doorway in the ship, and you see it from either side.
 * The console room's door bay and the police box's door face are the same
 * opening, so their dimensions live here rather than being written twice.
 *
 * This is not tidiness for its own sake. The portal transform is rigid: a step
 * through one aperture lands at the matching point on the other. If the two
 * openings were different sizes, walking through the wide edge of the larger
 * one would put you inside the smaller one's wall. Matching them is what makes
 * the crossing safe, and a test guards it.
 *
 * The size is the police box's, because that is the constraint that cannot
 * move — the box is 1.37 m across the outside, so the doorway has to fit
 * within it. That also happens to be how the show has always shown it: the
 * doors you see from the console room are the police box doors.
 */
object Doorway {

    /** Clear width of the opening — both leaves. */
    const val WIDTH = 1.18f

    /** Clear height of the opening. */
    const val HEIGHT = 2.00f

    /**
     * Height of the aperture's centre above the floor on either side.
     *
     * The box's doors start at the top of its kerb rather than at ground
     * level, so the exterior aperture is lifted by that much and the interior
     * floor lines up with the threshold.
     */
    const val CENTRE_Y = HEIGHT * 0.5f

    /**
     * Where the exterior space sits in world coordinates.
     *
     * Far enough from the console room that the two can never intersect, share
     * a shadow volume, or be confused by a floating-point slip. They are two
     * genuinely separate places; the portal is the only thing joining them.
     */
    val EXTERIOR_ORIGIN = Vec3(0f, 0f, -420f)

    /**
     * The interior portal: in the console room's door bay, facing outward.
     *
     * [ConsoleRoomBuilder.doorBay] builds the bay at angle 0 and pushes the
     * wall out to +Z, so the aperture plane sits at z = WALL_RADIUS and travel
     * through it is along +Z. The wall slab is 0.28 m thick and the opening is
     * cut through its middle, so the portal plane sits on the slab's centre.
     */
    fun interiorPortal(): Portal {
        val a = ConsoleRoomBuilder.DOOR_BAY * (TAU / ConsoleRoomBuilder.BAYS)
        val r = ConsoleRoomBuilder.WALL_RADIUS
        return Portal(
            "interior_doors",
            Vec3(sin(a) * r, CENTRE_Y, cos(a) * r),
            Vec3(sin(a), 0f, cos(a)),
            WIDTH, HEIGHT
        )
    }

    /**
     * The exterior portal: the police box's door face, facing out into the
     * destination.
     *
     * The box is built with its doors on the +Z face, so this mirrors the
     * interior convention and the two normals both point along the direction
     * of travel — which is what [Portal] requires.
     *
     * The plane sits at the *inner* face of the door leaves, not the outer
     * skin of the box. That puts the leaves themselves on the far side of the
     * clip, so with the doors shut someone standing in the console room looks
     * out and sees the backs of the police box doors — which is exactly what
     * they should see, and it falls out of the geometry rather than being
     * special-cased.
     *
     * It is lifted by the height of the box's kerb, because the doors start at
     * the top of it rather than at ground level. The transform is rigid, so
     * that offset survives the crossing intact: the console room floor lines
     * up with the threshold, and the ground outside sits a step below it —
     * which is what a doorstep is.
     */
    fun exteriorPortal(): Portal = Portal(
        "exterior_doors",
        Vec3(
            EXTERIOR_ORIGIN.x,
            EXTERIOR_ORIGIN.y + PoliceBox.PLINTH_TOP + CENTRE_Y,
            EXTERIOR_ORIGIN.z + PoliceBox.DEPTH * 0.5f - PoliceBox.DOOR_PLANE_INSET
        ),
        Vec3(0f, 0f, 1f),
        WIDTH, HEIGHT
    )

    /** Builds both ends and links them. Returns interior to exterior. */
    fun linkedPair(): Pair<Portal, Portal> {
        val inside = interiorPortal()
        val outside = exteriorPortal()
        inside.link(outside)
        return inside to outside
    }
}
