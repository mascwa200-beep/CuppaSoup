package com.cuppasoup.tardis.char

import com.cuppasoup.tardis.anim.Joint
import com.cuppasoup.tardis.anim.Rig
import com.cuppasoup.tardis.anim.Skeleton
import com.cuppasoup.tardis.math.Mat4
import com.cuppasoup.tardis.math.Vec3
import com.cuppasoup.tardis.mesh.Part
import com.cuppasoup.tardis.mesh.PartSink
import com.cuppasoup.tardis.mesh.ProfilePoint
import com.cuppasoup.tardis.render.Materials
import kotlin.math.cos
import kotlin.math.sin

/**
 * A piece of the figure, and the bone it rides on.
 *
 * The mesh is modelled along +Y from its own joint, so posing it is nothing
 * more than aiming it at the next joint — the renderer already knows how to
 * draw a mesh with a per-frame transform, so the character needs no new
 * machinery at all.
 */
class BonePart(val part: Part, val from: String, val to: String, val reference: Vec3)

/**
 * The Doctor.
 *
 * Proportioned to about 1.83 m, built from tapered segments and posed by IK.
 * The framing is deliberately over-the-shoulder and never close on the face:
 * procedural characters fall down at conversational distance, so the
 * composition avoids the shot rather than pretending it works.
 */
object Doctor {

    // Landmark heights, in metres, standing.
    /** Ankle height. Foot targets are ankle positions, not floor positions. */
    const val ANKLE = 0.085f
    private const val KNEE = 0.50f
    private const val HIP = 0.94f
    private const val WAIST = 1.09f
    private const val CHEST = 1.40f
    private const val NECK = 1.52f
    private const val HEAD = 1.66f
    private const val CROWN = 1.83f
    private const val SHOULDER_Y = 1.44f
    private const val SHOULDER_X = 0.185f
    private const val HIP_X = 0.095f

    const val THIGH = HIP - KNEE
    const val SHIN = KNEE - ANKLE
    const val UPPER_ARM = 0.285f
    const val FOREARM = 0.255f

    /** Eye height, for framing the camera on something other than the navel. */
    const val EYE_HEIGHT = 1.70f

    fun skeleton(): Skeleton = Skeleton(
        listOf(
            Joint("pelvis", -1, Vec3(0f, HIP, 0f)),
            Joint("waist", 0, Vec3(0f, WAIST - HIP, 0f)),
            Joint("chest", 1, Vec3(0f, CHEST - WAIST, 0f)),
            Joint("neck", 2, Vec3(0f, NECK - CHEST, 0f)),
            Joint("head", 3, Vec3(0f, HEAD - NECK, 0f)),
            Joint("crown", 4, Vec3(0f, CROWN - HEAD, 0f)),

            Joint("hipL", 0, Vec3(-HIP_X, 0f, 0f)),
            Joint("kneeL", 6, Vec3(0f, KNEE - HIP, 0f)),
            Joint("ankleL", 7, Vec3(0f, ANKLE - KNEE, 0f)),
            Joint("toeL", 8, Vec3(0f, -0.02f, 0.16f)),

            Joint("hipR", 0, Vec3(HIP_X, 0f, 0f)),
            Joint("kneeR", 10, Vec3(0f, KNEE - HIP, 0f)),
            Joint("ankleR", 11, Vec3(0f, ANKLE - KNEE, 0f)),
            Joint("toeR", 12, Vec3(0f, -0.02f, 0.16f)),

            Joint("shoulderL", 2, Vec3(-SHOULDER_X, SHOULDER_Y - CHEST, 0f)),
            Joint("elbowL", 14, Vec3(0f, -UPPER_ARM, 0f)),
            Joint("wristL", 15, Vec3(0f, -FOREARM, 0f)),
            Joint("handL", 16, Vec3(0f, -0.09f, 0f)),

            Joint("shoulderR", 2, Vec3(SHOULDER_X, SHOULDER_Y - CHEST, 0f)),
            Joint("elbowR", 18, Vec3(0f, -UPPER_ARM, 0f)),
            Joint("wristR", 19, Vec3(0f, -FOREARM, 0f)),
            Joint("handR", 20, Vec3(0f, -0.09f, 0f))
        )
    )

    // ------------------------------------------------------------ geometry

    /** A tapered limb segment running from the joint at the origin along +Y. */
    private fun limb(s: PartSink, length: Float, r0: Float, r1: Float, material: com.cuppasoup.tardis.render.Material) {
        s.m(material).lathe(
            listOf(
                ProfilePoint(0f, -r0 * 0.7f),
                ProfilePoint(r0 * 0.86f, -r0 * 0.35f),
                ProfilePoint(r0, 0f, true),
                ProfilePoint(r1, length, true),
                ProfilePoint(r1 * 0.86f, length + r1 * 0.35f),
                ProfilePoint(0f, length + r1 * 0.7f)
            ), 14
        )
    }

    fun build(): List<BonePart> {
        val out = ArrayList<BonePart>()

        fun seg(name: String, from: String, to: String, ref: Vec3, body: (PartSink) -> Unit) {
            val s = PartSink("dr_${name}_")
            body(s)
            for (p in s.build()) out.add(BonePart(p, from, to, ref))
        }

        val fwd = Vec3(0f, 0f, 1f)
        val side = Vec3(1f, 0f, 0f)

        // Legs. Trousers over the thigh and shin, a boot at the foot.
        for (sfx in listOf("L", "R")) {
            seg("thigh$sfx", "hip$sfx", "knee$sfx", fwd) { limb(it, THIGH, 0.105f, 0.075f, Materials.CLOTH_DARK) }
            seg("shin$sfx", "knee$sfx", "ankle$sfx", fwd) { limb(it, SHIN, 0.072f, 0.052f, Materials.CLOTH_DARK) }
            seg("foot$sfx", "ankle$sfx", "toe$sfx", Vec3(0f, 1f, 0f)) { s ->
                // In the foot's own frame: +y runs from the ankle to the toe
                // and +z is up, so the boot's length goes along y. The ankle
                // stands 85 mm above the sole.
                s.push().translate(0f, 0.012f, -0.030f)
                s.m(Materials.BOOT).roundedBox(0.095f, 0.20f, 0.075f, 0.030f, 3)
                s.pop()
                // Heel.
                s.push().translate(0f, -0.055f, -0.073f)
                s.m(Materials.BOOT).roundedBox(0.078f, 0.075f, 0.030f, 0.012f, 2)
                s.pop()
            }
        }

        // Arms.
        for (sfx in listOf("L", "R")) {
            seg("upperarm$sfx", "shoulder$sfx", "elbow$sfx", fwd) {
                limb(it, UPPER_ARM, 0.062f, 0.048f, Materials.TWEED)
            }
            seg("forearm$sfx", "elbow$sfx", "wrist$sfx", fwd) {
                limb(it, FOREARM, 0.047f, 0.036f, Materials.TWEED)
            }
            // Rolled against the figure's side, not its front: a hand reaching
            // forward lies along the forward axis, where a forward reference
            // gives the roll nothing to hold on to and the hand spins.
            seg("hand$sfx", "wrist$sfx", "hand$sfx", side) { s ->
                s.push().translate(0f, 0.045f, 0f)
                s.m(Materials.SKIN).roundedBox(0.048f, 0.098f, 0.028f, 0.014f, 3)
                s.pop()
            }
        }

        // Pelvis and torso.
        seg("pelvis", "pelvis", "waist", fwd) { s ->
            s.push().translate(0f, 0.02f, 0f)
            s.m(Materials.CLOTH_DARK).roundedBox(0.29f, 0.19f, 0.19f, 0.06f, 3)
            s.pop()
        }
        seg("torso", "waist", "chest", fwd) { s ->
            // Shirt under, coat over: the coat is the shape that reads.
            s.push().translate(0f, 0.16f, 0f)
            s.m(Materials.SHIRT).roundedBox(0.30f, 0.36f, 0.20f, 0.075f, 3)
            s.pop()
            jacket(s)
        }
        seg("neck", "neck", "head", fwd) { s ->
            s.push().translate(0f, 0.03f, 0f)
            s.m(Materials.SKIN).lathe(
                listOf(ProfilePoint(0.055f, -0.03f, true), ProfilePoint(0.050f, 0.07f)), 12
            )
            s.pop()
            s.push().translate(0f, -0.012f, 0f)
            bowTie(s)
            s.pop()
        }
        seg("head", "head", "crown", fwd) { s -> head(s) }

        // Shoulders, filling the gap where the arm meets the coat.
        for (sx in listOf(-1f, 1f)) {
            val sfx = if (sx < 0f) "L" else "R"
            seg("shoulder$sfx", "shoulder$sfx", "elbow$sfx", side) { s ->
                s.m(Materials.TWEED).sphere(0.068f, 8, 12)
            }
        }
        return out
    }

    /** Where the jacket hem sits, relative to the waist joint. Hip, not calf. */
    const val JACKET_HEM = -0.19f

    /**
     * The jacket.
     *
     * A short structured tweed jacket, ending at the hip, hanging open down the
     * front. It replaces a floor-length coat that read as a monk's robe and —
     * worse — swallowed the arms completely, so the IK reach that the tests
     * prove is working could not be seen in a single frame. A jacket ends above
     * the knee and stops inboard of the shoulder, which puts both the leg cycle
     * and the reaching arm back outside the clothing where they show.
     *
     * Built as panels rather than a lathe. That is partly the right shape and
     * partly self-defence: a lathe profile running downward faces its normals
     * inward, which has now caught the sky dome, the ground and the coat.
     */
    private fun jacket(s: PartSink) {
        val m = Materials.TWEED
        val hem = JACKET_HEM
        val top = 0.34f

        // Back panel, and a side panel each side. The front is left open.
        s.push().translate(0f, (top + hem) * 0.5f, -0.088f)
        s.m(m).roundedBox(0.315f, top - hem, 0.055f, 0.022f, 2)
        s.pop()
        for (sx in listOf(-1f, 1f)) {
            s.push().translate(sx * 0.152f, (top + hem) * 0.5f, -0.012f)
            s.rotateY(sx * 0.10f)
            s.m(m).roundedBox(0.060f, top - hem, 0.185f, 0.022f, 2)
            s.pop()
        }
        // Two front panels, hanging open with a gap between them.
        for (sx in listOf(-1f, 1f)) {
            s.push()
            s.translate(sx * 0.088f, (top + hem) * 0.5f - 0.01f, 0.082f)
            s.rotateY(-sx * 0.16f)
            s.m(m).roundedBox(0.115f, top - hem - 0.02f, 0.048f, 0.020f, 2)
            s.pop()
        }
        // Collar and lapels.
        for (sx in listOf(-1f, 1f)) {
            s.push()
            s.translate(sx * 0.062f, top - 0.055f, 0.088f)
            s.rotateY(sx * 0.30f)
            s.rotateZ(sx * 0.16f)
            s.m(m).roundedBox(0.075f, 0.185f, 0.032f, 0.012f, 2)
            s.pop()
        }
        s.push().translate(0f, top - 0.012f, -0.048f)
        s.m(m).roundedBox(0.215f, 0.055f, 0.115f, 0.020f, 2)
        s.pop()

        // Braces over the shirt, in the gap the open front leaves.
        for (sx in listOf(-1f, 1f)) {
            s.push().translate(sx * 0.052f, (top + hem) * 0.5f + 0.03f, 0.098f)
            s.m(Materials.CLOTH_DARK).box(0.032f, top - hem - 0.06f, 0.010f)
            s.pop()
        }
    }

    /** The bow tie. Small, and worth more for recognition than anything else here. */
    private fun bowTie(s: PartSink) {
        for (sx in listOf(-1f, 1f)) {
            s.push()
            s.translate(sx * 0.032f, 0.012f, 0.050f)
            s.rotateY(-sx * 0.42f)
            s.m(Materials.BAKELITE_RED).roundedBox(0.052f, 0.040f, 0.016f, 0.008f, 2)
            s.pop()
        }
        s.push().translate(0f, 0.012f, 0.056f)
        s.m(Materials.BAKELITE_RED).roundedBox(0.020f, 0.024f, 0.014f, 0.006f, 2)
        s.pop()
    }

    private fun head(s: PartSink) {
        s.push().translate(0f, 0.075f, 0.005f)
        s.m(Materials.SKIN).sphere(0.098f, 12, 16)
        // Jaw, to break the sphere.
        s.push().translate(0f, -0.045f, 0.018f)
        s.m(Materials.SKIN).roundedBox(0.135f, 0.085f, 0.155f, 0.045f, 3)
        s.pop()
        // Hair: a cap over the top and back, deliberately simple.
        s.push().translate(0f, 0.030f, -0.014f)
        s.m(Materials.HAIR).lathe(
            listOf(
                ProfilePoint(0.101f, -0.010f, true),
                ProfilePoint(0.104f, 0.042f),
                ProfilePoint(0.088f, 0.082f, true),
                ProfilePoint(0.040f, 0.104f),
                ProfilePoint(0f, 0.110f)
            ), 16
        )
        s.pop()
        s.pop()
    }

    // --------------------------------------------------------------- pose

    /**
     * Writes a standing pose into [skel], then lets locomotion and IK move it.
     *
     * [origin] is the point between the feet, [facing] the direction the figure
     * looks along, both in world space.
     */
    fun poseBase(skel: Skeleton, origin: Vec3, facing: Float, lean: Float, hipDrop: Float) {
        skel.resetToRest()
        val c = cos(facing)
        val sn = sin(facing)
        for (i in skel.position.indices) {
            val p = skel.position[i]
            // Lean is a forward tilt about the pelvis, applied before turning.
            val h = p.y - HIP
            val z = p.z + h * lean
            val y = p.y + hipDrop
            // Rotate into the figure's facing, then place it in the world.
            p.set(origin.x + (p.x * c + z * sn), origin.y + y, origin.z + (-p.x * sn + z * c))
        }
    }

    /** Right/left in world space for a figure looking along [facing]. */
    fun rightOf(facing: Float): Vec3 = Vec3(cos(facing), 0f, -sin(facing))

    fun forwardOf(facing: Float): Vec3 = Vec3(sin(facing), 0f, cos(facing))

    /** Places a leg so its ankle lands on [foot], bending the knee forward. */
    fun poseLeg(skel: Skeleton, side: String, foot: Vec3, facing: Float) {
        val hip = skel["hip$side"]
        val ankleIdx = skel.index("ankle$side")
        val kneeIdx = skel.index("knee$side")
        val toeIdx = skel.index("toe$side")

        val pole = forwardOf(facing)
        val knee = skel.position[kneeIdx]
        Rig.solveTwoBone(hip, foot, THIGH, SHIN, pole, knee)
        // Place the ankle at the shin's length along the direction of the
        // target rather than on the target itself. Within reach these are the
        // same point; beyond it, this is the difference between a leg that
        // straightens and a leg that stretches like elastic.
        val d = (foot - knee)
        val len = d.length()
        if (len < 1e-5f) skel.position[ankleIdx].set(foot)
        else skel.position[ankleIdx].set(knee + d * (SHIN / len))
        val f = forwardOf(facing)
        skel.position[toeIdx].set(foot.x + f.x * 0.16f, foot.y - 0.02f, foot.z + f.z * 0.16f)
    }

    /** Places an arm so its wrist lands on [hand], elbows out and back. */
    fun poseArm(skel: Skeleton, side: String, hand: Vec3, facing: Float) {
        val shoulder = skel["shoulder$side"]
        val elbowIdx = skel.index("elbow$side")
        val wristIdx = skel.index("wrist$side")
        val handIdx = skel.index("hand$side")

        val out = rightOf(facing) * (if (side == "R") 1f else -1f)
        val pole = Vec3(out.x - forwardOf(facing).x * 0.55f, -0.35f, out.z - forwardOf(facing).z * 0.55f)
        val elbow = skel.position[elbowIdx]
        Rig.solveTwoBone(shoulder, hand, UPPER_ARM, FOREARM, pole, elbow)
        val d = (hand - elbow)
        val len = d.length()
        val wrist = skel.position[wristIdx]
        if (len < 1e-5f) wrist.set(hand) else wrist.set(elbow + d * (FOREARM / len))
        val dir = (wrist - elbow).normalised()
        skel.position[handIdx].set(wrist + dir * 0.09f)
    }

    /**
     * Transform for a bone part, given the current pose and the way the
     * figure is [facing].
     *
     * A part's roll reference is written for a figure facing +z. The joints
     * are turned to the heading when they are posed, so the reference has to
     * be turned with them, or the torso, head and hands go on facing +z while
     * the legs walk off in another direction.
     */
    fun transformOf(skel: Skeleton, bp: BonePart, facing: Float, out: Mat4 = Mat4()): Mat4 {
        val c = cos(facing)
        val s = sin(facing)
        val r = bp.reference
        TURNED.set(r.x * c + r.z * s, r.y, -r.x * s + r.z * c)
        return Rig.aim(skel[bp.from], skel[bp.to], TURNED, out)
    }

    private val TURNED = Vec3()

    /** Total triangles, for budgeting. */
    fun triangleCount(parts: List<BonePart>): Int = parts.sumOf { it.part.mesh.triangleCount }
}
