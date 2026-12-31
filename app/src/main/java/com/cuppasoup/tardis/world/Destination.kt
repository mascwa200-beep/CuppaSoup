package com.cuppasoup.tardis.world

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

class DestinationModel(val parts: List<Part>, val lights: List<RoomLight>) {
    val triangleCount: Int get() = parts.sumOf { it.mesh.triangleCount }
}

/**
 * Where the box has landed.
 *
 * Deliberately spare for now: ground, sky and a sun. The point of this phase is
 * the doorway, and what matters through it is that the far space is real, lit
 * on its own terms, and at true scale. Dressing this out into somewhere worth
 * arriving is later work, and I would rather say that than pad it with clutter
 * that has to be thrown away.
 *
 * The sky is a banded dome rather than a single emissive shell — eight bands
 * of interpolated radiance cost eight draw calls and give an actual
 * horizon-to-zenith falloff, where one flat colour reads as a painted wall
 * from the first frame.
 */
object Destination {

    const val GROUND_RADIUS = 260f
    const val SKY_RADIUS = 300f
    private const val SKY_BANDS = 24

    fun build(): DestinationModel {
        val s = PartSink("dest_")
        val lights = ArrayList<RoomLight>()
        val o = Doorway.EXTERIOR_ORIGIN

        s.push()
        s.translate(o.x, o.y, o.z)

        ground(s)
        sky(s)
        rocks(s)

        s.pop()

        // The sun. Directional, warm, low enough to throw the box's shadow long.
        //
        // The radiance has to be daylight-scale, not room-scale. Lit at the
        // console room's levels the ground came out an order of magnitude
        // darker than its own sky, which reads as night with the lights on.
        lights.add(
            RoomLight(
                Vec3(-0.42f, -0.58f, -0.34f).normalise(),
                Vec3(8.4f, 7.6f, 6.4f), 0f, directional = true
            )
        )
        return DestinationModel(s.build(), lights)
    }

    private fun ground(s: PartSink) {
        // A shallow dish rather than a flat plate: a true plane meets the sky
        // dome in a dead-straight line that reads as a seam from any height.
        //
        s.m(Materials.GROUND).disc(GROUND_RADIUS, 0f, 96, true)
    }

    private fun sky(s: PartSink) {
        // Bands from horizon to zenith, each a lathe segment with its own
        // emissive. Wound so the inside faces are the ones we see.
        for (b in 0 until SKY_BANDS) {
            val t0 = b / SKY_BANDS.toFloat()
            val t1 = (b + 1) / SKY_BANDS.toFloat()
            val a0 = t0 * PI * 0.5f
            val a1 = t1 * PI * 0.5f
            // Listed from the top of the band down to its rim, so that the
            // surface faces inward and down, at the viewer. A dome is the one
            // surface you are always inside, so it runs the opposite way to
            // every other lathe in the project. Get it wrong and the sky is
            // silently culled and you see the clear colour instead, which
            // looks close enough to a sky to go unnoticed until you view it
            // through a portal that never clears.
            s.m(Materials.skyBand(smooth(t0))).lathe(
                listOf(
                    ProfilePoint(cos(a1) * SKY_RADIUS, sin(a1) * SKY_RADIUS * 0.62f),
                    ProfilePoint(cos(a0) * SKY_RADIUS, sin(a0) * SKY_RADIUS * 0.62f)
                ), 48
            )
        }
    }

    private fun smooth(t: Float): Float = t * t * (3f - 2f * t)

    /** A scatter of boulders, purely so the ground has a sense of scale. */
    private fun rocks(s: PartSink) {
        var seed = 0x5eed17
        fun rnd(): Float {
            seed = seed * 1103515245 + 12345
            return ((seed ushr 8) and 0xFFFF) / 65535f
        }
        for (i in 0 until 40) {
            val a = rnd() * TAU
            val r = 5f + rnd() * 70f
            val h = 0.25f + rnd() * 1.5f
            s.push()
            s.translate(cos(a) * r, -0.1f, sin(a) * r)
            s.rotateY(rnd() * TAU)
            s.scale(1f + rnd() * 0.8f, h, 0.8f + rnd() * 0.7f)
            s.m(Materials.GROUND).sphere(0.6f, 6, 8)
            s.pop()
        }
    }
}
