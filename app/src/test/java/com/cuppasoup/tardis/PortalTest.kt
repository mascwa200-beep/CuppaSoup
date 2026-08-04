package com.cuppasoup.tardis

import com.cuppasoup.tardis.math.Mat4
import com.cuppasoup.tardis.math.PI
import com.cuppasoup.tardis.math.Vec3
import com.cuppasoup.tardis.render.Portal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * The portal is the piece with the most technical risk in the project, and it
 * is also the piece that is invisible when it works and catastrophic when it
 * does not. These prove the transform is a genuine bidirectional mapping before
 * any rendering is built on top of it.
 */
class PortalTest {

    /** Interior doorway at the origin facing +Z; exterior 400m away facing -X. */
    private fun pair(): Pair<Portal, Portal> {
        val inside = Portal("inside", Vec3(0f, 1.31f, 6.6f), Vec3(0f, 0f, 1f), 1.42f, 2.62f)
        val outside = Portal("outside", Vec3(400f, 1.31f, -250f), Vec3(-1f, 0f, 0f), 1.42f, 2.62f)
        inside.link(outside)
        return inside to outside
    }

    private fun assertVecNear(expected: Vec3, actual: Vec3, eps: Float = 1e-3f, msg: String = "") {
        val d = expected.distance(actual)
        assertTrue("$msg expected $expected got $actual (delta $d)", d < eps)
    }

    @Test
    fun linkingIsSymmetric() {
        val (a, b) = pair()
        assertTrue(a.linked === b)
        assertTrue(b.linked === a)
    }

    @Test
    fun aPointAtOneDoorwayMapsToTheOther() {
        val (inside, outside) = pair()
        // Dead centre of the aperture maps to dead centre of the other.
        assertVecNear(outside.position, inside.transformPoint(inside.position), msg = "centre")
        assertVecNear(inside.position, outside.transformPoint(outside.position), msg = "centre back")
    }

    @Test
    fun theTransformRoundTripsBothWays() {
        val (inside, outside) = pair()
        val probes = listOf(
            Vec3(0f, 1.31f, 6.6f),
            Vec3(0.4f, 1.9f, 5.2f),
            Vec3(-0.6f, 0.2f, 8.1f),
            Vec3(3.3f, 4.4f, -2.2f)
        )
        for (p in probes) {
            val there = inside.transformPoint(p)
            val back = outside.transformPoint(there)
            assertVecNear(p, back, msg = "round trip of $p")
        }
    }

    @Test
    fun goingThroughLeavesYouFacingAwayFromTheFarDoor() {
        val (inside, outside) = pair()
        // Walking forward through the inside door (along its +Z normal) must
        // come out of the outside door travelling along that door's normal,
        // not back into it. Get this wrong and you emerge facing the wall.
        val heading = inside.transformDirection(Vec3(0f, 0f, 1f))
        assertVecNear(outside.normal.normalised(), heading, 1e-3f, "exit heading")
    }

    @Test
    fun distanceFromTheDoorIsPreserved() {
        val (inside, _) = pair()
        // A metre back from one doorway is a metre out from the other; the
        // mapping is rigid, which is what stops the scale cheat being visible.
        val a = Vec3(0f, 1.31f, 6.6f - 1f)
        val b = Vec3(0.5f, 1.31f, 6.6f - 1f)
        val ta = inside.transformPoint(a)
        val tb = inside.transformPoint(b)
        assertEquals(a.distance(b).toDouble(), ta.distance(tb).toDouble(), 1e-3)
    }

    @Test
    fun signedDistanceHasTheRightSense() {
        val (inside, _) = pair()
        // In front of the doorway (further along +Z) is positive.
        assertTrue(inside.signedDistance(Vec3(0f, 1.31f, 7.6f)) > 0f)
        assertTrue(inside.signedDistance(Vec3(0f, 1.31f, 5.6f)) < 0f)
        assertEquals(0.0, inside.signedDistance(Vec3(0f, 1.31f, 6.6f)).toDouble(), 1e-4)
    }

    @Test
    fun crossingIsDetectedOnlyThroughTheAperture() {
        val (inside, _) = pair()
        // Inside the room is z < 6.6; going through means heading out to z > 6.6.
        val insideRoom = Vec3(0f, 1.31f, 6.2f)
        val through = Vec3(0f, 1.31f, 7.0f)
        assertTrue("straight through the middle", inside.crossed(insideRoom, through))

        // Same crossing, but well outside the door frame — that is a wall.
        assertFalse(
            "through the wall beside the door",
            inside.crossed(Vec3(4f, 1.31f, 6.2f), Vec3(4f, 1.31f, 7.0f))
        )

        // Too high to be the doorway.
        assertFalse(inside.crossed(Vec3(0f, 4.5f, 6.2f), Vec3(0f, 4.5f, 7.0f)))

        // Coming the other way is the linked portal's traversal, not this one's.
        assertFalse("wrong direction", inside.crossed(through, insideRoom))

        // Never reaching the plane is not a crossing.
        assertFalse(inside.crossed(insideRoom, Vec3(0f, 1.31f, 6.5f)))
    }

    @Test
    fun aFastStepCannotTunnelThroughTheDoorway() {
        val (inside, _) = pair()
        // Both endpoints far from the plane, but the segment passes through it.
        assertTrue(inside.crossed(Vec3(0f, 1.31f, -20f), Vec3(0f, 1.31f, 20f)))
    }

    @Test
    fun apertureBoundsMatchTheDoorFrame() {
        val (inside, _) = pair()
        assertTrue(inside.withinAperture(Vec3(0f, 1.31f, 6.6f)))
        assertTrue(inside.withinAperture(Vec3(0.6f, 2.5f, 6.6f)))
        assertFalse(inside.withinAperture(Vec3(0.9f, 1.31f, 6.6f)))
        assertFalse(inside.withinAperture(Vec3(0f, 3.0f, 6.6f)))
    }

    @Test
    fun cornersSpanTheAperture() {
        val (inside, _) = pair()
        val c = Array(4) { Vec3() }
        inside.corners(c)
        for (p in c) assertTrue("corner $p should sit on the aperture", inside.withinAperture(p))
        // Opposite corners are the full diagonal apart.
        val diag = kotlin.math.sqrt(1.42 * 1.42 + 2.62 * 2.62)
        assertEquals(diag, c[0].distance(c[2]).toDouble(), 1e-3)
    }

    @Test
    fun obliqueClipPutsTheNearPlaneOnThePortal() {
        val (inside, _) = pair()
        val eye = Vec3(0f, 1.31f, 9.0f)
        val view = Mat4().setLookAt(eye, inside.position, Vec3(0f, 1f, 0f))
        val proj = Mat4().setPerspective(60f * (PI / 180f), 1.6f, 0.05f, 100f)
        inside.applyObliqueNearClip(proj, view, inside.position, inside.normal)

        // A point on the portal plane must land exactly on the near plane,
        // i.e. clip z/w == -1 after the oblique adjustment.
        val vp = proj.copy().mul(view)
        val onPlane = Vec3(0.2f, 1.5f, 6.6f)
        val clip = FloatArray(4)
        val m = vp.m
        clip[0] = m[0] * onPlane.x + m[4] * onPlane.y + m[8] * onPlane.z + m[12]
        clip[1] = m[1] * onPlane.x + m[5] * onPlane.y + m[9] * onPlane.z + m[13]
        clip[2] = m[2] * onPlane.x + m[6] * onPlane.y + m[10] * onPlane.z + m[14]
        clip[3] = m[3] * onPlane.x + m[7] * onPlane.y + m[11] * onPlane.z + m[15]
        assertTrue("w must be positive in front of the camera", clip[3] > 0f)
        val ndcZ = clip[2] / clip[3]
        assertTrue("point on the portal plane should sit at the near plane, got $ndcZ", abs(ndcZ + 1f) < 1e-2f)
    }

    @Test
    fun geometryInFrontOfThePortalIsClippedAway() {
        val (inside, _) = pair()
        val eye = Vec3(0f, 1.31f, 9.0f)
        val view = Mat4().setLookAt(eye, inside.position, Vec3(0f, 1f, 0f))
        val proj = Mat4().setPerspective(60f * (PI / 180f), 1.6f, 0.05f, 100f)
        inside.applyObliqueNearClip(proj, view, inside.position, inside.normal)
        val vp = proj.copy().mul(view)

        // Something between the camera and the doorway — the sort of thing that
        // would otherwise draw over the view through it.
        val inFront = Vec3(0f, 1.31f, 7.5f)
        val m = vp.m
        val z = m[2] * inFront.x + m[6] * inFront.y + m[10] * inFront.z + m[14]
        val w = m[3] * inFront.x + m[7] * inFront.y + m[11] * inFront.z + m[15]
        assertTrue("geometry in front of the portal must fall outside the near plane", z / w < -1f)
    }
}
