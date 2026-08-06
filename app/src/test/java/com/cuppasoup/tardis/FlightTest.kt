package com.cuppasoup.tardis

import com.cuppasoup.tardis.game.Flight
import com.cuppasoup.tardis.game.FlightState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The one rule the whole flight system exists to enforce: **the ship leaves and
 * lands only when the lever is thrown, by hand.** Not on a timer, not on
 * arrival, not because something else wanted it to. These tests are the rule
 * written down, so it cannot be softened later without someone noticing.
 */
class FlightTest {

    private val dt = 1f / 60f

    /** Runs [seconds] of flight with the lever left alone. */
    private fun coast(f: Flight, seconds: Float) {
        repeat((seconds / dt).toInt()) { f.update(dt, 0f, false) }
    }

    /** Throws the lever properly: held, and pushed past the threshold. */
    private fun throwLever(f: Flight) {
        f.update(dt, 0f, true)
        f.update(dt, 1f, true)
    }

    @Test
    fun theShipDoesNotLeaveOnItsOwn() {
        val f = Flight()
        coast(f, 60f)
        assertEquals(FlightState.LANDED, f.state)
        assertEquals(0, f.journeys)
    }

    @Test
    fun aLeverThatMovesWithoutAHandOnItDoesNotLaunch() {
        // This is the case that matters. A sprung lever falling back through
        // the threshold, or anything else nudging its value, must not fly the
        // ship — only a hand can.
        val f = Flight()
        repeat(600) { f.update(dt, 1f, false) }
        assertEquals(FlightState.LANDED, f.state)
    }

    @Test
    fun aThrownLeverLaunchesTheShip() {
        val f = Flight()
        throwLever(f)
        assertEquals(FlightState.DEMATERIALISING, f.state)
    }

    @Test
    fun aHalfThrowIsNotAThrow() {
        val f = Flight()
        f.update(dt, 0f, true)
        f.update(dt, 0.4f, true)
        assertEquals(FlightState.LANDED, f.state)
    }

    @Test
    fun theJourneyRunsThroughEveryStateAndComesHome() {
        val f = Flight()
        throwLever(f)
        val seen = LinkedHashSet<FlightState>()
        repeat(3000) {
            seen.add(f.state)
            f.update(dt, 0f, false)
            if (f.journeys > 0) return@repeat
        }
        assertTrue("should have passed through the vortex", seen.contains(FlightState.VORTEX))
        assertTrue("should have rematerialised", seen.contains(FlightState.MATERIALISING))
        assertEquals("should be home", FlightState.LANDED, f.state)
        assertEquals(1, f.journeys)
    }

    @Test
    fun throwingTheLeverMidFlightDoesNotRestartTheJourney() {
        val f = Flight()
        throwLever(f)
        coast(f, 2f)
        val before = f.state
        // Yank it again, repeatedly.
        repeat(20) {
            f.update(dt, 0f, true)
            f.update(dt, 1f, true)
        }
        assertTrue("still flying", f.inFlight)
        assertTrue("must not have gone back to the start of the journey",
            f.state == before || f.state == FlightState.VORTEX)
        assertEquals("no journey completed yet", 0, f.journeys)
    }

    @Test
    fun holdingTheLeverDownDoesNotLaunchTwice() {
        // A rising edge, not a level. Holding it open through a whole journey
        // must not queue up a second one.
        val f = Flight()
        var journeysAtLanding = -1
        repeat(3000) {
            f.update(dt, 1f, true)
            if (f.justLanded) { journeysAtLanding = f.journeys; return@repeat }
        }
        assertEquals("exactly one journey", 1, journeysAtLanding)
    }

    @Test
    fun theRotorIsStillWhenLandedAndRunningInFlight() {
        val f = Flight()
        coast(f, 2f)
        assertTrue("rotor should be down when landed, got ${f.rotor}", f.rotor < 0.05f)

        throwLever(f)
        // Fly to the middle of the vortex.
        while (f.state != FlightState.VORTEX) f.update(dt, 0f, false)
        coast(f, 2f)
        assertTrue("rotor should be up in the vortex, got ${f.rotor}", f.rotor > 0.85f)
    }

    @Test
    fun theRoomShakesHardestLeavingAndArrivingNotInBetween() {
        val f = Flight()
        throwLever(f)
        var peakDemat = 0f
        while (f.state == FlightState.DEMATERIALISING) {
            f.update(dt, 0f, false)
            if (f.shake > peakDemat) peakDemat = f.shake
        }
        var vortexMax = 0f
        while (f.state == FlightState.VORTEX) {
            f.update(dt, 0f, false)
            if (f.shake > vortexMax) vortexMax = f.shake
        }
        assertTrue("take-off should shake, peaked at $peakDemat", peakDemat > 0.4f)
        assertTrue("the vortex should be calmer, was $vortexMax", vortexMax < peakDemat * 0.7f)
    }

    @Test
    fun landingIsAnnouncedExactlyOnce() {
        val f = Flight()
        throwLever(f)
        var announcements = 0
        repeat(3000) {
            f.update(dt, 0f, false)
            if (f.justLanded) announcements++
        }
        assertEquals("justLanded should fire once per journey", 1, announcements)
    }

    @Test
    fun aSecondJourneyCanBeFlownAfterLanding() {
        val f = Flight()
        throwLever(f)
        while (f.journeys < 1) f.update(dt, 0f, false)
        assertFalse(f.inFlight)
        throwLever(f)
        assertEquals(FlightState.DEMATERIALISING, f.state)
        while (f.journeys < 2) f.update(dt, 0f, false)
        assertEquals(2, f.journeys)
    }
}
