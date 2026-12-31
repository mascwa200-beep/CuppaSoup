package com.cuppasoup.tardis

import com.cuppasoup.tardis.math.Mat4
import com.cuppasoup.tardis.math.Vec3
import com.cuppasoup.tardis.room.ConsoleRoomBuilder
import com.cuppasoup.tardis.world.Doorway
import com.cuppasoup.tardis.world.PoliceBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The doorway is one opening seen from two sides, and almost everything that
 * can go wrong with the bigger-on-the-inside goes wrong here rather than in the
 * portal maths: the two ends drift apart, a leaf swings the wrong way, the
 * opening stops fitting inside the box. These pin all three down.
 */
class DoorwayTest {

    @Test
    fun bothEndsAreTheSameOpening() {
        val (inside, outside) = Doorway.linkedPair()
        assertEquals(inside.width.toDouble(), outside.width.toDouble(), 1e-6)
        assertEquals(inside.height.toDouble(), outside.height.toDouble(), 1e-6)
        assertEquals(Doorway.WIDTH.toDouble(), inside.width.toDouble(), 1e-6)
        assertEquals(Doorway.HEIGHT.toDouble(), inside.height.toDouble(), 1e-6)
    }

    @Test
    fun theOpeningFitsInsideTheBox() {
        // Between the corner posts, with the door reveals still having somewhere
        // to be. If this fails the box has to grow, not the doorway shrink into
        // something you cannot walk through.
        val clear = PoliceBox.WIDTH - PoliceBox.POST * 2f
        assertTrue("doorway $clear wide must contain ${Doorway.WIDTH}", Doorway.WIDTH < clear)
        assertTrue("doorway must clear the sign band", Doorway.HEIGHT < PoliceBox.BODY_HEIGHT)
        // And it has to be worth walking through.
        assertTrue("a person has to fit", Doorway.WIDTH > 0.9f && Doorway.HEIGHT > 1.9f)
    }

    @Test
    fun theInteriorEndSitsInTheRoomsDoorBay() {
        val inside = Doorway.interiorPortal()
        // Bay 0 is built at angle 0, pushed out to +Z.
        assertEquals(0.0, inside.position.x.toDouble(), 1e-4)
        assertEquals(ConsoleRoomBuilder.WALL_RADIUS.toDouble(), inside.position.z.toDouble(), 1e-4)
        assertEquals(Doorway.CENTRE_Y.toDouble(), inside.position.y.toDouble(), 1e-4)
        // Travel through it is outward, away from the console.
        assertTrue(inside.normal.z > 0.99f)
    }

    @Test
    fun stepingOutOfTheShipPutsYouOutsideTheBoxFacingAway() {
        val (inside, outside) = Doorway.linkedPair()
        // A pace short of the threshold, and a pace past it.
        val before = Vec3(0f, Doorway.CENTRE_Y, ConsoleRoomBuilder.WALL_RADIUS - 0.5f)
        val after = Vec3(0f, Doorway.CENTRE_Y, ConsoleRoomBuilder.WALL_RADIUS + 0.5f)
        assertTrue("that step goes through the doors", inside.crossed(before, after))

        val landed = inside.transformPoint(after)
        // Half a metre out from the box's door face, on its centre line.
        assertEquals(Doorway.EXTERIOR_ORIGIN.x.toDouble(), landed.x.toDouble(), 1e-3)
        assertEquals((outside.position.z + 0.5f).toDouble(), landed.z.toDouble(), 1e-3)
        // Still walking the same way, which is out into the destination.
        val heading = inside.transformDirection(Vec3(0f, 0f, 1f))
        assertTrue("must be walking away from the box", heading.z > 0.99f)
    }

    @Test
    fun theDistanceBetweenTheTwoSpacesIsNeverSeen() {
        val (inside, _) = Doorway.linkedPair()
        // The spaces are hundreds of metres apart, but the step across is a
        // step: the transform is rigid, so nothing about the gap is measurable
        // from either side.
        val a = Vec3(0.3f, 1.0f, ConsoleRoomBuilder.WALL_RADIUS - 0.4f)
        val b = Vec3(-0.2f, 1.7f, ConsoleRoomBuilder.WALL_RADIUS - 1.1f)
        assertEquals(
            a.distance(b).toDouble(),
            inside.transformPoint(a).distance(inside.transformPoint(b)).toDouble(),
            1e-3
        )
        assertTrue(
            "the two spaces must not overlap",
            Vec3(0f, 0f, ConsoleRoomBuilder.WALL_RADIUS)
                .distance(Doorway.EXTERIOR_ORIGIN) > 100f
        )
    }

    @Test
    fun bothLeavesSwingInwardIntoTheConsoleRoom() {
        val box = PoliceBox.build()
        // The leaves hang in the console room, so they are tested against the
        // *interior* doorway. Inward means away from the destination, which is
        // the -Z side of that plane.
        val plane = Doorway.interiorPortal().position.z

        // A point out at the leading edge of each leaf, level with the handle.
        val leafW = Doorway.WIDTH * 0.5f
        val leftTip = Vec3(box.leftHinge.x + leafW, 1.0f, plane)
        val rightTip = Vec3(box.rightHinge.x - leafW, 1.0f, plane)

        for (open in floatArrayOf(0.25f, 0.5f, 1f)) {
            val l = box.leafTransform(box.leftHinge, PoliceBox.LEFT_LEAF_SIGN, open, Mat4())
                .transformPoint(leftTip)
            val r = box.leafTransform(box.rightHinge, PoliceBox.RIGHT_LEAF_SIGN, open, Mat4())
                .transformPoint(rightTip)
            // Real police boxes open outwards. The TARDIS never has — the
            // Doctor pushes, and an earlier version of this test enforced the
            // opposite for the renderer's convenience.
            assertTrue(
                "left leaf must open into the room at $open, got z=${l.z} vs plane $plane",
                l.z < plane
            )
            assertTrue(
                "right leaf must open into the room at $open, got z=${r.z} vs plane $plane",
                r.z < plane
            )
        }
    }

    @Test
    fun theLeavesHangInTheConsoleRoomNotInTheBox() {
        // Since 2005 there are no secondary doors: the police box doors open
        // straight into the console room. So the leaves belong to the room's
        // space, hundreds of metres from the box's own shell.
        val box = PoliceBox.build()
        val inside = Doorway.interiorPortal()
        for (h in listOf(box.leftHinge, box.rightHinge)) {
            // Set back into the reveal so the leaf's own joinery clears the
            // portal plane, but still inside the depth of the doorway itself.
            val setback = inside.position.z - h.z
            assertTrue("hinge $h should sit in the doorway reveal", setback in 0.02f..0.14f)
            assertTrue(
                "hinge $h must not be out at the box",
                h.distance(Doorway.EXTERIOR_ORIGIN) > 100f
            )
        }
        // And they hinge on the jambs, so a shut pair exactly fills the opening.
        assertEquals(
            Doorway.WIDTH.toDouble(),
            kotlin.math.abs(box.rightHinge.x - box.leftHinge.x).toDouble(),
            1e-4
        )
    }

    @Test
    fun aShutLeafCoversTheOpening() {
        val box = PoliceBox.build()
        val shut = box.leafTransform(box.leftHinge, PoliceBox.LEFT_LEAF_SIGN, 0f, Mat4())
        val p = Vec3(0.2f, 1.0f, 0.3f)
        val q = shut.transformPoint(p)
        assertEquals("shut is the identity", 0.0, p.distance(q).toDouble(), 1e-5)
    }

    @Test
    fun theBoxIsTheSizeOfARealPoliceBox() {
        // If this drifts the illusion goes with it: the whole point is that the
        // thing outside is a box a person could stand in, and the room through
        // its doors is not.
        //
        // The reference is BuildEazy's free London Police Box plan, which
        // publishes a complete timber cutting list: 1430 mm square, 2700 mm
        // tall. Chosen because it is the only dimension set I could fetch that
        // has no gaps in it, and a complete set beats a prettier partial one.
        assertEquals(1.430, PoliceBox.WIDTH.toDouble(), 0.01)
        assertEquals(1.430, PoliceBox.DEPTH.toDouble(), 0.01)
        assertEquals(2.700, PoliceBox.LAMP_TOP.toDouble(), 0.01)
        // The stack has to add up: kerb, body, signs, roof, lamp, in order.
        assertTrue("sign band sits above the body", PoliceBox.SIGN_TOP > PoliceBox.BODY_TOP)
        assertTrue("roof sits above the signs", PoliceBox.ROOF_TOP > PoliceBox.SIGN_TOP)
        assertTrue("lamp sits above the roof", PoliceBox.LAMP_TOP > PoliceBox.ROOF_TOP)

        // The console room it opens onto is vastly larger. Stated as a test
        // because it is the claim the game is making.
        val roomFloorArea = Math.PI * ConsoleRoomBuilder.WALL_RADIUS * ConsoleRoomBuilder.WALL_RADIUS
        val boxFloorArea = PoliceBox.WIDTH * PoliceBox.DEPTH
        assertTrue("the room must dwarf the box", roomFloorArea > boxFloorArea * 50)
    }

    @Test
    fun theBoxAndTheDestinationBuildWithoutGaps() {
        val box = PoliceBox.build()
        assertTrue("shell has geometry", box.shell.isNotEmpty())
        assertTrue("both leaves exist", box.leftLeaf.isNotEmpty() && box.rightLeaf.isNotEmpty())
        assertTrue("the box is lit", box.lights.isNotEmpty())
        assertTrue("triangle budget is sane for a phone, got ${box.triangleCount}", box.triangleCount in 2_000..90_000)
    }
}
