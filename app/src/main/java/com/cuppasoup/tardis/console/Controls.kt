package com.cuppasoup.tardis.console

import com.cuppasoup.tardis.math.DEG
import com.cuppasoup.tardis.math.Mat4
import com.cuppasoup.tardis.math.PI
import com.cuppasoup.tardis.math.TAU
import com.cuppasoup.tardis.math.Vec3
import com.cuppasoup.tardis.math.clamp
import com.cuppasoup.tardis.mesh.Part
import com.cuppasoup.tardis.mesh.PartSink
import com.cuppasoup.tardis.mesh.ProfilePoint
import com.cuppasoup.tardis.render.Material
import com.cuppasoup.tardis.render.Materials
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class ControlKind {
    /** Throws through an arc and springs back or latches. */
    LEVER,
    /** Bat-handle toggle with two or three positions. */
    TOGGLE,
    /** Turns about its own axis, often with detents. */
    ROTARY,
    /** Presses in along its axis. */
    PUSH,
    /** Spoked handwheel, many turns. */
    WHEEL,
    /** Offset handle wound in a circle. */
    CRANK,
    /** Travels along a slot. */
    SLIDER,
    /** A key on a stalk. */
    KEY,
    /** Read-only, but the needle moves. */
    GAUGE,
    /** Plunger pumped up and down. */
    PUMP
}

/**
 * One operable thing on the console.
 *
 * Geometry is authored in console object space and moved at draw time about
 * [pivot]/[axis], so a lever can be thrown, a dial spun and a plunger pumped
 * without rebuilding a single vertex.
 */
class Control(
    val id: String,
    val label: String,
    val panel: String,
    val kind: ControlKind,
    val pivot: Vec3,
    val axis: Vec3,
    /** Radians of swing for rotary kinds, metres of travel for linear ones. */
    val range: Float,
    val parts: List<Part>,
    val detents: Int = 0,
    /** Springs back to zero when released — dead-man levers and buttons. */
    val sprung: Boolean = false,
    /** Description shown when the control is looked at. */
    val blurb: String = ""
) {
    /** Normalised 0..1 position. */
    var value = 0f
    var target = 0f
    var velocity = 0f
    /** Set while the pilot's hand is on it. */
    var held = false
    var hoverGlow = 0f

    private val mat = Mat4()

    /**
     * Critically-damped-ish spring toward [target], with a hard stop at each
     * end. Sprung controls fall back to zero the moment they are let go, which
     * is what makes a dead-man lever feel like one.
     */
    fun update(dt: Float) {
        val goal = if (sprung && !held) 0f else target
        val stiffness = when (kind) {
            ControlKind.PUSH, ControlKind.KEY -> 420f
            ControlKind.TOGGLE -> 280f
            ControlKind.LEVER -> 90f
            ControlKind.WHEEL, ControlKind.CRANK -> 60f
            else -> 140f
        }
        val damping = 2f * kotlin.math.sqrt(stiffness) * 0.85f
        val a = (goal - value) * stiffness - velocity * damping
        velocity += a * dt
        value += velocity * dt
        if (value < 0f) { value = 0f; if (velocity < 0f) velocity = -velocity * 0.15f }
        if (value > 1f) { value = 1f; if (velocity > 0f) velocity = -velocity * 0.15f }
        hoverGlow += ((if (held) 1f else 0f) - hoverGlow) * clamp(dt * 8f, 0f, 1f)
    }

    /** Snaps [target] to the nearest detent, so dials click into position. */
    fun snapToDetent() {
        if (detents < 2) return
        val step = 1f / (detents - 1)
        target = Math.round(target / step).toFloat() * step
    }

    /** Object-space transform for this control's moving geometry. */
    fun transform(): Mat4 {
        mat.identity()
        when (kind) {
            ControlKind.PUSH, ControlKind.KEY, ControlKind.SLIDER, ControlKind.PUMP -> {
                val d = value * range
                mat.translate(axis.x * d, axis.y * d, axis.z * d)
            }
            else -> {
                val a = value * range
                mat.translate(pivot.x, pivot.y, pivot.z)
                mat.rotateAxis(axis.x, axis.y, axis.z, a)
                mat.translate(-pivot.x, -pivot.y, -pivot.z)
            }
        }
        return mat
    }

    /** Where the pilot's hand should land, in object space, at the current position. */
    fun grip(out: Vec3 = Vec3()): Vec3 = transform().transformPoint(gripLocal, out)

    var gripLocal: Vec3 = Vec3()
}

/**
 * Builders for the console's hardware.
 *
 * Authored in a panel-local frame: +Y is the panel's outward normal, X and Z
 * lie in the panel face. Everything is built from lathes and chamfered plates,
 * because that is genuinely how the real props were made — turned brass,
 * machined aluminium and bakelite mouldings, mostly bought from antique shops.
 */
object Controls {

    // ------------------------------------------------------------ fittings

    /** A slotted pan-head screw. Cheap geometry, and it reads as "assembled". */
    fun screw(s: PartSink, radius: Float = 0.006f, mat: Material = Materials.STEEL_DARK) {
        s.m(mat).lathe(
            listOf(
                ProfilePoint(0f, 0f),
                ProfilePoint(radius * 0.92f, 0f, true),
                ProfilePoint(radius, radius * 0.22f),
                ProfilePoint(radius * 0.86f, radius * 0.45f, true),
                ProfilePoint(0f, radius * 0.52f)
            ), 14
        )
        // Slot.
        s.push().translate(0f, radius * 0.5f, 0f)
        s.m(Materials.BAKELITE_BLACK).box(radius * 1.7f, radius * 0.14f, radius * 0.28f)
        s.pop()
    }

    /** Ring of engraved tick marks around a dial. */
    fun tickRing(
        s: PartSink, radius: Float, count: Int, majorEvery: Int = 5,
        length: Float = 0.008f, mat: Material = Materials.BAKELITE_BLACK
    ) {
        for (i in 0 until count) {
            val a = i.toFloat() / count * TAU
            val major = majorEvery > 0 && i % majorEvery == 0
            val l = if (major) length * 1.7f else length
            val w = if (major) 0.0022f else 0.0013f
            s.push()
            s.translate(cos(a) * (radius - l * 0.5f), 0.0008f, sin(a) * (radius - l * 0.5f))
            s.rotateY(-a)
            s.m(mat).box(l, 0.0012f, w)
            s.pop()
        }
    }

    /** Knurling: fine diamond grip cut around a cylinder. */
    private fun knurl(s: PartSink, radius: Float, height: Float, teeth: Int = 40, depth: Float = 0.0016f) {
        for (i in 0 until teeth) {
            val a = i.toFloat() / teeth * TAU
            s.push()
            s.translate(cos(a) * radius, 0f, sin(a) * radius)
            s.rotateY(-a)
            s.rotateX(22f * DEG)
            s.m(Materials.BRASS).box(depth * 2f, height * 1.06f, 0.0022f)
            s.pop()
        }
    }

    // -------------------------------------------------------------- levers

    /**
     * A pivoting lever: cast base, fork, pin, arm and a turned grip.
     *
     * [style] 0 = ball grip, 1 = T-bar, 2 = the flat-topped throttle handle,
     * 3 = the red-topped dead-man handle.
     */
    fun lever(
        s: PartSink, movers: PartSink, id: String, label: String, panel: String,
        armLength: Float = 0.13f, style: Int = 0, sprung: Boolean = false,
        swing: Float = 70f * DEG, blurb: String = ""
    ): Control {
        val pivotHeight = 0.030f

        // --- static: base plate and fork cheeks
        s.push()
        s.m(Materials.STEEL_DARK).plate(0.062f, 0.048f, 0.008f, 0.006f, 3)
        for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) {
            s.push().translate(sx * 0.024f, 0.005f, sz * 0.017f)
            screw(s, 0.0042f)
            s.pop()
        }
        // Fork cheeks either side of the arm.
        for (sx in intArrayOf(-1, 1)) {
            s.push().translate(sx * 0.012f, pivotHeight * 0.5f + 0.004f, 0f)
            s.m(Materials.STEEL).roundedBox(0.008f, pivotHeight, 0.030f, 0.003f, 2)
            s.pop()
        }
        // Pivot pin through the fork.
        s.push().translate(0f, pivotHeight + 0.004f, 0f).rotateZ(PI * 0.5f)
        s.m(Materials.BRASS).cylinder(0.005f, 0.036f, 16)
        s.pop()
        // A quadrant plate with a slot, so the throw has somewhere to run.
        s.push().translate(0f, pivotHeight * 0.5f + 0.004f, -0.020f)
        s.m(Materials.BRASS_WORN).plate(0.044f, 0.006f, 0.036f, 0.004f, 3)
        s.pop()
        s.pop()

        // --- moving: arm and grip, authored about the pivot
        val pivot = s.pointHere(Vec3(0f, pivotHeight + 0.004f, 0f))
        val axis = s.directionHere(Vec3(1f, 0f, 0f))

        movers.push()
        movers.mul(s.transform())
        movers.translate(0f, pivotHeight + 0.004f, 0f)
        // Boss at the pivot.
        movers.push().rotateZ(PI * 0.5f)
        movers.m(Materials.BRASS).lathe(
            listOf(
                ProfilePoint(0f, -0.011f), ProfilePoint(0.011f, -0.011f, true),
                ProfilePoint(0.011f, 0.011f, true), ProfilePoint(0f, 0.011f)
            ), 20
        )
        movers.pop()
        // Arm, slightly tapered.
        movers.push().translate(0f, armLength * 0.5f, 0f)
        movers.m(Materials.STEEL).lathe(
            listOf(
                ProfilePoint(0.0075f, -armLength * 0.5f, true),
                ProfilePoint(0.0062f, armLength * 0.18f),
                ProfilePoint(0.0055f, armLength * 0.5f, true)
            ), 18
        )
        movers.pop()

        val gripY = armLength + 0.004f
        movers.push().translate(0f, gripY, 0f)
        when (style) {
            0 -> { // turned ball with a collar
                movers.m(Materials.BRASS).lathe(
                    listOf(
                        ProfilePoint(0.0060f, -0.014f, true),
                        ProfilePoint(0.0115f, -0.010f),
                        ProfilePoint(0.0105f, -0.005f, true),
                        ProfilePoint(0.0180f, 0.004f),
                        ProfilePoint(0.0168f, 0.014f),
                        ProfilePoint(0.0105f, 0.021f),
                        ProfilePoint(0f, 0.025f)
                    ), 28
                )
            }
            1 -> { // T-bar
                movers.push().rotateZ(PI * 0.5f)
                movers.m(Materials.BAKELITE_BLACK).lathe(
                    listOf(
                        ProfilePoint(0f, -0.030f), ProfilePoint(0.0075f, -0.028f, true),
                        ProfilePoint(0.0085f, -0.016f), ProfilePoint(0.0085f, 0.016f),
                        ProfilePoint(0.0075f, 0.028f, true), ProfilePoint(0f, 0.030f)
                    ), 20
                )
                movers.pop()
            }
            2 -> { // flat throttle paddle
                movers.m(Materials.BAKELITE_BLACK).roundedBox(0.030f, 0.050f, 0.014f, 0.005f, 3)
                movers.push().translate(0f, 0.012f, 0.0075f)
                movers.m(Materials.BRASS).plate(0.020f, 0.010f, 0.002f, 0.002f, 2)
                movers.pop()
            }
            else -> { // red dead-man knob
                movers.m(Materials.BAKELITE_RED).lathe(
                    listOf(
                        ProfilePoint(0.0065f, -0.012f, true),
                        ProfilePoint(0.0170f, -0.006f),
                        ProfilePoint(0.0185f, 0.006f),
                        ProfilePoint(0.0140f, 0.016f),
                        ProfilePoint(0f, 0.020f)
                    ), 26
                )
                movers.push().translate(0f, 0.020f, 0f)
                movers.m(Materials.INDICATOR_RED).sphere(0.005f, 10, 14)
                movers.pop()
            }
        }
        movers.pop()
        val grip = movers.pointHere(Vec3(0f, gripY + 0.012f, 0f))
        movers.pop()

        val parts = movers.build()
        val c = Control(
            id, label, panel, ControlKind.LEVER, pivot, axis, swing, parts,
            sprung = sprung, blurb = blurb
        )
        c.gripLocal = grip
        return c
    }

    // ------------------------------------------------------------- rotary

    /** A turned knob with a bezel, tick ring, pointer and detents. */
    fun rotary(
        s: PartSink, movers: PartSink, id: String, label: String, panel: String,
        radius: Float = 0.024f, detents: Int = 0, ticks: Int = 24,
        sweep: Float = 300f * DEG, knurled: Boolean = true, capMaterial: Material = Materials.BRASS,
        blurb: String = ""
    ): Control {
        // --- static bezel and dial face
        s.push()
        s.m(Materials.BAKELITE_CREAM).lathe(
            listOf(
                ProfilePoint(0f, 0f), ProfilePoint(radius * 1.72f, 0f, true),
                ProfilePoint(radius * 1.72f, 0.0035f, true), ProfilePoint(radius * 1.52f, 0.0050f),
                ProfilePoint(radius * 1.40f, 0.0050f, true), ProfilePoint(0f, 0.0050f)
            ), 40
        )
        tickRing(s, radius * 1.55f, ticks, 4, radius * 0.24f)
        for (i in 0 until 3) {
            val a = i.toFloat() / 3 * TAU + 0.4f
            s.push().translate(cos(a) * radius * 1.62f, 0.004f, sin(a) * radius * 1.62f)
            screw(s, 0.0038f)
            s.pop()
        }
        s.pop()

        val pivot = s.pointHere(Vec3(0f, 0f, 0f))
        val axis = s.directionHere(Vec3(0f, -1f, 0f))

        // --- moving knob
        movers.push()
        movers.mul(s.transform())
        val h = radius * 0.62f
        movers.m(capMaterial).lathe(
            listOf(
                ProfilePoint(0f, 0.0050f), ProfilePoint(radius * 0.96f, 0.0050f, true),
                ProfilePoint(radius, 0.0075f),
                ProfilePoint(radius, 0.0050f + h * 0.80f),
                ProfilePoint(radius * 0.90f, 0.0050f + h * 0.92f, true),
                ProfilePoint(radius * 0.62f, 0.0050f + h),
                ProfilePoint(0f, 0.0050f + h * 1.02f)
            ), 36
        )
        if (knurled) {
            movers.push().translate(0f, 0.0050f + h * 0.44f, 0f)
            knurl(movers, radius * 0.995f, h * 0.72f, 44)
            movers.pop()
        }
        // Pointer skirt and index line.
        movers.push().translate(radius * 0.55f, 0.0050f + h * 1.01f, 0f)
        movers.m(Materials.BAKELITE_BLACK).box(radius * 0.85f, 0.0016f, 0.0026f)
        movers.pop()
        movers.push().translate(0f, 0.0050f + h * 1.02f, 0f)
        movers.m(Materials.STEEL_DARK).lathe(
            listOf(ProfilePoint(0f, 0f), ProfilePoint(radius * 0.16f, 0f, true), ProfilePoint(radius * 0.13f, 0.0035f), ProfilePoint(0f, 0.0040f)),
            16
        )
        movers.pop()
        val grip = movers.pointHere(Vec3(0f, 0.0050f + h, 0f))
        movers.pop()

        val c = Control(
            id, label, panel, ControlKind.ROTARY, pivot, axis, sweep, movers.build(),
            detents = detents, blurb = blurb
        )
        c.gripLocal = grip
        return c
    }

    // ------------------------------------------------------------ toggles

    /** Bat-handle toggle on a threaded boss, with a knurled ring nut. */
    fun toggle(
        s: PartSink, movers: PartSink, id: String, label: String, panel: String,
        guard: Boolean = false, blurb: String = ""
    ): Control {
        s.push()
        // Ring nut.
        s.m(Materials.CHROME).lathe(
            listOf(
                ProfilePoint(0f, 0f), ProfilePoint(0.0085f, 0f, true),
                ProfilePoint(0.0085f, 0.0032f, true), ProfilePoint(0.0062f, 0.0042f),
                ProfilePoint(0f, 0.0042f)
            ), 18
        )
        if (guard) {
            for (sx in intArrayOf(-1, 1)) {
                s.push().translate(sx * 0.011f, 0.011f, 0f)
                s.m(Materials.STEEL_DARK).roundedBox(0.0022f, 0.022f, 0.014f, 0.001f, 2)
                s.pop()
            }
        }
        s.pop()

        val pivot = s.pointHere(Vec3(0f, 0.0042f, 0f))
        val axis = s.directionHere(Vec3(1f, 0f, 0f))

        movers.push()
        movers.mul(s.transform())
        movers.translate(0f, 0.0042f, 0f)
        movers.m(Materials.CHROME).lathe(
            listOf(
                ProfilePoint(0.0042f, 0f, true), ProfilePoint(0.0034f, 0.0075f),
                ProfilePoint(0.0030f, 0.0140f, true), ProfilePoint(0.0052f, 0.0165f),
                ProfilePoint(0.0046f, 0.0200f), ProfilePoint(0f, 0.0215f)
            ), 18
        )
        val grip = movers.pointHere(Vec3(0f, 0.019f, 0f))
        movers.pop()

        val c = Control(
            id, label, panel, ControlKind.TOGGLE, pivot, axis, 46f * DEG,
            movers.build(), detents = 2, blurb = blurb
        )
        c.gripLocal = grip
        return c
    }

    // ------------------------------------------------------------ buttons

    fun pushButton(
        s: PartSink, movers: PartSink, id: String, label: String, panel: String,
        radius: Float = 0.011f, capMaterial: Material = Materials.BAKELITE_RED,
        lit: Material? = null, blurb: String = ""
    ): Control {
        s.push()
        s.m(Materials.CHROME).lathe(
            listOf(
                ProfilePoint(radius * 1.55f, 0f, true),
                ProfilePoint(radius * 1.55f, 0.0030f, true),
                ProfilePoint(radius * 1.22f, 0.0044f),
                ProfilePoint(radius * 1.14f, 0.0044f, true),
                ProfilePoint(radius * 1.14f, -0.004f)
            ), 24
        )
        s.m(Materials.BAKELITE_BLACK).disc(radius * 1.14f, -0.004f, 24, true)
        s.pop()

        val axis = s.directionHere(Vec3(0f, -1f, 0f))
        val pivot = s.pointHere()

        movers.push()
        movers.mul(s.transform())
        movers.m(capMaterial).lathe(
            listOf(
                ProfilePoint(0f, -0.002f), ProfilePoint(radius, -0.002f, true),
                ProfilePoint(radius, 0.0052f),
                ProfilePoint(radius * 0.94f, 0.0068f),
                ProfilePoint(radius * 0.62f, 0.0080f),
                ProfilePoint(0f, 0.0085f)
            ), 26
        )
        if (lit != null) {
            movers.push().translate(0f, 0.0072f, 0f)
            movers.m(lit).lathe(
                listOf(ProfilePoint(0f, 0f), ProfilePoint(radius * 0.52f, 0f, true), ProfilePoint(radius * 0.40f, 0.0016f), ProfilePoint(0f, 0.0020f)),
                18
            )
            movers.pop()
        }
        val grip = movers.pointHere(Vec3(0f, 0.008f, 0f))
        movers.pop()

        val c = Control(
            id, label, panel, ControlKind.PUSH, pivot, axis, 0.0038f,
            movers.build(), sprung = true, blurb = blurb
        )
        c.gripLocal = grip
        return c
    }

    // ------------------------------------------------------------- wheels

    /** Spoked handwheel — the sort bolted to a valve. */
    fun handWheel(
        s: PartSink, movers: PartSink, id: String, label: String, panel: String,
        radius: Float = 0.045f, spokes: Int = 5, blurb: String = ""
    ): Control {
        s.push()
        s.m(Materials.STEEL_DARK).lathe(
            listOf(
                ProfilePoint(0f, 0f), ProfilePoint(radius * 0.30f, 0f, true),
                ProfilePoint(radius * 0.28f, 0.010f), ProfilePoint(0f, 0.010f)
            ), 22
        )
        s.pop()

        val pivot = s.pointHere()
        val axis = s.directionHere(Vec3(0f, -1f, 0f))

        movers.push()
        movers.mul(s.transform())
        movers.translate(0f, 0.014f, 0f)
        // Rim.
        movers.push().rotateX(PI * 0.5f)
        movers.m(Materials.IRON_CAST).torus(radius, 0.0062f, 44, 12)
        movers.pop()
        // Hub.
        movers.m(Materials.BRASS).lathe(
            listOf(
                ProfilePoint(0f, -0.008f), ProfilePoint(radius * 0.20f, -0.008f, true),
                ProfilePoint(radius * 0.20f, 0.006f, true), ProfilePoint(radius * 0.14f, 0.010f),
                ProfilePoint(0f, 0.010f)
            ), 22
        )
        // Spokes, slightly elliptical in section.
        for (i in 0 until spokes) {
            val a = i.toFloat() / spokes * TAU
            movers.push()
            movers.rotateY(a)
            movers.translate(radius * 0.58f, 0f, 0f)
            movers.rotateZ(PI * 0.5f)
            movers.m(Materials.IRON_CAST).lathe(
                listOf(
                    ProfilePoint(0.0052f, -radius * 0.42f, true),
                    ProfilePoint(0.0038f, 0f),
                    ProfilePoint(0.0048f, radius * 0.42f, true)
                ), 10
            )
            movers.pop()
        }
        // A turning handle on the rim.
        movers.push().translate(radius, 0.010f, 0f)
        movers.m(Materials.OAK_DARK).lathe(
            listOf(
                ProfilePoint(0f, 0f), ProfilePoint(0.0062f, 0.002f, true),
                ProfilePoint(0.0070f, 0.012f), ProfilePoint(0.0052f, 0.024f), ProfilePoint(0f, 0.027f)
            ), 18
        )
        movers.pop()
        val grip = movers.pointHere(Vec3(radius, 0.024f, 0f))
        movers.pop()

        val c = Control(id, label, panel, ControlKind.WHEEL, pivot, axis, TAU * 1.5f, movers.build(), blurb = blurb)
        c.gripLocal = grip
        return c
    }

    /** Offset crank handle, the sort you wind. */
    fun crank(
        s: PartSink, movers: PartSink, id: String, label: String, panel: String,
        armLength: Float = 0.042f, blurb: String = ""
    ): Control {
        s.push()
        s.m(Materials.STEEL_DARK).lathe(
            listOf(
                ProfilePoint(0f, 0f), ProfilePoint(0.016f, 0f, true),
                ProfilePoint(0.014f, 0.009f), ProfilePoint(0f, 0.009f)
            ), 20
        )
        s.pop()
        val pivot = s.pointHere()
        val axis = s.directionHere(Vec3(0f, -1f, 0f))

        movers.push()
        movers.mul(s.transform())
        movers.translate(0f, 0.012f, 0f)
        movers.m(Materials.BRASS).lathe(
            listOf(ProfilePoint(0f, -0.004f), ProfilePoint(0.010f, -0.004f, true), ProfilePoint(0.010f, 0.005f, true), ProfilePoint(0f, 0.005f)),
            18
        )
        movers.push().translate(armLength * 0.5f, 0.002f, 0f)
        movers.m(Materials.BRASS).roundedBox(armLength, 0.006f, 0.011f, 0.0025f, 2)
        movers.pop()
        movers.push().translate(armLength, 0.006f, 0f)
        movers.m(Materials.OAK_DARK).lathe(
            listOf(
                ProfilePoint(0f, 0f), ProfilePoint(0.0058f, 0.001f, true),
                ProfilePoint(0.0066f, 0.010f), ProfilePoint(0.0050f, 0.021f), ProfilePoint(0f, 0.024f)
            ), 16
        )
        movers.pop()
        val grip = movers.pointHere(Vec3(armLength, 0.020f, 0f))
        movers.pop()

        val c = Control(id, label, panel, ControlKind.CRANK, pivot, axis, TAU * 2f, movers.build(), blurb = blurb)
        c.gripLocal = grip
        return c
    }

    // ------------------------------------------------------------ sliders

    fun slider(
        s: PartSink, movers: PartSink, id: String, label: String, panel: String,
        travel: Float = 0.070f, blurb: String = ""
    ): Control {
        s.push()
        s.m(Materials.BAKELITE_BLACK).plate(travel + 0.030f, 0.024f, 0.005f, 0.004f, 3)
        // Slot.
        s.push().translate(0f, 0.004f, 0f)
        s.m(Materials.STEEL_DARK).box(travel + 0.006f, 0.003f, 0.007f)
        s.pop()
        tickRingLinear(s, travel, 11)
        s.pop()

        val axis = s.directionHere(Vec3(1f, 0f, 0f))
        val pivot = s.pointHere()

        movers.push()
        movers.mul(s.transform())
        movers.translate(-travel * 0.5f, 0.005f, 0f)
        movers.m(Materials.BAKELITE_CREAM).roundedBox(0.014f, 0.013f, 0.019f, 0.003f, 2)
        movers.push().translate(0f, 0.007f, 0f)
        movers.m(Materials.BRASS).box(0.016f, 0.0018f, 0.021f)
        movers.pop()
        val grip = movers.pointHere(Vec3(0f, 0.010f, 0f))
        movers.pop()

        val c = Control(id, label, panel, ControlKind.SLIDER, pivot, axis, travel, movers.build(), blurb = blurb)
        c.gripLocal = grip
        return c
    }

    private fun tickRingLinear(s: PartSink, span: Float, count: Int) {
        for (i in 0 until count) {
            val t = i.toFloat() / (count - 1) - 0.5f
            val major = i % 5 == 0
            s.push().translate(t * span, 0.0052f, 0.010f)
            s.m(Materials.BAKELITE_CREAM).box(0.0013f, 0.0010f, if (major) 0.0060f else 0.0036f)
            s.pop()
        }
    }

    // ------------------------------------------------------------- gauges

    /** A round instrument: bezel, glass, printed face and a needle that moves. */
    fun gauge(
        s: PartSink, movers: PartSink, id: String, label: String, panel: String,
        radius: Float = 0.030f, faceMaterial: Material = Materials.BAKELITE_CREAM, blurb: String = ""
    ): Control {
        s.push()
        // Bezel ring.
        s.m(Materials.BRASS).lathe(
            listOf(
                ProfilePoint(radius * 1.20f, -0.004f, true),
                ProfilePoint(radius * 1.28f, 0.002f),
                ProfilePoint(radius * 1.26f, 0.012f, true),
                ProfilePoint(radius * 1.06f, 0.015f),
                ProfilePoint(radius * 1.02f, 0.013f, true),
                ProfilePoint(radius * 1.02f, 0.002f)
            ), 40
        )
        // Dial face, recessed.
        s.push().translate(0f, 0.002f, 0f)
        s.m(faceMaterial).disc(radius * 1.02f, 0f, 36, true)
        s.pop()
        s.push().translate(0f, 0.003f, 0f)
        tickRing(s, radius * 0.88f, 40, 5, radius * 0.16f)
        s.pop()
        // Cover glass.
        s.push().translate(0f, 0.0125f, 0f)
        s.m(Materials.GLASS).disc(radius * 1.04f, 0f, 36, true)
        s.pop()
        s.pop()

        val pivot = s.pointHere(Vec3(0f, 0.004f, 0f))
        val axis = s.directionHere(Vec3(0f, -1f, 0f))

        movers.push()
        movers.mul(s.transform())
        movers.translate(0f, 0.005f, 0f)
        // Needle: counterweighted tail, tapered blade.
        movers.push().translate(radius * 0.36f, 0f, 0f)
        movers.m(Materials.INDICATOR_RED).box(radius * 0.80f, 0.0011f, 0.0022f)
        movers.pop()
        movers.push().translate(-radius * 0.13f, 0f, 0f)
        movers.m(Materials.BAKELITE_BLACK).box(radius * 0.26f, 0.0011f, 0.0030f)
        movers.pop()
        movers.m(Materials.BRASS).lathe(
            listOf(ProfilePoint(0f, -0.001f), ProfilePoint(radius * 0.10f, -0.001f, true), ProfilePoint(radius * 0.08f, 0.0026f), ProfilePoint(0f, 0.0030f)),
            14
        )
        movers.pop()

        val c = Control(id, label, panel, ControlKind.GAUGE, pivot, axis, 270f * DEG, movers.build(), blurb = blurb)
        c.gripLocal = pivot
        return c
    }

    // -------------------------------------------------------------- pumps

    /** The bicycle-pump plunger. Genuinely one of the controls on the real prop. */
    fun pump(
        s: PartSink, movers: PartSink, id: String, label: String, panel: String,
        barrel: Float = 0.090f, blurb: String = ""
    ): Control {
        s.push()
        s.m(Materials.BRASS_WORN).lathe(
            listOf(
                ProfilePoint(0f, 0f), ProfilePoint(0.020f, 0f, true),
                ProfilePoint(0.020f, 0.006f), ProfilePoint(0.014f, 0.010f, true),
                ProfilePoint(0.014f, barrel), ProfilePoint(0.016f, barrel + 0.004f, true),
                ProfilePoint(0.0125f, barrel + 0.006f), ProfilePoint(0.0125f, 0.010f)
            ), 30
        )
        s.pop()

        val axis = s.directionHere(Vec3(0f, -1f, 0f))
        val pivot = s.pointHere()

        movers.push()
        movers.mul(s.transform())
        movers.translate(0f, barrel + 0.030f, 0f)
        movers.m(Materials.CHROME).lathe(
            listOf(ProfilePoint(0.0058f, -0.040f, true), ProfilePoint(0.0058f, 0f, true)), 16
        )
        movers.m(Materials.OAK_DARK).lathe(
            listOf(
                ProfilePoint(0f, 0f), ProfilePoint(0.0130f, 0.002f, true),
                ProfilePoint(0.0140f, 0.008f), ProfilePoint(0.0120f, 0.018f),
                ProfilePoint(0f, 0.021f)
            ), 22
        )
        val grip = movers.pointHere(Vec3(0f, 0.014f, 0f))
        movers.pop()

        val c = Control(id, label, panel, ControlKind.PUMP, pivot, axis, 0.048f, movers.build(), sprung = true, blurb = blurb)
        c.gripLocal = grip
        return c
    }

    // --------------------------------------------------------- typewriter

    /**
     * The spatial location input: a bank of round keys on stalks.
     *
     * Returns one control per key so they can be struck individually, which is
     * what makes typing coordinates feel like typing rather than a menu.
     */
    fun keyboard(
        s: PartSink, movers: PartSink, panel: String,
        cols: Int = 8, rows: Int = 3, pitch: Float = 0.017f
    ): List<Control> {
        val out = ArrayList<Control>(cols * rows)
        s.push()
        s.m(Materials.BAKELITE_BLACK).plate(cols * pitch + 0.014f, rows * pitch + 0.014f, 0.007f, 0.005f, 3)
        s.pop()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val x = (c - (cols - 1) * 0.5f) * pitch
                val z = (r - (rows - 1) * 0.5f) * pitch
                s.push()
                s.translate(x, 0.006f, z + r * 0.0015f)
                // Stalk collar.
                s.m(Materials.CHROME).lathe(
                    listOf(ProfilePoint(0f, 0f), ProfilePoint(0.0042f, 0f, true), ProfilePoint(0.0038f, 0.0030f), ProfilePoint(0f, 0.0030f)),
                    12
                )
                val axis = s.directionHere(Vec3(0f, -1f, 0f))
                val pivot = s.pointHere()

                movers.push()
                movers.mul(s.transform())
                movers.translate(0f, 0.0030f, 0f)
                movers.m(Materials.CHROME).lathe(
                    listOf(ProfilePoint(0.0016f, 0f, true), ProfilePoint(0.0016f, 0.0075f, true)), 8
                )
                movers.push().translate(0f, 0.0085f, 0f)
                val cap = if (r == 0) Materials.BAKELITE_CREAM else Materials.BAKELITE_BLACK
                movers.m(cap).lathe(
                    listOf(
                        ProfilePoint(0f, -0.0020f), ProfilePoint(0.0066f, -0.0020f, true),
                        ProfilePoint(0.0068f, 0.0012f), ProfilePoint(0.0056f, 0.0030f),
                        ProfilePoint(0f, 0.0026f)
                    ), 16
                )
                movers.pop()
                val grip = movers.pointHere(Vec3(0f, 0.011f, 0f))
                movers.pop()
                s.pop()

                val k = Control(
                    "key_${r}_$c", "Key", panel, ControlKind.KEY, pivot, axis, 0.0026f,
                    movers.build(), sprung = true
                )
                k.gripLocal = grip
                out.add(k)
            }
        }
        return out
    }

    // ------------------------------------------------------------ displays

    /** A backlit readout window with a chunky brass surround. */
    fun readout(s: PartSink, w: Float, h: Float, glow: Material = Materials.SCREEN) {
        s.push()
        s.m(Materials.BRASS_WORN).plate(w + 0.012f, h + 0.012f, 0.008f, 0.004f, 3)
        s.push().translate(0f, 0.005f, 0f)
        s.m(glow).plate(w, h, 0.003f, 0.002f, 2)
        s.pop()
        s.push().translate(0f, 0.007f, 0f)
        s.m(Materials.GLASS).plate(w + 0.004f, h + 0.004f, 0.0016f, 0.002f, 2)
        s.pop()
        for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) {
            s.push().translate(sx * (w * 0.5f + 0.004f), 0.005f, sz * (h * 0.5f + 0.004f))
            screw(s, 0.0034f)
            s.pop()
        }
        s.pop()
    }

    /** A row of small indicator lamps in a brass strip. */
    fun lampStrip(s: PartSink, count: Int, pitch: Float = 0.016f, materials: Array<Material>) {
        s.push()
        s.m(Materials.BRASS).plate(count * pitch + 0.010f, 0.022f, 0.006f, 0.003f, 2)
        for (i in 0 until count) {
            val x = (i - (count - 1) * 0.5f) * pitch
            s.push().translate(x, 0.004f, 0f)
            s.m(Materials.CHROME).lathe(
                listOf(ProfilePoint(0f, 0f), ProfilePoint(0.0055f, 0f, true), ProfilePoint(0.0050f, 0.0022f), ProfilePoint(0f, 0.0022f)),
                12
            )
            s.push().translate(0f, 0.0022f, 0f)
            s.m(materials[i % materials.size]).lathe(
                listOf(
                    ProfilePoint(0f, 0f), ProfilePoint(0.0042f, 0f, true),
                    ProfilePoint(0.0042f, 0.0020f), ProfilePoint(0.0030f, 0.0038f), ProfilePoint(0f, 0.0042f)
                ), 14
            )
            s.pop()
            s.pop()
        }
        s.pop()
    }
}
