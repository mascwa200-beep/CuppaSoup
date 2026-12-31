package com.cuppasoup.tardis

import com.cuppasoup.tardis.console.ConsoleBuilder
import com.cuppasoup.tardis.game.Interaction
import com.cuppasoup.tardis.math.DEG
import com.cuppasoup.tardis.math.Mat4
import com.cuppasoup.tardis.math.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Until this existed, nothing in the game could touch any of the console's 55
 * controls — the door release was unreachable, which is why the doors had to be
 * latched open. These check the finger actually lands where it is aimed.
 */
class InteractionTest {

    private val W = 1080
    private val H = 2160

    /** A camera looking at the console from a plausible playing position. */
    private fun viewProj(): Mat4 {
        val eye = Vec3(0f, 1.85f, 2.6f)
        val view = Mat4().setLookAt(eye, Vec3(0f, 1.15f, 0f), Vec3(0f, 1f, 0f))
        val proj = Mat4().setPerspective(52f * DEG, W.toFloat() / H, 0.05f, 90f)
        return proj.mul(view)
    }

    @Test
    fun aControlUnderTheFingerIsTheOneGrabbed() {
        val console = ConsoleBuilder.build()
        val vp = viewProj()
        val ix = Interaction()
        val screen = FloatArray(2)

        // Find a control that is actually on screen, then touch exactly it.
        val target = console.controls.firstOrNull {
            ix.project(it.pivot, vp, W, H, screen) &&
                screen[0] in 100f..(W - 100f) && screen[1] in 100f..(H - 100f)
        }
        requireNotNull(target) { "no control projected on screen" }
        ix.project(target.pivot, vp, W, H, screen)

        assertTrue("should grab something", ix.press(console.controls, screen[0], screen[1], vp, W, H))
        assertEquals("should grab the one under the finger", target.id, ix.held?.id)
        assertTrue("the grabbed control should know it is held", target.held)
    }

    @Test
    fun theNearerOfTwoControlsWins() {
        val console = ConsoleBuilder.build()
        val vp = viewProj()
        val ix = Interaction()
        val screen = FloatArray(2)

        val onScreen = console.controls.filter {
            ix.project(it.pivot, vp, W, H, screen) &&
                screen[0] in 100f..(W - 100f) && screen[1] in 100f..(H - 100f)
        }
        require(onScreen.size >= 2)
        // Touch dead on one of them; whatever is grabbed must be no further away.
        val a = onScreen[0]
        ix.project(a.pivot, vp, W, H, screen)
        val tx = screen[0]
        val ty = screen[1]
        ix.press(console.controls, tx, ty, vp, W, H)
        val got = ix.held!!
        ix.project(got.pivot, vp, W, H, screen)
        val gotDist = kotlin.math.hypot(screen[0] - tx, screen[1] - ty)
        ix.project(a.pivot, vp, W, H, screen)
        val aDist = kotlin.math.hypot(screen[0] - tx, screen[1] - ty)
        assertTrue("grabbed something further than the aimed control", gotDist <= aDist + 1e-3f)
    }

    @Test
    fun touchingEmptySpaceGrabsNothing() {
        val console = ConsoleBuilder.build()
        val vp = viewProj()
        val ix = Interaction()
        // Top corner of a portrait phone: well off the console.
        assertFalse(ix.press(console.controls, 12f, 12f, vp, W, H))
        assertNull(ix.held)
    }

    @Test
    fun draggingUpOpensTheControlAndReleaseLetsItGo() {
        val console = ConsoleBuilder.build()
        val vp = viewProj()
        val ix = Interaction()
        val screen = FloatArray(2)
        val target = console.controls.first {
            ix.project(it.pivot, vp, W, H, screen) &&
                screen[0] in 100f..(W - 100f) && screen[1] in 100f..(H - 100f)
        }
        ix.project(target.pivot, vp, W, H, screen)
        ix.press(console.controls, screen[0], screen[1], vp, W, H)

        ix.drag(screen[1] - ix.dragRange)
        assertEquals("a full drag up should open it", 1f, target.target, 1e-3f)
        ix.drag(screen[1] + ix.dragRange)
        assertEquals("and back down should close it", 0f, target.target, 1e-3f)

        ix.release()
        assertNull(ix.held)
        assertFalse("release must hand it back to its spring", target.held)
    }

    @Test
    fun somethingBehindTheCameraDoesNotProject() {
        val ix = Interaction()
        val out = FloatArray(2)
        assertFalse(ix.project(Vec3(0f, 1.85f, 8f), viewProj(), W, H, out))
    }
}
