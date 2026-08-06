package com.cuppasoup.tardis.char

import com.cuppasoup.tardis.anim.Skeleton
import com.cuppasoup.tardis.math.PI
import com.cuppasoup.tardis.math.TAU
import com.cuppasoup.tardis.math.Vec3
import com.cuppasoup.tardis.math.clamp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * A procedural walk.
 *
 * The rule that makes a walk read is that a planted foot does not move. Cycle a
 * couple of sine waves through the legs and you get a skater; hold each foot
 * still on the ground through its stance and let the body travel over it, and
 * you get walking. So the cycle here is written the other way round from the
 * obvious one: the feet are the fixed thing, and the hips are what move.
 *
 * Everything else — the hip drop onto the loaded leg, the counter-swing of the
 * arms, the sway, the slight forward lean — hangs off the same phase.
 */
class Locomotion {

    /** Where the figure stands, between the feet, on the floor. */
    val position = Vec3()

    /** Direction it looks along, as a heading in radians. */
    var facing = 0f

    /** 0..1 through the gait cycle. Two steps per cycle. */
    var phase = 0f
        private set

    /** How much of a walk is being asked for, 0 standing to 1 full stride. */
    var gait = 0f
        private set

    private val footL = Vec3()
    private val footR = Vec3()
    private val tmp = Vec3()

    /** Metres per second at full gait. */
    var speed = 1.45f

    /** Length of one step. Stride and cadence together set the speed. */
    var stride = 0.46f

    /** How far the hips drop onto the loaded leg. */
    var hipDrop = 0.026f

    /**
     * How far the pelvis sits below its skeletal rest height.
     *
     * Standing, hip to ankle is exactly the length of the leg, so a figure at
     * full rest height has both knees locked straight and the IK has nothing to
     * work with. A few centimetres of crouch is what a person actually stands
     * with, and it is what gives the solver room to bend.
     */
    var crouch = 0.042f

    /**
     * Advances the walk by [dt], moving [position] if [walking].
     *
     * Returns the distance travelled, which the caller needs if it is doing
     * anything with the ground.
     */
    fun update(dt: Float, walking: Boolean, heading: Float): Float {
        facing = heading
        val want = if (walking) 1f else 0f
        // Ease in and out of the gait so starting and stopping is not a snap.
        gait += (want - gait) * clamp(dt * 6f, 0f, 1f)
        if (gait < 0.005f) gait = 0f

        val v = speed * gait
        val moved = v * dt
        if (moved > 0f) {
            val f = Doctor.forwardOf(facing)
            position.set(position.x + f.x * moved, position.y, position.z + f.z * moved)
            // Cadence follows speed, so the feet do not skate at any gait.
            phase = (phase + moved / (stride * 2f)) % 1f
        }
        return moved
    }

    /**
     * Where each foot is this frame.
     *
     * A foot in stance sits exactly where it was put down and stays there while
     * the body passes over it; a foot in swing arcs to where it will land. The
     * two legs are half a cycle apart.
     */
    fun foot(out: Vec3, cyclePhase: Float, side: String) {
        val f = Doctor.forwardOf(facing)
        val r = Doctor.rightOf(facing)
        val lateral = if (side == "L") -0.095f else 0.095f

        // Local phase 0..1 for this leg: 0..0.5 stance, 0.5..1 swing.
        val p = cyclePhase % 1f
        val half = stride * 0.5f * gait
        val along: Float
        val lift: Float
        if (p < 0.5f) {
            // Stance: the foot slides backwards relative to the body at exactly
            // the speed the body moves forwards, so in world terms it is still.
            val t = p / 0.5f
            along = half - t * stride * gait
            lift = 0f
        } else {
            // Swing: forward, and up over an arc.
            val t = (p - 0.5f) / 0.5f
            along = -half + t * stride * gait
            lift = sin(t * PI) * 0.11f * gait
        }
        // The target is the ankle, which stands clear of the floor — aiming it
        // at ground level asks the leg to reach further than it has.
        out.set(
            position.x + f.x * along + r.x * lateral,
            position.y + Doctor.ANKLE + lift,
            position.z + f.z * along + r.z * lateral
        )
    }

    /** Poses [skel] for this frame. Call after [update]. */
    fun apply(skel: Skeleton, reachL: Vec3? = null, reachR: Vec3? = null) {
        // Hips drop onto whichever leg is loaded, twice per cycle.
        val drop = -abs(sin(phase * TAU)) * hipDrop * gait
        // A little forward lean when moving, and a slow sway.
        val lean = 0.06f * gait
        val sway = sin(phase * TAU) * 0.018f * gait

        Doctor.poseBase(skel, position, facing, lean, drop + sway - crouch)

        foot(footL, phase, "L")
        foot(footR, (phase + 0.5f) % 1f, "R")
        Doctor.poseLeg(skel, "L", footL, facing)
        Doctor.poseLeg(skel, "R", footR, facing)

        // Arms counter-swing against the legs, unless they have somewhere to be.
        if (reachL != null) Doctor.poseArm(skel, "L", reachL, facing)
        else Doctor.poseArm(skel, "L", armSwing("L"), facing)
        if (reachR != null) Doctor.poseArm(skel, "R", reachR, facing)
        else Doctor.poseArm(skel, "R", armSwing("R"), facing)
    }

    /** Resting or swinging hand position for an arm with nothing to do. */
    private fun armSwing(side: String): Vec3 {
        val f = Doctor.forwardOf(facing)
        val r = Doctor.rightOf(facing) * (if (side == "R") 1f else -1f)
        // Opposite the leg on the same side.
        val s = sin((phase + if (side == "R") 0.5f else 0f) * TAU)
        val along = -s * 0.26f * gait
        val hang = 0.50f + cos(s) * 0.01f
        return tmp.set(
            position.x + f.x * along + r.x * 0.215f,
            position.y + hang,
            position.z + f.z * along + r.z * 0.215f
        ).copy()
    }
}
