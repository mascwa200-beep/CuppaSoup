package com.cuppasoup.tardis.room

import com.cuppasoup.tardis.console.Controls
import com.cuppasoup.tardis.math.DEG
import com.cuppasoup.tardis.math.PI
import com.cuppasoup.tardis.math.TAU
import com.cuppasoup.tardis.math.Vec3
import com.cuppasoup.tardis.math.lerp
import com.cuppasoup.tardis.mesh.Part
import com.cuppasoup.tardis.mesh.PartSink
import com.cuppasoup.tardis.mesh.ProfilePoint
import com.cuppasoup.tardis.render.Material
import com.cuppasoup.tardis.render.Materials
import com.cuppasoup.tardis.world.Doorway
import kotlin.math.cos
import kotlin.math.sin

/** A light fixed in the room, handed to the renderer as a real light source. */
class RoomLight(
    val position: Vec3,
    val colour: Vec3,
    val range: Float,
    val directional: Boolean = false
)

class RoomModel(val parts: List<Part>, val lights: List<RoomLight>) {
    val triangleCount: Int get() = parts.sumOf { it.mesh.triangleCount }
}

/**
 * The console room around the console.
 *
 * Twelve bays of roundel wall, a raised deck with a glass gantry, ribs arcing
 * up to a ceiling ring, and practical lights sitting in the alcoves. It matters
 * for more than dressing: with nothing around it the console had nothing to
 * reflect, and polished brass with nothing to reflect looks like plastic.
 */
object ConsoleRoomBuilder {

    const val BAYS = 12
    const val WALL_RADIUS = 6.6f
    const val WALL_HEIGHT = 5.4f
    const val DECK_RADIUS = 3.15f
    const val DECK_HEIGHT = 0.0f
    /** Which bay carries the doors out of the ship. */
    const val DOOR_BAY = 0

    fun build(): RoomModel {
        val s = PartSink("room_")
        val lights = ArrayList<RoomLight>()

        floor(s)
        deck(s)
        for (i in 0 until BAYS) {
            val a = i * (TAU / BAYS)
            if (i == DOOR_BAY) doorBay(s, a) else wallBay(s, a, i, lights)
        }
        ribs(s)
        ceiling(s, lights)
        return RoomModel(s.build(), lights)
    }

    // --------------------------------------------------------------- floor

    private fun floor(s: PartSink) {
        // Outer floor: dark plate with a worn walkway ring.
        s.push().translate(0f, -0.30f, 0f)
        s.m(Materials.IRON_CAST).lathe(
            // Up the rim, then in across the top: the top is the floor, and
            // has to face up.
            listOf(ProfilePoint(WALL_RADIUS + 0.6f, 0f), ProfilePoint(WALL_RADIUS + 0.6f, 0.30f, true), ProfilePoint(0f, 0.30f)),
            BAYS * 4
        )
        s.pop()

        // Radial floor ribs, catching the light from above.
        for (i in 0 until BAYS * 2) {
            val a = i * (TAU / (BAYS * 2)) + 0.05f
            s.push()
            s.rotateY(a)
            s.translate(0f, 0.012f, (DECK_RADIUS + WALL_RADIUS) * 0.5f)
            s.m(Materials.BRASS_WORN).box(0.055f, 0.020f, WALL_RADIUS - DECK_RADIUS)
            s.pop()
        }
    }

    /** The raised deck the console stands on, with a glass gantry floor. */
    private fun deck(s: PartSink) {
        // Deck edge: a stepped brass kerb.
        s.push().translate(0f, 0f, 0f)
        s.m(Materials.BRASS_WORN).lathe(
            listOf(
                ProfilePoint(DECK_RADIUS, -0.02f, true),
                ProfilePoint(DECK_RADIUS + 0.10f, 0.06f),
                ProfilePoint(DECK_RADIUS + 0.08f, 0.16f, true),
                ProfilePoint(DECK_RADIUS - 0.02f, 0.20f)
            ), BAYS * 6
        )
        s.pop()

        // Glass gantry panels, lit from beneath — a signature of the set.
        s.push().translate(0f, 0.185f, 0f)
        s.m(Materials.GLASS_SMOKED).disc(DECK_RADIUS - 0.02f, 0f, BAYS * 6, true, 1.45f)
        s.pop()
        s.push().translate(0f, 0.05f, 0f)
        s.m(Materials.FLOOR_GLOW).disc(DECK_RADIUS - 0.05f, 0f, BAYS * 4, true, 1.5f)
        s.pop()
        // Deck grating inside the gantry ring.
        s.push().translate(0f, 0.19f, 0f)
        s.m(Materials.DECK_GRATING).disc(1.5f, 0f, 48, true)
        s.pop()

        // Radial glazing bars over the gantry.
        for (i in 0 until BAYS * 2) {
            val a = i * (TAU / (BAYS * 2))
            s.push()
            s.rotateY(a)
            s.translate(0f, 0.20f, (1.5f + DECK_RADIUS) * 0.5f)
            s.m(Materials.STEEL_DARK).box(0.048f, 0.028f, DECK_RADIUS - 1.5f)
            s.pop()
        }

        // Steps down from the deck at the four cardinal bays.
        for (k in 0 until 4) {
            val a = k * (TAU / 4f) + (TAU / BAYS) * 0.5f
            s.push()
            s.rotateY(a)
            for (step in 0 until 2) {
                s.push()
                s.translate(0f, 0.13f - step * 0.075f, DECK_RADIUS + 0.16f + step * 0.24f)
                s.m(Materials.IRON_CAST).box(1.10f - step * 0.06f, 0.055f, 0.24f)
                s.pop()
            }
            s.pop()
        }
    }

    // ---------------------------------------------------------------- walls

    /**
     * One bay of roundel wall.
     *
     * The roundels are real geometry rather than a texture: at this distance
     * their silhouette against the wall is most of what reads, and a flat
     * normal map gives itself away the moment the camera moves.
     */
    private fun wallBay(s: PartSink, angle: Float, index: Int, lights: MutableList<RoomLight>) {
        val bayWidth = 2f * WALL_RADIUS * sin(PI / BAYS)
        val alcove = index % 3 == 1

        s.push()
        s.rotateY(angle)
        s.translate(0f, WALL_HEIGHT * 0.5f, WALL_RADIUS)

        // Wall slab.
        s.m(Materials.ROUNDEL_WALL).box(bayWidth * 0.985f, WALL_HEIGHT, 0.28f)

        // Brass mullions down each side of the bay.
        for (sx in intArrayOf(-1, 1)) {
            s.push().translate(sx * bayWidth * 0.49f, 0f, -0.16f)
            s.m(Materials.BRASS_WORN).roundedBox(0.085f, WALL_HEIGHT, 0.10f, 0.018f, 3)
            s.pop()
        }

        if (alcove) {
            // A lit recess with a practical inside it.
            s.push().translate(0f, 0.35f, -0.24f)
            s.m(Materials.IRON_CAST).roundedBox(bayWidth * 0.62f, 2.5f, 0.24f, 0.05f, 3)
            s.push().translate(0f, 0f, -0.10f)
            s.m(Materials.FLOOR_GLOW).box(bayWidth * 0.52f, 2.3f, 0.04f)
            s.pop()
            s.pop()
            val p = s.pointHere(Vec3(0f, 0.35f, -1.15f))
            lights.add(RoomLight(p, Vec3(3.0f, 2.05f, 1.05f), 7.0f))
        } else {
            // Roundels: four columns, five rows, recessed into the wall.
            val cols = 4
            val rows = 5
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val x = (c - (cols - 1) * 0.5f) * (bayWidth / cols) * 0.94f
                    val y = (r - (rows - 1) * 0.5f) * (WALL_HEIGHT / rows) * 0.90f
                    s.push()
                    s.translate(x, y, -0.145f)
                    s.rotateX(-PI * 0.5f)
                    val rr = minOf(bayWidth / cols, WALL_HEIGHT / rows) * 0.40f
                    // Recessed dish with a chamfered rim.
                    s.m(Materials.ROUNDEL_WALL).lathe(
                        listOf(
                            ProfilePoint(rr * 1.20f, 0f, true),
                            ProfilePoint(rr * 1.06f, 0.030f),
                            ProfilePoint(rr, 0.052f, true),
                            ProfilePoint(rr * 0.96f, 0.086f)
                        ), 28
                    )
                    // The frame is turned so local +y points into the room,
                    // so a cap that is to be seen from the room faces +y.
                    s.m(Materials.BRASS_WORN).disc(rr * 0.96f, 0.086f, 28, true)
                    // A few roundels are lit from behind.
                    if ((r * cols + c + index) % 7 == 0) {
                        s.m(Materials.PANEL_BACKLIGHT).disc(rr * 0.90f, 0.088f, 24, true)
                    }
                    s.pop()
                }
            }
        }
        s.pop()
    }

    /** The bay carrying the doors out of the ship. */
    private fun doorBay(s: PartSink, angle: Float) {
        val bayWidth = 2f * WALL_RADIUS * sin(PI / BAYS)
        s.push()
        s.rotateY(angle)
        s.translate(0f, WALL_HEIGHT * 0.5f, WALL_RADIUS)

        // Surround, left as an opening in the middle for the portal.
        //
        // The size is not this room's to choose: it is the police box's
        // doorway seen from the inside, so it comes from Doorway and a test
        // holds the two ends to the same number. Get them out of step and a
        // step through the wide edge of one lands inside the other's wall.
        val openW = Doorway.WIDTH
        val openH = Doorway.HEIGHT
        for (sx in intArrayOf(-1, 1)) {
            val w = (bayWidth - openW) * 0.5f
            s.push().translate(sx * (openW + w) * 0.5f, 0f, 0f)
            s.m(Materials.ROUNDEL_WALL).box(w, WALL_HEIGHT, 0.28f)
            s.pop()
        }
        // Head over the opening, spanning from its top to the top of the wall.
        // Local y is measured from the wall's centre, so the opening's top sits
        // at openH - WALL_HEIGHT/2.
        val openTop = openH - WALL_HEIGHT * 0.5f
        s.push().translate(0f, (openTop + WALL_HEIGHT * 0.5f) * 0.5f, 0f)
        s.m(Materials.ROUNDEL_WALL).box(openW, WALL_HEIGHT * 0.5f - openTop, 0.28f)
        s.pop()

        // Heavy brass door casing.
        s.push().translate(0f, -WALL_HEIGHT * 0.5f + openH * 0.5f, -0.14f)
        for (sx in intArrayOf(-1, 1)) {
            s.push().translate(sx * (openW * 0.5f + 0.06f), 0f, 0f)
            s.m(Materials.BRASS_WORN).roundedBox(0.115f, openH + 0.12f, 0.20f, 0.022f, 3)
            s.pop()
        }
        s.push().translate(0f, openH * 0.5f + 0.06f, 0f)
        s.m(Materials.BRASS_WORN).roundedBox(openW + 0.23f, 0.115f, 0.20f, 0.022f, 3)
        s.pop()
        // Fixings down the casing.
        for (sx in intArrayOf(-1, 1)) {
            for (k in 0 until 7) {
                s.push()
                s.translate(sx * (openW * 0.5f + 0.06f), (k - 3) * openH / 7f, -0.10f)
                // A screw is built head-up; turn it to face into the room.
                s.rotateX(-PI * 0.5f)
                Controls.screw(s, 0.010f, Materials.BRASS)
                s.pop()
            }
        }
        s.pop()
        s.pop()
    }

    // ----------------------------------------------------------------- ribs

    /** Curved ribs arcing from the deck edge up to the ceiling ring. */
    private fun ribs(s: PartSink) {
        for (i in 0 until 6) {
            // Offset so no rib arcs across the door bay. The ribs use x = cos a,
            // z = sin a, so the doorway out at +Z is a = TAU/4 — which the old
            // offset landed a rib squarely on top of, straight across the way
            // out of the ship.
            val a = i * (TAU / 6f) + (TAU / 6f)
            val path = ArrayList<Vec3>()
            for (k in 0..14) {
                val t = k / 14f
                // Out and up, leaning in at the top.
                val r = lerp(DECK_RADIUS + 0.55f, 1.55f, smooth(t))
                val y = lerp(0.05f, WALL_HEIGHT + 0.55f, t)
                val bow = sin(t * PI) * 0.85f
                path.add(Vec3(cos(a) * (r + bow), y, sin(a) * (r + bow)))
            }
            s.m(Materials.CORAL_STRUT).tube(path, 0.135f, 14, radiusEnd = 0.075f)

            // Brass bands round the rib.
            for (t in floatArrayOf(0.18f, 0.42f, 0.68f)) {
                val idx = (t * 14).toInt()
                val p = path[idx]
                val nxt = path[minOf(13, idx + 1)]
                s.push()
                s.translate(p.x, p.y, p.z)
                val d = (nxt - p).normalise()
                s.rotateY(kotlin.math.atan2(d.x, d.z))
                s.rotateX(kotlin.math.acos(d.y.coerceIn(-1f, 1f)))
                s.m(Materials.BRASS).torus(0.150f, 0.024f, 22, 8)
                s.pop()
            }
        }
    }

    private fun smooth(t: Float): Float = t * t * (3f - 2f * t)

    /** Ceiling ring, the rotor shaft's collar, and the overhead practicals. */
    private fun ceiling(s: PartSink, lights: MutableList<RoomLight>) {
        s.push().translate(0f, WALL_HEIGHT, 0f)
        s.m(Materials.IRON_CAST).lathe(
            // From the crown out and down to the wall, so the vault faces
            // the room beneath it.
            listOf(
                ProfilePoint(0.55f, 1.55f),
                ProfilePoint(2.0f, 1.45f, true),
                ProfilePoint(4.2f, 1.05f),
                ProfilePoint(WALL_RADIUS + 0.2f, 0.45f),
                ProfilePoint(WALL_RADIUS + 0.6f, 0f)
            ), BAYS * 4
        )
        s.pop()

        // A ring of downlights just inside the wall line.
        for (i in 0 until BAYS) {
            val a = i * (TAU / BAYS) + (TAU / BAYS) * 0.5f
            val r = WALL_RADIUS - 0.85f
            s.push()
            s.translate(cos(a) * r, WALL_HEIGHT + 0.28f, sin(a) * r)
            s.m(Materials.BRASS).lathe(
                listOf(
                    ProfilePoint(0.11f, -0.24f), ProfilePoint(0.115f, -0.20f, true),
                    ProfilePoint(0.155f, -0.10f), ProfilePoint(0.16f, 0f)
                ), 20
            )
            s.m(Materials.PANEL_BACKLIGHT).disc(0.108f, -0.235f, 20, false)
            s.pop()
            if (i % 2 == 0) {
                lights.add(
                    RoomLight(
                        Vec3(cos(a) * r, WALL_HEIGHT - 0.05f, sin(a) * r),
                        Vec3(4.2f, 2.9f, 1.5f), 6.5f
                    )
                )
            }
        }

        // The rotor shaft collar where the column passes through the ceiling.
        s.push().translate(0f, WALL_HEIGHT + 1.45f, 0f)
        s.m(Materials.BRASS_WORN).lathe(
            listOf(
                ProfilePoint(0.55f, -0.10f, true), ProfilePoint(0.50f, 0.05f),
                ProfilePoint(0.42f, 0.25f, true), ProfilePoint(0.40f, 0.55f)
            ), 40
        )
        s.pop()
    }
}
