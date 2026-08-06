package com.cuppasoup.tardis.game

import com.cuppasoup.tardis.console.Control
import com.cuppasoup.tardis.math.Mat4
import com.cuppasoup.tardis.math.Vec3
import com.cuppasoup.tardis.math.clamp
import kotlin.math.abs

/**
 * Reaching a control with a finger.
 *
 * Picking is done by projecting each control's pivot to the screen and taking
 * the nearest within a radius, rather than casting a ray at the meshes. That is
 * a deliberate choice, not a shortcut: a finger covers a good centimetre of
 * glass, these controls are two centimetres across, and an exact ray would miss
 * far more often than it hit. Nearest-pivot is what a touchscreen wants, and it
 * needs no data the console does not already carry — [Control.pivot] is there
 * anyway for the character's hand to aim at.
 *
 * Once something is held, vertical drag drives it and release hands it back to
 * the spring in [Control.update], so a sprung lever falls home by itself.
 */
class Interaction {

    /** The control currently under the finger, if any. */
    var held: Control? = null
        private set

    /** Where the drag started, and what the control read at that moment. */
    private var grabY = 0f
    private var grabValue = 0f

    /** Screen-space radius, in pixels, within which a control can be grabbed. */
    var touchRadius = 88f

    /** How far the finger must travel to sweep a control end to end. */
    var dragRange = 260f

    private val clip = FloatArray(4)

    /**
     * Screen position of [p], or null if it is behind the camera.
     *
     * Returns pixels with the origin at the top left, matching touch events.
     */
    fun project(p: Vec3, viewProj: Mat4, width: Int, height: Int, out: FloatArray): Boolean {
        val m = viewProj.m
        clip[0] = m[0] * p.x + m[4] * p.y + m[8] * p.z + m[12]
        clip[1] = m[1] * p.x + m[5] * p.y + m[9] * p.z + m[13]
        clip[3] = m[3] * p.x + m[7] * p.y + m[11] * p.z + m[15]
        if (clip[3] <= 1e-5f) return false
        val ndcX = clip[0] / clip[3]
        val ndcY = clip[1] / clip[3]
        out[0] = (ndcX * 0.5f + 0.5f) * width
        out[1] = (0.5f - ndcY * 0.5f) * height
        return true
    }

    /**
     * Grabs the nearest control to ([x], [y]), or nothing if none is close.
     *
     * Returns whether anything was taken hold of, so the caller can fall
     * through to camera control when the touch was not aimed at the console.
     */
    fun press(
        controls: List<Control>,
        x: Float,
        y: Float,
        viewProj: Mat4,
        width: Int,
        height: Int
    ): Boolean {
        var best: Control? = null
        var bestDist = touchRadius
        val screen = FloatArray(2)
        for (c in controls) {
            if (!project(c.pivot, viewProj, width, height, screen)) continue
            val dx = screen[0] - x
            val dy = screen[1] - y
            val d = kotlin.math.sqrt(dx * dx + dy * dy)
            if (d < bestDist) {
                bestDist = d
                best = c
            }
        }
        held = best
        if (best != null) {
            best.held = true
            grabY = y
            grabValue = best.value
        }
        return best != null
    }

    /** Drags the held control. Up the screen opens a lever; down closes it. */
    fun drag(y: Float) {
        val c = held ?: return
        c.target = clamp(grabValue + (grabY - y) / dragRange, 0f, 1f)
    }

    /** Lets go, handing the control back to its own spring. */
    fun release() {
        held?.held = false
        held = null
    }

    /** True when the finger has moved far enough to be a drag rather than a tap. */
    fun isDrag(y: Float): Boolean = abs(y - grabY) > 6f
}
