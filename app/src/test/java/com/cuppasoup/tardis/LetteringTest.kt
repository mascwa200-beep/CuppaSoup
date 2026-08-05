package com.cuppasoup.tardis

import com.cuppasoup.tardis.mesh.PartSink
import com.cuppasoup.tardis.render.Materials
import com.cuppasoup.tardis.world.Lettering
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The signs are geometry, so a missing glyph is a hole in a word rather than a
 * crash — the sort of fault that survives every test you write except this one.
 */
class LetteringTest {

    private fun trianglesFor(text: String): Int {
        val s = PartSink("t_")
        Lettering.text(s, text, 0.1f, 0.005f, Materials.SIGN_WHITE)
        return s.build().sumOf { it.mesh.triangleCount }
    }

    @Test
    fun everyCharacterTheSignsUseIsSupported() {
        val used = "POLICE PUBLIC CALL BOX" +
            "POLICE TELEPHONE" +
            "PULL TO OPEN" +
            "ST JOHN AMBULANCE" +
            "FREE FOR USE OF PUBLIC"
        for (c in used.toSet()) {
            assertTrue("no glyph for '$c'", Lettering.supports(c))
        }
    }

    @Test
    fun theWholeAlphabetAndDigitsAreDrawable() {
        // The console's control labels will want these next, so they are worth
        // holding to now rather than discovering a gap halfway through a panel.
        for (c in "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789") {
            assertTrue("no glyph for '$c'", Lettering.supports(c))
            assertTrue("'$c' produced no geometry", trianglesFor(c.toString()) > 0)
        }
    }

    @Test
    fun everyLetterOfAWordContributesGeometry() {
        // Catches the failure this file exists for: a glyph silently missing
        // leaves the word shorter but still renders something.
        val one = trianglesFor("I")
        assertTrue(one > 0)
        assertTrue("III must be three times I", trianglesFor("III") == one * 3)
        assertTrue("POLICE must be more than one glyph", trianglesFor("POLICE") > one * 5)
    }

    @Test
    fun spacesTakeRoomButDrawNothing() {
        assertTrue(Lettering.supports(' '))
        assertEquals(0, trianglesFor("   "))
        assertEquals(trianglesFor("AB"), trianglesFor("A B"))
    }

    @Test
    fun unsupportedCharactersAreSkippedRatherThanThrowing() {
        // A sign with a gap is a visible bug; an exception mid-build is a black
        // screen. The gap is the better failure.
        assertEquals(0, trianglesFor("@@@"))
        assertEquals(trianglesFor("AA"), trianglesFor("A@A"))
    }

    @Test
    fun widthGrowsWithTheStringAndMatchesWhatIsLaidDown() {
        val h = 0.09f
        assertTrue(Lettering.width("AA", h) > Lettering.width("A", h))
        val s = PartSink("w_")
        val laid = Lettering.text(s, "POLICE PUBLIC CALL BOX", h, 0.005f, Materials.SIGN_WHITE)
        assertEquals(Lettering.width("POLICE PUBLIC CALL BOX", h).toDouble(), laid.toDouble(), 1e-4)
    }

    @Test
    fun theSignLegendFitsBetweenTheCornerPosts() {
        // The sign is laid out by fitting tracking to the face; this is the
        // check that the natural width is in the right ballpark to begin with,
        // so the fit never has to squash the text into unreadability.
        val cap = 0.088f
        val natural = Lettering.width("POLICE PUBLIC CALL BOX", cap)
        val clear = com.cuppasoup.tardis.world.PoliceBox.CLEAR_WIDTH
        assertTrue("legend $natural vs clear $clear", natural in (clear * 0.6f)..(clear * 1.35f))
    }
}
