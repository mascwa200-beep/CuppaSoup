package com.cuppasoup.tardis.anim

import com.cuppasoup.tardis.math.Mat4
import com.cuppasoup.tardis.math.Vec3
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * Rigging maths: aiming a bone, and solving a two-bone limb.
 *
 * The character is drawn as rigid segments rather than skinned geometry, so
 * what a "pose" amounts to is a position for every joint and a transform that
 * points each bone at the next one. That keeps the whole figure inside the
 * renderer's existing vocabulary — a mesh and a `() -> Mat4` — with no change
 * to the vertex format or the shader, and under a long coat the difference
 * between segmented and skinned is not the thing the eye is looking at.
 */
object Rig {

    /** Bone meshes are modelled along +Y, from the joint at the origin. */
    val BONE_AXIS = Vec3(0f, 1f, 0f)

    /**
     * A transform placing a bone at [from] and aiming its +Y axis at [to].
     *
     * [reference] resolves the roll, which is otherwise free: the bone's local
     * +Z is turned as far towards it as the aim allows. Pass the direction the
     * figure faces and a bone's front stays at the front.
     *
     * The result is a rotation, never a reflection: X, Y and Z are right
     * handed. It used to be built the other way round, which mirrored every
     * part and turned its triangles to face inward — unnoticed for as long as
     * the primitives were themselves wound inside out, since two wrongs made
     * a right on screen. A test now holds the handedness.
     */
    fun aim(from: Vec3, to: Vec3, reference: Vec3, out: Mat4 = Mat4()): Mat4 {
        val f = (to - from)
        val len = f.length()
        if (len < 1e-6f) return out.identity().also { it.setTranslation(from.x, from.y, from.z) }
        f.set(f.x / len, f.y / len, f.z / len)

        var r = f.cross(reference)
        if (r.lengthSq() < 1e-8f) {
            // Reference is parallel to the bone; any perpendicular will do.
            r = f.cross(if (abs(f.y) < 0.9f) Vec3(0f, 1f, 0f) else Vec3(1f, 0f, 0f))
        }
        r.normalise()
        val u = r.cross(f).normalise()

        out.identity()
        out.m[0] = r.x; out.m[1] = r.y; out.m[2] = r.z
        out.m[4] = f.x; out.m[5] = f.y; out.m[6] = f.z
        out.m[8] = u.x; out.m[9] = u.y; out.m[10] = u.z
        out.m[12] = from.x; out.m[13] = from.y; out.m[14] = from.z
        return out
    }

    /**
     * Two-bone IK, solved in closed form.
     *
     * Given a shoulder at [root], an upper bone of [upper] and a lower bone of
     * [lower], returns where the elbow (or knee) has to be for the hand to
     * reach [target]. [pole] is the direction the joint bends towards — the
     * thing that stops an arm bending backwards, which is the entire difference
     * between a reach that reads and one that looks broken.
     *
     * Out of reach, the limb straightens towards the target rather than
     * failing: a fully extended arm pointing at what it cannot touch is what a
     * person's arm does, and it keeps the pose continuous as the target moves
     * in and out of range.
     */
    fun solveTwoBone(
        root: Vec3,
        target: Vec3,
        upper: Float,
        lower: Float,
        pole: Vec3,
        out: Vec3 = Vec3()
    ): Vec3 {
        val toTarget = target - root
        var d = toTarget.length()
        if (d < 1e-5f) {
            // Degenerate: target sits on the shoulder. Fold the limb sideways.
            val side = pole.normalised()
            return out.set(root.x + side.x * upper, root.y + side.y * upper, root.z + side.z * upper)
        }
        val dir = toTarget / d

        // Clamp into the annulus the limb can actually reach.
        val maxReach = (upper + lower) * 0.999f
        val minReach = abs(upper - lower) * 1.001f
        if (d > maxReach) d = maxReach
        if (d < minReach) d = minReach

        // Law of cosines for the angle at the root between the upper bone and
        // the line to the target.
        val cosAngle = ((upper * upper + d * d - lower * lower) / (2f * upper * d)).coerceIn(-1f, 1f)
        val angle = acos(cosAngle)

        // Build the bend plane: along the limb, and the component of the pole
        // perpendicular to it.
        val bend = pole - dir * pole.dot(dir)
        if (bend.lengthSq() < 1e-8f) {
            // Pole is parallel to the limb — pick any perpendicular so the
            // joint still bends somewhere rather than collapsing.
            val alt = if (abs(dir.y) < 0.9f) Vec3(0f, 1f, 0f) else Vec3(1f, 0f, 0f)
            bend.set(alt - dir * alt.dot(dir))
        }
        bend.normalise()

        val along = kotlin.math.cos(angle) * upper
        val across = kotlin.math.sin(angle) * upper
        return out.set(
            root.x + dir.x * along + bend.x * across,
            root.y + dir.y * along + bend.y * across,
            root.z + dir.z * along + bend.z * across
        )
    }

    /** Distance a two-bone limb can span, for callers that need to clamp first. */
    fun reach(upper: Float, lower: Float): Float = upper + lower
}

/** One joint in a figure: a name, a parent, and where it rests relative to it. */
class Joint(val name: String, val parent: Int, val offset: Vec3)

/**
 * A joint hierarchy holding a single pose.
 *
 * Deliberately small. The figure poses itself by writing world positions
 * directly — locomotion knows where a foot should be planted, and IK knows
 * where a knee lands — so there is no need for a local-transform stack that
 * would only be converted back to positions again.
 */
class Skeleton(val joints: List<Joint>) {
    val position = Array(joints.size) { Vec3() }
    private val byName = joints.withIndex().associate { (i, j) -> j.name to i }

    fun index(name: String): Int =
        byName[name] ?: throw IllegalArgumentException("no joint '$name'")

    operator fun get(name: String): Vec3 = position[index(name)]

    /** Lays the skeleton out in its rest pose, accumulating offsets down the chain. */
    fun resetToRest() {
        for (i in joints.indices) {
            val j = joints[i]
            if (j.parent < 0) position[i].set(j.offset)
            else position[i].set(position[j.parent] + j.offset)
        }
    }

    /** Length of the bone from [child]'s parent to [child], in the rest pose. */
    fun restLength(child: String): Float {
        val i = index(child)
        val p = joints[i].parent
        if (p < 0) return 0f
        val o = joints[i].offset
        return sqrt(o.x * o.x + o.y * o.y + o.z * o.z)
    }
}
