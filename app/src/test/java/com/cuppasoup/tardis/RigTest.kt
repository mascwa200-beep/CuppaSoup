package com.cuppasoup.tardis

import com.cuppasoup.tardis.anim.Rig
import com.cuppasoup.tardis.math.Mat4
import com.cuppasoup.tardis.math.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * IK is the piece of the character that is actually maths rather than taste,
 * and it fails in ways that look like animation bugs — an arm bending the wrong
 * way, a knee popping through a shin — so it is worth pinning down numerically
 * before anything is drawn on top of it.
 */
class RigTest {

    private val upper = 0.30f
    private val lower = 0.28f

    private fun assertNear(expected: Float, actual: Float, eps: Float = 1e-3f, msg: String = "") {
        assertTrue("$msg expected $expected got $actual", abs(expected - actual) < eps)
    }

    @Test
    fun theBonesKeepTheirLengthWhereverTheTargetIs() {
        val root = Vec3(0.1f, 1.4f, -0.2f)
        val pole = Vec3(0f, 0f, 1f)
        val targets = listOf(
            Vec3(0.1f, 1.0f, 0.1f),
            Vec3(0.4f, 1.4f, 0.0f),
            Vec3(0.1f, 1.9f, -0.2f),
            Vec3(-0.3f, 1.2f, 0.25f)
        )
        for (t in targets) {
            val elbow = Rig.solveTwoBone(root, t, upper, lower, pole)
            assertNear(upper, root.distance(elbow), 1e-3f, "upper bone to $t")
            // The lower bone only reaches the target when the target is in
            // range; what must never change is the bone's own length.
            val handAt = elbow + (t - elbow).normalised() * lower
            assertNear(lower, elbow.distance(handAt), 1e-3f, "lower bone to $t")
        }
    }

    @Test
    fun aReachableTargetIsActuallyReached() {
        val root = Vec3(0f, 1.4f, 0f)
        val pole = Vec3(0f, 0f, 1f)
        // Comfortably inside the annulus.
        val target = Vec3(0.25f, 1.15f, 0.15f)
        assertTrue("target must be in range", root.distance(target) < upper + lower)

        val elbow = Rig.solveTwoBone(root, target, upper, lower, pole)
        assertNear(upper, root.distance(elbow), 1e-3f, "upper")
        assertNear(lower, elbow.distance(target), 1e-3f, "lower reaches the target")
    }

    @Test
    fun anOutOfReachTargetStraightensTheLimbTowardsIt() {
        val root = Vec3(0f, 1.4f, 0f)
        val pole = Vec3(0f, 0f, 1f)
        val target = Vec3(3f, 1.4f, 0f)   // far beyond upper + lower

        val elbow = Rig.solveTwoBone(root, target, upper, lower, pole)
        assertNear(upper, root.distance(elbow), 1e-3f, "upper")
        // Nearly straight: the elbow should sit almost on the root-to-target line.
        val dir = (target - root).normalised()
        val alongLine = root + dir * upper
        assertTrue(
            "elbow $elbow should be close to the straightened position $alongLine",
            elbow.distance(alongLine) < 0.02f
        )
    }

    @Test
    fun theJointBendsTowardsThePole() {
        val root = Vec3(0f, 1.4f, 0f)
        val target = Vec3(0f, 1.0f, 0f)

        // Same limb, same target, opposite poles: the joint must go opposite ways.
        val fwd = Rig.solveTwoBone(root, target, upper, lower, Vec3(0f, 0f, 1f))
        val back = Rig.solveTwoBone(root, target, upper, lower, Vec3(0f, 0f, -1f))
        assertTrue("pole +Z should push the joint forward, got $fwd", fwd.z > 0.05f)
        assertTrue("pole -Z should push the joint back, got $back", back.z < -0.05f)
        // And symmetrically so.
        assertNear(fwd.z, -back.z, 1e-3f, "mirrored poles")
    }

    @Test
    fun aPoleParallelToTheLimbStillProducesABend() {
        // Degenerate input that a naive cross product turns into NaN.
        val root = Vec3(0f, 1.4f, 0f)
        val target = Vec3(0f, 1.0f, 0f)
        val elbow = Rig.solveTwoBone(root, target, upper, lower, Vec3(0f, -1f, 0f))
        assertTrue("elbow must be finite", elbow.x.isFinite() && elbow.y.isFinite() && elbow.z.isFinite())
        assertNear(upper, root.distance(elbow), 1e-3f, "upper")
    }

    @Test
    fun aTargetOnTheShoulderDoesNotBlowUp() {
        val root = Vec3(0.2f, 1.4f, 0f)
        val elbow = Rig.solveTwoBone(root, root.copy(), upper, lower, Vec3(0f, 0f, 1f))
        assertTrue("must be finite", elbow.x.isFinite() && elbow.y.isFinite() && elbow.z.isFinite())
        assertNear(upper, root.distance(elbow), 1e-3f, "upper")
    }

    @Test
    fun aimPointsABonesLocalYDownTheBone() {
        val from = Vec3(0.3f, 1.2f, -0.1f)
        val to = Vec3(0.3f, 0.8f, 0.2f)
        val m = Rig.aim(from, to, Vec3(0f, 0f, 1f))

        // The origin lands on the joint...
        val origin = m.transformPoint(Vec3(0f, 0f, 0f))
        assertTrue("origin at the joint, got $origin", origin.distance(from) < 1e-4f)
        // ...and a point one bone-length along local +Y lands on the far joint.
        val len = from.distance(to)
        val tip = m.transformPoint(Vec3(0f, len, 0f))
        assertTrue("tip at the far joint, got $tip vs $to", tip.distance(to) < 1e-3f)
    }

    @Test
    fun aimStaysOrthonormalSoBoneMeshesDoNotShear() {
        val m = Rig.aim(Vec3(0f, 1f, 0f), Vec3(0.4f, 0.6f, 0.3f), Vec3(0f, 0f, 1f), Mat4())
        val x = Vec3(m.m[0], m.m[1], m.m[2])
        val y = Vec3(m.m[4], m.m[5], m.m[6])
        val z = Vec3(m.m[8], m.m[9], m.m[10])
        assertNear(1f, x.length(), 1e-4f, "x unit")
        assertNear(1f, y.length(), 1e-4f, "y unit")
        assertNear(1f, z.length(), 1e-4f, "z unit")
        assertNear(0f, x.dot(y), 1e-4f, "x.y")
        assertNear(0f, y.dot(z), 1e-4f, "y.z")
        assertNear(0f, x.dot(z), 1e-4f, "x.z")
    }

    @Test
    fun aimIsARotationAndNeverAReflection() {
        // A reflection would mirror the part and turn its triangles to face
        // inward, which back-face culling then removes. It has to hold for the
        // fallback too, where the reference gives no roll.
        val cases = listOf(
            Triple(Vec3(0f, 1f, 0f), Vec3(0.4f, 0.6f, 0.3f), Vec3(0f, 0f, 1f)),
            Triple(Vec3(0f, 0f, 0f), Vec3(0f, 1f, 0f), Vec3(0f, 0f, 1f)),
            Triple(Vec3(0f, 0f, 0f), Vec3(0f, 0f, 1f), Vec3(0f, 0f, 1f)),
            Triple(Vec3(0f, 0f, 0f), Vec3(0f, -1f, 0f), Vec3(0f, 1f, 0f)),
            Triple(Vec3(1f, 2f, 3f), Vec3(1.5f, 1.2f, 2.1f), Vec3(1f, 0f, 0f))
        )
        for ((from, to, ref) in cases) {
            val m = Rig.aim(from, to, ref, Mat4())
            val x = Vec3(m.m[0], m.m[1], m.m[2])
            val y = Vec3(m.m[4], m.m[5], m.m[6])
            val z = Vec3(m.m[8], m.m[9], m.m[10])
            val c = x.cross(y)
            assertTrue("x cross y must be z for $from -> $to, got $c vs $z", c.distance(z) < 1e-4f)
        }
    }

    @Test
    fun aimTurnsABonesFrontTowardsItsReference() {
        // An upright bone with a forward reference keeps its local +z forward.
        val m = Rig.aim(Vec3(0f, 0f, 0f), Vec3(0f, 1f, 0f), Vec3(0f, 0f, 1f), Mat4())
        val front = m.transformDirection(Vec3(0f, 0f, 1f), Vec3())
        assertTrue("front $front", front.distance(Vec3(0f, 0f, 1f)) < 1e-4f)
        // With +y up the bone and +z forward, a rotation leaves +x where it was.
        val side = m.transformDirection(Vec3(1f, 0f, 0f), Vec3())
        assertTrue("side $side", side.distance(Vec3(1f, 0f, 0f)) < 1e-4f)
    }

    @Test
    fun aimSurvivesABoneParallelToItsReference() {
        val m = Rig.aim(Vec3(0f, 0f, 0f), Vec3(0f, 0f, 1f), Vec3(0f, 0f, 1f))
        for (v in m.m) assertTrue("no NaN in the aim matrix", v.isFinite())
        val tip = m.transformPoint(Vec3(0f, 1f, 0f))
        assertEquals(1.0, tip.z.toDouble(), 1e-3)
    }
}
