package com.cuppasoup.tardis.game

import com.cuppasoup.tardis.console.ConsoleModel
import com.cuppasoup.tardis.math.TAU
import com.cuppasoup.tardis.math.clamp
import kotlin.math.exp
import kotlin.math.sin

/** Where the ship is in its journey. */
enum class FlightState { LANDED, DEMATERIALISING, VORTEX, MATERIALISING }

/**
 * The ship's flight, and the one rule that governs it.
 *
 * **The TARDIS leaves and lands only when the flight lever is thrown, by hand.**
 * Not on a timer, not on arrival at a waypoint, not because a cutscene wants it
 * to. That was the requirement stated most plainly of all, so it is the thing
 * this class is built around: the only way to change state is a rising edge on
 * the dematerialise lever *while the player is holding it*, and the tests say
 * so out loud.
 *
 * Everything else here is consequence. The rotor rises and falls, the room
 * shakes hardest at the two ends of the journey and settles in the middle, and
 * when it all stops you are somewhere else.
 */
class Flight {

    var state = FlightState.LANDED
        private set

    /** 0..1 through the current state. */
    var progress = 0f
        private set

    /** How many journeys have been completed. Seeds where you end up. */
    var journeys = 0
        private set

    /** 0 = rotor down and still, 1 = fully risen. Drives [ConsoleModel.rotorPhase]. */
    var rotor = 0f
        private set

    /** Amplitude of the room's shake, 0..1. */
    var shake = 0f
        private set

    /** Set for the one frame a journey completes, so the caller can re-seed. */
    var justLanded = false
        private set

    private var leverWasThrown = false

    /** Seconds each phase takes. Dematerialising is the long dramatic one. */
    var dematTime = 5.5f
    var vortexTime = 7.0f
    var rematTime = 5.0f

    /** How far the lever must travel to count as thrown. */
    var throwThreshold = 0.65f

    /**
     * Advances the flight.
     *
     * [leverValue] is the dematerialise lever's position and [leverHeld] whether
     * a hand is on it. Both are required: a lever that springs past the
     * threshold on its own must not launch the ship, which is the difference
     * between the player flying it and the ship flying itself.
     */
    fun update(dt: Float, leverValue: Float, leverHeld: Boolean) {
        justLanded = false
        val thrown = leverHeld && leverValue >= throwThreshold
        val risingEdge = thrown && !leverWasThrown
        leverWasThrown = thrown

        when (state) {
            FlightState.LANDED -> {
                if (risingEdge) {
                    state = FlightState.DEMATERIALISING
                    progress = 0f
                }
            }
            FlightState.DEMATERIALISING -> advance(dt / dematTime) {
                state = FlightState.VORTEX
            }
            FlightState.VORTEX -> advance(dt / vortexTime) {
                state = FlightState.MATERIALISING
            }
            FlightState.MATERIALISING -> advance(dt / rematTime) {
                state = FlightState.LANDED
                journeys++
                justLanded = true
            }
        }
        updateTells(dt)
    }

    private inline fun advance(step: Float, onDone: () -> Unit) {
        progress += step
        if (progress >= 1f) {
            progress = 0f
            onDone()
        }
    }

    /** The rotor and the shake, both derived from the state rather than stored. */
    private fun updateTells(dt: Float) {
        val wantRotor: Float
        val wantShake: Float
        when (state) {
            FlightState.LANDED -> {
                wantRotor = 0f
                wantShake = 0f
            }
            FlightState.DEMATERIALISING -> {
                // The rotor climbs as the ship pulls away, and the shake peaks
                // partway through rather than at the very start — the wrench is
                // in the middle of leaving, not the instant you touch the lever.
                wantRotor = smooth(progress)
                wantShake = sin(progress * TAU * 0.5f)
            }
            FlightState.VORTEX -> {
                wantRotor = 1f
                // Settled, but never quite still.
                wantShake = 0.14f
            }
            FlightState.MATERIALISING -> {
                wantRotor = 1f - smooth(progress)
                wantShake = sin(progress * TAU * 0.5f) * 0.85f
            }
        }
        // Ease rather than snap, so a state change is not a visible pop.
        val k = 1f - exp(-dt * 5f)
        rotor += (wantRotor - rotor) * k
        shake += (wantShake - shake) * k
    }

    private fun smooth(t: Float): Float {
        val c = clamp(t, 0f, 1f)
        return c * c * (3f - 2f * c)
    }

    /** True whenever the ship is not sitting still. */
    val inFlight: Boolean get() = state != FlightState.LANDED

    /** Pushes the rotor position onto the console for the renderer to use. */
    fun applyTo(console: ConsoleModel) {
        console.rotorPhase = rotor
    }

    /** Vertical offset of the rotor column this frame, in metres of travel. */
    fun rotorOffset(travel: Float, time: Float): Float {
        // Idling, the rotor breathes. Flying, it pumps — faster and further.
        val breathe = sin(time * 0.9f) * 0.5f + 0.5f
        val pump = sin(time * 3.4f) * 0.5f + 0.5f
        val blend = breathe + (pump - breathe) * rotor
        return (blend - 0.5f) * travel * (0.35f + 0.5f * rotor)
    }
}
