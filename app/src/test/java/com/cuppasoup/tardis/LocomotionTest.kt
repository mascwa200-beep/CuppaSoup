package com.cuppasoup.tardis

import com.cuppasoup.tardis.char.Doctor
import com.cuppasoup.tardis.char.Locomotion
import com.cuppasoup.tardis.math.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * A walk lives or dies on one property: a foot on the ground does not move.
 * Everything else about a gait can be slightly wrong and still read; a sliding
 * foot cannot, and it is exactly the failure that looks fine frame by frame and
 * obviously broken in motion.
 */
class LocomotionTest {

    @Test
    fun aPlantedFootDoesNotSlide() {
        val loco = Locomotion()
        // Run the gait up to full so the stride is at its real length.
        repeat(200) { loco.update(1f / 60f, true, 0f) }
        assertTrue("gait should be at full, got ${loco.gait}", loco.gait > 0.99f)

        // Sample one leg right through a stance, stepping the body forward.
        val foot = Vec3()
        val samples = ArrayList<Vec3>()
        repeat(40) {
            loco.update(1f / 60f, true, 0f)
            val p = loco.phase
            if (p in 0.08f..0.42f) {
                loco.foot(foot, p, "L")
                samples.add(foot.copy())
            }
        }
        assertTrue("expected to catch a stance, got ${samples.size} samples", samples.size > 4)

        // Consecutive stance samples must be within floating-point noise of
        // each other: the world position of a planted foot is constant.
        for (i in 1 until samples.size) {
            val slip = samples[i].distance(samples[i - 1])
            assertTrue("foot slipped $slip m between frames of stance", slip < 2e-3f)
        }
    }

    @Test
    fun aFootInSwingLeavesTheGround() {
        val loco = Locomotion()
        repeat(200) { loco.update(1f / 60f, true, 0f) }
        val foot = Vec3()
        var highest = 0f
        for (k in 0..20) {
            loco.foot(foot, 0.5f + k / 40f, "L")
            // Measured above the ankle's standing height, since that is what a
            // foot target is — not a point on the floor.
            val lift = foot.y - Doctor.ANKLE
            if (lift > highest) highest = lift
        }
        assertTrue("swing should lift the foot, peaked at $highest", highest > 0.05f)
    }

    @Test
    fun theLegsAreHalfACycleApart() {
        val loco = Locomotion()
        repeat(200) { loco.update(1f / 60f, true, 0f) }
        val l = Vec3()
        val r = Vec3()
        loco.foot(l, loco.phase, "L")
        loco.foot(r, (loco.phase + 0.5f) % 1f, "R")
        // Never both off the ground at once — this is a walk, not a run.
        val down = Doctor.ANKLE + 1e-4f
        assertTrue("both feet airborne at phase ${loco.phase}", l.y <= down || r.y <= down)
    }

    @Test
    fun standingStillMeansStandingStill() {
        val loco = Locomotion()
        repeat(120) { loco.update(1f / 60f, false, 0f) }
        assertEquals(0f, loco.gait, 1e-4f)
        val start = loco.position.copy()
        repeat(60) { loco.update(1f / 60f, false, 0f) }
        assertEquals("must not drift while standing", 0.0, start.distance(loco.position).toDouble(), 1e-5)

        // And the feet sit flat, side by side.
        val l = Vec3()
        val r = Vec3()
        loco.foot(l, loco.phase, "L")
        loco.foot(r, (loco.phase + 0.5f) % 1f, "R")
        assertEquals(Doctor.ANKLE.toDouble(), l.y.toDouble(), 1e-5)
        assertEquals(Doctor.ANKLE.toDouble(), r.y.toDouble(), 1e-5)
        assertTrue("feet should be apart, not merged", abs(l.x - r.x) > 0.1f)
    }

    @Test
    fun theGaitEasesInAndOutRatherThanSnapping() {
        val loco = Locomotion()
        loco.update(1f / 60f, true, 0f)
        assertTrue("one frame of walking should not be full stride", loco.gait < 0.3f)
        repeat(200) { loco.update(1f / 60f, true, 0f) }
        assertTrue(loco.gait > 0.99f)
        repeat(200) { loco.update(1f / 60f, false, 0f) }
        assertEquals(0f, loco.gait, 1e-3f)
    }

    @Test
    fun walkingGoesWhereItIsPointed() {
        val loco = Locomotion()
        // Heading 0 is +Z in this project's convention.
        repeat(240) { loco.update(1f / 60f, true, 0f) }
        assertTrue("should have travelled along +Z, at ${loco.position}", loco.position.z > 1f)
        assertTrue("should not have drifted sideways", abs(loco.position.x) < 1e-3f)

        val turned = Locomotion()
        val quarter = (Math.PI / 2).toFloat()
        repeat(240) { turned.update(1f / 60f, true, quarter) }
        assertTrue("should have travelled along +X, at ${turned.position}", turned.position.x > 1f)
        assertTrue(abs(turned.position.z) < 1e-3f)
    }

    @Test
    fun theWholeFigurePosesWithoutTearingItself() {
        val loco = Locomotion()
        val skel = Doctor.skeleton()
        repeat(200) { loco.update(1f / 60f, true, 0.7f) }

        // Step through a full cycle and check every bone keeps its length.
        val thigh = Doctor.THIGH
        val shin = Doctor.SHIN
        repeat(60) {
            loco.update(1f / 60f, true, 0.7f)
            loco.apply(skel)
            for (side in listOf("L", "R")) {
                val hip = skel["hip$side"]
                val knee = skel["knee$side"]
                val ankle = skel["ankle$side"]
                assertEquals("thigh$side", thigh.toDouble(), hip.distance(knee).toDouble(), 2e-3)
                assertEquals("shin$side", shin.toDouble(), knee.distance(ankle).toDouble(), 2e-3)
                val sh = skel["shoulder$side"]
                val el = skel["elbow$side"]
                val wr = skel["wrist$side"]
                assertEquals("upperarm$side", Doctor.UPPER_ARM.toDouble(), sh.distance(el).toDouble(), 2e-3)
                assertEquals("forearm$side", Doctor.FOREARM.toDouble(), el.distance(wr).toDouble(), 2e-3)
            }
            for (p in skel.position) {
                assertTrue("joint went non-finite", p.x.isFinite() && p.y.isFinite() && p.z.isFinite())
            }
        }
    }

    @Test
    fun aHandAskedToReachActuallyGetsThere() {
        val loco = Locomotion()
        val skel = Doctor.skeleton()
        loco.position.set(0f, 0f, -0.7f)
        loco.update(1f / 60f, false, 0f)

        // Somewhere a console control could plausibly be.
        val control = Vec3(0.22f, 1.05f, -0.42f)
        loco.apply(skel, reachR = control)

        val wrist = skel["wristR"]
        assertTrue(
            "wrist should land on the control, got $wrist vs $control",
            wrist.distance(control) < 1e-3f
        )
        // And the arm must not have stretched to do it.
        assertEquals(
            Doctor.UPPER_ARM.toDouble(),
            skel["shoulderR"].distance(skel["elbowR"]).toDouble(), 2e-3
        )
    }

    @Test
    fun theJacketDoesNotSwallowTheFigure() {
        // The fault this replaced: a floor-length coat that hid the legs and
        // the arms, so the IK reach the other tests prove was invisible in
        // every frame. A hem below the knee must not come back silently.
        val skel = Doctor.skeleton()
        skel.resetToRest()
        val waistY = skel["waist"].y
        val kneeY = skel["kneeL"].y
        val hemY = waistY + Doctor.JACKET_HEM
        assertTrue(
            "jacket hem at $hemY must stay well above the knee at $kneeY",
            hemY > kneeY + 0.25f
        )
        // And it should still be a jacket, not a waistcoat.
        assertTrue("hem should be at or below the hip", hemY < skel["pelvis"].y + 0.06f)
    }

    @Test
    fun theFigureIsRoughlyPersonSized() {
        val skel = Doctor.skeleton()
        skel.resetToRest()
        assertEquals(1.83, skel["crown"].y.toDouble(), 0.03)
        assertEquals(0.0, skel["ankleL"].y.toDouble(), 0.12)
        val parts = Doctor.build()
        assertTrue("the figure should have geometry", parts.isNotEmpty())
        val tris = Doctor.triangleCount(parts)
        assertTrue("triangle budget sane for a phone, got $tris", tris in 1_000..60_000)
    }
}
