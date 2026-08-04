package com.cuppasoup.tardis.console

import com.cuppasoup.tardis.math.DEG
import com.cuppasoup.tardis.math.PI
import com.cuppasoup.tardis.math.TAU
import com.cuppasoup.tardis.math.Vec3
import com.cuppasoup.tardis.math.lerp
import com.cuppasoup.tardis.mesh.Part
import com.cuppasoup.tardis.mesh.PartSink
import com.cuppasoup.tardis.mesh.ProfilePoint
import com.cuppasoup.tardis.render.Material
import com.cuppasoup.tardis.render.Materials
import kotlin.math.cos
import kotlin.math.sin

/** The assembled console: static geometry, operable controls, and the rotor. */
class ConsoleModel(
    val staticParts: List<Part>,
    val controls: List<Control>,
    val rotorParts: List<Part>,
    val rotorTravel: Float
) {
    /** 0 = fully down, 1 = fully up. Driven by the flight system, not the pilot. */
    var rotorPhase = 0f

    fun controlById(id: String): Control? = controls.firstOrNull { it.id == id }

    fun update(dt: Float) {
        for (c in controls) c.update(dt)
    }

    val triangleCount: Int
        get() = staticParts.sumOf { it.mesh.triangleCount } +
            rotorParts.sumOf { it.mesh.triangleCount } +
            controls.sumOf { c -> c.parts.sumOf { it.mesh.triangleCount } }
}

/**
 * Builds the TARDIS console.
 *
 * Hexagonal, six main panels with six raised secondary panels between them and
 * the time rotor rising from a plinth at the centre — and the controls on each
 * panel are the named ones: the helm panel carries the handbrake and the
 * space-time throttle, fabrication carries the dematerialisation lever and the
 * zig-zag plotter, mechanical carries the door release and the gyroscopic
 * stabiliser, and so on round the six.
 *
 * All of it is turned, milled and cast in code. Nothing here is an imported
 * model, which is the only way a console this fiddly was ever going to exist.
 */
object ConsoleBuilder {

    // Overall dimensions, in metres.
    const val INNER_RADIUS = 0.62f
    const val OUTER_RADIUS = 1.42f
    const val INNER_HEIGHT = 1.20f
    const val OUTER_HEIGHT = 0.95f
    const val ROTOR_RADIUS = 0.235f
    const val ROTOR_BASE_Y = 1.34f
    const val ROTOR_TOP_Y = 3.32f

    private val TILT: Float get() {
        val dy = INNER_HEIGHT - OUTER_HEIGHT
        val dr = OUTER_RADIUS - INNER_RADIUS
        return kotlin.math.atan2(dy, dr)
    }

    private val PANEL_LENGTH: Float get() {
        val dy = INNER_HEIGHT - OUTER_HEIGHT
        val dr = OUTER_RADIUS - INNER_RADIUS
        return kotlin.math.sqrt(dr * dr + dy * dy)
    }

    val PANEL_NAMES = arrayOf(
        "Helm", "Navigation", "Communications", "Fabrication", "Diagnostic", "Mechanical"
    )

    fun build(): ConsoleModel {
        val s = PartSink("console_")
        val controls = ArrayList<Control>()

        plinth(s)
        columnHousing(s)
        undercroft(s)

        for (i in 0 until 6) {
            val angle = i * 60f * DEG
            panelStructure(s, angle)
            panelFurniture(s, angle, i)
            secondaryPanel(s, angle + 30f * DEG)
        }

        // Controls, panel by panel. Each gets its own frame so the geometry can
        // be authored in comfortable local coordinates.
        for (i in 0 until 6) {
            val angle = i * 60f * DEG
            controls.addAll(panelControls(s, i, angle))
        }

        val rotorSink = PartSink("rotor_")
        val travel = rotor(s, rotorSink)

        return ConsoleModel(s.build(), controls, rotorSink.build(), travel)
    }

    /** Positions a frame on panel [index]'s face at (u across, v up-slope), both -1..1. */
    private fun onPanel(s: PartSink, angle: Float, u: Float, v: Float) {
        s.rotateY(angle)
        val midR = (INNER_RADIUS + OUTER_RADIUS) * 0.5f
        val midY = (INNER_HEIGHT + OUTER_HEIGHT) * 0.5f
        s.translate(0f, midY, midR)
        s.rotateX(-TILT)
        // Local +Z runs outward down the slope, +X is tangential.
        val halfLen = PANEL_LENGTH * 0.5f
        val z = v * (halfLen - 0.055f)
        // Chord width grows with radius; keep a margin off the mitred edges.
        val t = (v + 1f) * 0.5f
        val chord = lerp(INNER_RADIUS, OUTER_RADIUS, t)
        val halfWidth = chord * 0.5f - 0.055f
        s.translate(u * halfWidth, 0.032f, z)
    }

    // -------------------------------------------------------------- plinth

    private fun plinth(s: PartSink) {
        val hex = s.m(Materials.IRON_CAST).regularPolygon(6, 1.16f, 30f * DEG)
        val hexTop = s.m(Materials.IRON_CAST).regularPolygon(6, 0.86f, 30f * DEG)

        // Stepped cast base.
        s.push().translate(0f, 0.055f, 0f)
        s.m(Materials.IRON_CAST).prism(hex, 0.11f, 0.020f, 0.014f, capTop = false)
        s.pop()
        s.push().translate(0f, 0.175f, 0f)
        s.m(Materials.IRON_CAST).prism(hexTop, 0.13f, 0.016f, 0.012f, capTop = false, taper = 0.92f)
        s.pop()

        // Brass banding round each step — catches the rotor light beautifully.
        for (y in floatArrayOf(0.112f, 0.242f)) {
            s.push().translate(0f, y, 0f).rotateX(PI * 0.5f)
            s.m(Materials.BRASS_WORN).torus(if (y < 0.2f) 1.14f else 0.83f, 0.014f, 60, 10)
            s.pop()
        }

        // Six cast feet at the hexagon's points.
        for (i in 0 until 6) {
            val a = 30f * DEG + i * 60f * DEG
            s.push()
            s.translate(cos(a) * 1.10f, 0.028f, sin(a) * 1.10f)
            s.rotateY(-a)
            s.m(Materials.IRON_CAST).lathe(
                listOf(
                    ProfilePoint(0.085f, -0.028f, true), ProfilePoint(0.082f, -0.008f),
                    ProfilePoint(0.055f, 0.010f, true), ProfilePoint(0.050f, 0.048f)
                ), 20
            )
            s.pop()
        }
    }

    /** The tapered housing between the plinth and the underside of the panels. */
    private fun columnHousing(s: PartSink) {
        s.push().translate(0f, 0.62f, 0f)
        s.m(Materials.STEEL_DARK).lathe(
            listOf(
                ProfilePoint(0.62f, -0.38f, true),
                ProfilePoint(0.60f, -0.30f),
                ProfilePoint(0.50f, -0.05f),
                ProfilePoint(0.455f, 0.16f, true),
                ProfilePoint(0.44f, 0.26f),
                ProfilePoint(0.42f, 0.38f, true)
            ), 54
        )
        s.pop()

        // Six vertical ribs, tying the plinth to the panel ring.
        for (i in 0 until 6) {
            val a = i * 60f * DEG + 30f * DEG
            s.push()
            s.rotateY(a)
            s.translate(0f, 0.60f, 0.545f)
            s.rotateX(6f * DEG)
            s.m(Materials.BRASS_WORN).roundedBox(0.062f, 0.72f, 0.038f, 0.010f, 3)
            for (y in floatArrayOf(-0.28f, 0.28f)) {
                s.push().translate(0f, y, 0.021f)
                Controls.screw(s, 0.006f)
                s.pop()
            }
            s.pop()
        }

        // Glowing gap at the top of the housing, under the panel ring.
        s.push().translate(0f, 1.005f, 0f)
        s.m(Materials.PANEL_BACKLIGHT).lathe(
            listOf(ProfilePoint(0.435f, -0.028f, true), ProfilePoint(0.435f, 0.028f, true)), 48
        )
        s.pop()
    }

    /** Pipework and cable looms under the panel ring — seen from a low camera. */
    private fun undercroft(s: PartSink) {
        for (i in 0 until 6) {
            val a = i * 60f * DEG + 12f * DEG
            val path = ArrayList<Vec3>()
            for (k in 0..7) {
                val t = k / 7f
                val r = lerp(0.50f, 1.24f, t)
                val y = lerp(0.86f, 0.74f, t) - 0.10f * sin(t * PI)
                val aa = a + t * 16f * DEG
                path.add(Vec3(cos(aa) * r, y, sin(aa) * r))
            }
            s.m(Materials.RUBBER).tube(path, 0.017f, 10)

            val path2 = ArrayList<Vec3>()
            for (k in 0..7) {
                val t = k / 7f
                val r = lerp(0.52f, 1.18f, t)
                val y = lerp(0.90f, 0.80f, t) - 0.06f * sin(t * PI)
                val aa = a - t * 10f * DEG + 24f * DEG
                path2.add(Vec3(cos(aa) * r, y, sin(aa) * r))
            }
            s.m(Materials.COPPER).tube(path2, 0.011f, 10)
        }
    }

    // -------------------------------------------------------------- panels

    /** One of the six main panels: bezel frame, face, and mitred sides. */
    private fun panelStructure(s: PartSink, angle: Float) {
        s.push()
        s.rotateY(angle)
        val midR = (INNER_RADIUS + OUTER_RADIUS) * 0.5f
        val midY = (INNER_HEIGHT + OUTER_HEIGHT) * 0.5f
        s.translate(0f, midY, midR)
        s.rotateX(-TILT)

        val halfLen = PANEL_LENGTH * 0.5f
        val innerHalf = INNER_RADIUS * 0.5f
        val outerHalf = OUTER_RADIUS * 0.5f

        // Trapezoid outline of the panel, slightly inset from the true mitre.
        val inset = 0.008f
        val poly = listOf(
            floatArrayOf(-(innerHalf - inset), -(halfLen - inset)),
            floatArrayOf(innerHalf - inset, -(halfLen - inset)),
            floatArrayOf(outerHalf - inset, halfLen - inset),
            floatArrayOf(-(outerHalf - inset), halfLen - inset)
        )
        // Panel body, open at the top — the frame and the recessed face close it.
        s.m(Materials.IRON_CAST).prism(poly, 0.10f, 0.008f, 0.006f, capTop = false)

        // The working face sits well below the rim, so the frame reads as a
        // raised bezel rather than a plate lying on the panel.
        val bezelInset = 0.058f
        val bpoly = listOf(
            floatArrayOf(-(innerHalf - bezelInset), -(halfLen - bezelInset)),
            floatArrayOf(innerHalf - bezelInset, -(halfLen - bezelInset)),
            floatArrayOf(outerHalf - bezelInset, halfLen - bezelInset),
            floatArrayOf(-(outerHalf - bezelInset), halfLen - bezelInset)
        )
        s.m(Materials.BRASS_WORN).ring(poly, bpoly, 0.030f, 0.052f)

        // Recessed working face.
        s.push().translate(0f, 0.026f, 0f)
        s.m(Materials.BAKELITE_BLACK).prism(bpoly, 0.008f, 0.002f, 0.002f, capBottom = false)
        s.pop()

        // Fixings around the frame.
        for (i in 0 until 4) {
            val a = poly[i]
            val b = poly[(i + 1) % 4]
            for (t in floatArrayOf(0.18f, 0.5f, 0.82f)) {
                val x = lerp(a[0], b[0], t)
                val z = lerp(a[1], b[1], t)
                s.push().translate(x * 0.965f, 0.052f, z * 0.965f)
                Controls.screw(s, 0.0060f, Materials.BRASS)
                s.pop()
            }
        }
        s.pop()
    }

    /**
     * Fills the empty space on a panel with the ordinary hardware a working
     * console would carry: banks of toggles, rows of lamps, blanking plates and
     * label strips. Without it the panels read as empty tables — real control
     * surfaces are dense, and the density is most of what sells them.
     */
    private fun panelFurniture(s: PartSink, angle: Float, index: Int) {
        val rng = java.util.Random(9000L + index)

        // A bank of small toggles along the inner edge.
        s.push()
        onPanel(s, angle, -0.10f, -0.72f)
        for (i in 0 until 6) {
            s.push().translate((i - 2.5f) * 0.030f, 0f, 0f)
            s.m(Materials.CHROME).lathe(
                listOf(
                    ProfilePoint(0f, 0f), ProfilePoint(0.0075f, 0f, true),
                    ProfilePoint(0.0075f, 0.0028f, true), ProfilePoint(0.0055f, 0.0038f),
                    ProfilePoint(0f, 0.0038f)
                ), 14
            )
            s.push().translate(0f, 0.0038f, 0f).rotateX((if (i % 2 == 0) 24f else -24f) * DEG)
            s.m(Materials.CHROME).lathe(
                listOf(
                    ProfilePoint(0.0036f, 0f, true), ProfilePoint(0.0028f, 0.0090f),
                    ProfilePoint(0.0044f, 0.0125f), ProfilePoint(0f, 0.0155f)
                ), 12
            )
            s.pop()
            s.pop()
        }
        s.pop()

        // Lamp rows and blanking plates scattered over the face.
        val spots = arrayOf(
            floatArrayOf(-0.80f, 0.14f), floatArrayOf(0.05f, 0.22f),
            floatArrayOf(0.86f, -0.18f), floatArrayOf(-0.42f, 0.86f),
            floatArrayOf(0.46f, 0.88f)
        )
        val lampColours = arrayOf(
            Materials.INDICATOR_AMBER, Materials.INDICATOR_GREEN,
            Materials.INDICATOR_RED, Materials.INDICATOR_BLUE
        )
        for ((k, sp) in spots.withIndex()) {
            s.push()
            onPanel(s, angle, sp[0], sp[1])
            s.rotateY(rng.nextFloat() * 0.6f - 0.3f)
            when ((k + index) % 3) {
                0 -> Controls.lampStrip(s, 3, 0.018f, lampColours)
                1 -> {
                    // Blanking plate with fixings — every real panel has one.
                    s.m(Materials.STEEL_DARK).plate(0.055f, 0.038f, 0.004f, 0.004f, 2)
                    for (sx in intArrayOf(-1, 1)) {
                        s.push().translate(sx * 0.020f, 0.003f, 0f)
                        Controls.screw(s, 0.0040f)
                        s.pop()
                    }
                }
                else -> {
                    // Engraved label strip.
                    s.m(Materials.BRASS).plate(0.072f, 0.016f, 0.003f, 0.002f, 2)
                    for (i in 0 until 5) {
                        s.push().translate((i - 2) * 0.012f, 0.0026f, 0f)
                        s.m(Materials.BAKELITE_BLACK).box(0.006f, 0.0008f, 0.0022f)
                        s.pop()
                    }
                }
            }
            s.pop()
        }

        // A raised sub-chassis carrying the outer row of instruments.
        s.push()
        onPanel(s, angle, 0.0f, 0.90f)
        s.m(Materials.STEEL_DARK).plate(0.62f, 0.10f, 0.020f, 0.008f, 3)
        s.pop()
    }

    /** The raised secondary panels that sit between the six main ones. */
    private fun secondaryPanel(s: PartSink, angle: Float) {
        s.push()
        s.rotateY(angle)
        s.translate(0f, INNER_HEIGHT + 0.075f, INNER_RADIUS + 0.115f)
        s.rotateX(-58f * DEG)
        s.m(Materials.BRASS_WORN).plate(0.185f, 0.235f, 0.020f, 0.012f, 3)
        s.push().translate(0f, 0.011f, 0f)
        s.m(Materials.BAKELITE_BLACK).plate(0.152f, 0.200f, 0.005f, 0.008f, 3)
        s.pop()
        // A small backlit readout and a lamp strip on each.
        s.push().translate(0f, 0.014f, -0.052f)
        Controls.readout(s, 0.115f, 0.055f)
        s.pop()
        s.push().translate(0f, 0.014f, 0.055f)
        Controls.lampStrip(
            s, 5, 0.021f,
            arrayOf(Materials.INDICATOR_AMBER, Materials.INDICATOR_GREEN, Materials.INDICATOR_BLUE, Materials.INDICATOR_AMBER, Materials.INDICATOR_RED)
        )
        s.pop()
        s.pop()
    }

    // ------------------------------------------------------------ controls

    private fun panelControls(s: PartSink, index: Int, angle: Float): List<Control> {
        val panel = PANEL_NAMES[index]
        val out = ArrayList<Control>()

        fun at(u: Float, v: Float, block: (PartSink, PartSink) -> Control?) {
            s.push()
            onPanel(s, angle, u, v)
            val movers = PartSink("ctl_")
            val c = block(s, movers)
            if (c != null) out.add(c)
            s.pop()
        }

        fun atMany(u: Float, v: Float, block: (PartSink, PartSink) -> List<Control>) {
            s.push()
            onPanel(s, angle, u, v)
            val movers = PartSink("ctl_")
            out.addAll(block(s, movers))
            s.pop()
        }

        when (index) {
            0 -> { // ---------------------------------------------------- HELM
                at(-0.58f, -0.42f) { st, mv ->
                    Controls.lever(
                        st, mv, "handbrake", "Time Rotor Handbrake", panel,
                        armLength = 0.155f, style = 1, swing = 62f * DEG,
                        blurb = "Left engaged, she materialises with the brakes on. That is what makes the noise."
                    )
                }
                at(0.30f, -0.30f) { st, mv ->
                    Controls.lever(
                        st, mv, "throttle", "Space-Time Throttle", panel,
                        armLength = 0.125f, style = 2, swing = 54f * DEG,
                        blurb = "How hard she is pushed through the vortex. Too much and the drift gets away from you."
                    )
                }
                // The eyepiece: a periscope on a brass swan-neck.
                s.push()
                onPanel(s, angle, 0.0f, 0.60f)
                eyepiece(s)
                s.pop()
                at(-0.62f, 0.55f) { st, mv ->
                    Controls.gauge(st, mv, "helm_att", "Attitude", panel, 0.038f, blurb = "Ship's attitude relative to the vortex wall.")
                }
                at(0.66f, 0.62f) { st, mv ->
                    Controls.rotary(st, mv, "helm_trim", "Helm Trim", panel, 0.022f, detents = 7, blurb = "Fine trim on the helm.")
                }
            }

            1 -> { // ---------------------------------------------- NAVIGATION
                at(-0.55f, -0.34f) { st, mv ->
                    Controls.rotary(
                        st, mv, "helmic", "Helmic Regulator", panel,
                        radius = 0.046f, detents = 12, ticks = 36, sweep = 330f * DEG,
                        capMaterial = Materials.BRASS,
                        blurb = "Governs the accuracy of travel through the vortex. Turn it and you will be thousands of years out."
                    )
                }
                at(0.30f, -0.44f) { st, mv ->
                    Controls.gauge(st, mv, "pointer", "Directional Pointer", panel, 0.042f, blurb = "Which way she is actually going, as opposed to where you set.")
                }
                at(0.72f, 0.10f) { st, mv ->
                    Controls.rotary(st, mv, "atom_accel", "Atom Accelerator", panel, 0.028f, detents = 5, blurb = "Accelerates the atoms. Nobody has ever asked which atoms.")
                }
                atMany(-0.18f, 0.58f) { st, mv ->
                    Controls.keyboard(st, mv, panel, cols = 8, rows = 3, pitch = 0.0185f)
                }
                at(0.66f, 0.66f) { st, mv ->
                    Controls.slider(st, mv, "nav_vector", "Vector Offset", panel, 0.062f, blurb = "Lateral offset on the plotted course.")
                }
                s.push(); onPanel(s, angle, -0.70f, 0.30f)
                Controls.readout(s, 0.13f, 0.062f, Materials.SCREEN)
                s.pop()
            }

            2 -> { // ------------------------------------------ COMMUNICATIONS
                s.push(); onPanel(s, angle, -0.52f, -0.30f)
                telephone(s)
                s.pop()
                at(0.28f, -0.40f) { st, mv ->
                    Controls.handWheel(st, mv, "radio_tune", "Radio Wave Detector", panel, 0.044f, 5, blurb = "Sweeps the electromagnetic spectrum. Mostly it finds static.")
                }
                at(0.74f, 0.12f) { st, mv ->
                    Controls.rotary(st, mv, "com_gain", "Com Gain", panel, 0.024f, detents = 9, capMaterial = Materials.BAKELITE_BLACK, blurb = "Gain on the digital com.")
                }
                at(-0.66f, 0.52f) { st, mv ->
                    Controls.toggle(st, mv, "recorder", "Voice Recorder", panel, blurb = "Records everything said in this room. It has never been played back.")
                }
                at(-0.30f, 0.52f) { st, mv ->
                    Controls.toggle(st, mv, "beacon", "Distress Beacon", panel, guard = true, blurb = "Under a guard, for obvious reasons.")
                }
                s.push(); onPanel(s, angle, 0.30f, 0.62f)
                Controls.readout(s, 0.20f, 0.085f, Materials.SCREEN)
                s.pop()
            }

            3 -> { // ----------------------------------------------- FABRICATION
                // The one everybody knows.
                at(0.00f, -0.30f) { st, mv ->
                    Controls.lever(
                        st, mv, "dematerialise", "Dematerialisation Lever", panel,
                        armLength = 0.185f, style = 3, swing = 74f * DEG,
                        blurb = "The big one. Throws her into the vortex, and brings her out of it."
                    )
                }
                at(-0.70f, -0.10f) { st, mv ->
                    Controls.lever(
                        st, mv, "zigzag", "Zig-Zag Plotter", panel,
                        armLength = 0.115f, style = 1, swing = 48f * DEG,
                        blurb = "The Heisenberg focusing device. Lays an untraceable course, and costs more to fly."
                    )
                }
                at(0.72f, 0.06f) { st, mv ->
                    Controls.rotary(st, mv, "harmonic", "Harmonic Generator", panel, 0.030f, detents = 6, blurb = "Keeps the harmonics where they ought to be.")
                }
                at(-0.62f, 0.60f) { st, mv ->
                    Controls.gauge(st, mv, "altimeter", "Time Altimeter", panel, 0.040f, blurb = "How far above or below the present she is sitting.")
                }
                at(0.20f, 0.62f) { st, mv ->
                    Controls.pushButton(st, mv, "fabricate", "Fabrication Dispenser", panel, 0.016f, Materials.BAKELITE_CREAM, Materials.INDICATOR_GREEN, blurb = "Produces small useful objects. Occasionally the right one.")
                }
                at(0.62f, 0.62f) { st, mv ->
                    Controls.pushButton(st, mv, "fab_purge", "Purge", panel, 0.013f, Materials.BAKELITE_RED, Materials.INDICATOR_RED)
                }
            }

            4 -> { // ------------------------------------------------ DIAGNOSTIC
                at(-0.50f, -0.42f) { st, mv ->
                    Controls.slider(st, mv, "damper_a", "Inertial Damper A", panel, 0.078f, blurb = "Keeps the room still while the ship is not.")
                }
                at(-0.50f, -0.10f) { st, mv ->
                    Controls.slider(st, mv, "damper_b", "Inertial Damper B", panel, 0.078f, blurb = "The second damper. They are meant to be matched.")
                }
                at(0.42f, -0.36f) { st, mv ->
                    Controls.gauge(st, mv, "coolant_a", "Coolant Pressure", panel, 0.044f, blurb = "Pressure in the primary cooling loop.")
                }
                at(0.72f, 0.16f) { st, mv ->
                    Controls.gauge(st, mv, "coolant_b", "Coolant Temperature", panel, 0.034f, Materials.BAKELITE_CREAM, blurb = "Temperature in the same loop. They disagree.")
                }
                at(-0.66f, 0.58f) { st, mv ->
                    Controls.pump(st, mv, "water", "Water Dispenser", panel, 0.086f, blurb = "It is a bicycle pump. It dispenses water. Both facts are true.")
                }
                s.push(); onPanel(s, angle, 0.12f, 0.60f)
                bunsen(s)
                s.pop()
                at(0.66f, 0.66f) { st, mv ->
                    Controls.toggle(st, mv, "diag_run", "Run Diagnostic", panel, blurb = "Runs a full diagnostic. Takes four hundred years.")
                }
            }

            else -> { // ----------------------------------------------- MECHANICAL
                at(-0.55f, -0.36f) { st, mv ->
                    Controls.lever(
                        st, mv, "door_release", "Door Release", panel,
                        armLength = 0.135f, style = 0, swing = 58f * DEG,
                        blurb = "Opens the outer doors from here, which is occasionally the whole of a plan."
                    )
                }
                at(0.28f, -0.40f) { st, mv ->
                    Controls.lever(
                        st, mv, "engine_release", "Engine Release", panel,
                        armLength = 0.140f, style = 2, sprung = true, swing = 50f * DEG,
                        blurb = "Sprung. Held down, it releases the engines; let go and it comes straight back."
                    )
                }
                at(0.70f, 0.14f) { st, mv ->
                    Controls.handWheel(st, mv, "gyro", "Gyroscopic Stabiliser", panel, 0.050f, 6, blurb = "Keeps her the right way up. Mostly.")
                }
                at(-0.68f, 0.56f) { st, mv ->
                    Controls.crank(st, mv, "lockdown", "Locking-Down Mechanism", panel, 0.046f, blurb = "The physical handbrake. Wound down, she is going nowhere.")
                }
                at(-0.16f, 0.58f) { st, mv ->
                    Controls.gauge(st, mv, "dial_a", "Artron Reserve", panel, 0.036f, blurb = "How much is left in the tank.")
                }
                at(0.22f, 0.60f) { st, mv ->
                    Controls.gauge(st, mv, "dial_b", "Vortex Depth", panel, 0.036f, Materials.BAKELITE_CREAM, blurb = "How deep into the vortex she is sitting.")
                }
                at(0.66f, 0.64f) { st, mv ->
                    Controls.toggle(st, mv, "chameleon", "Chameleon Circuit", panel, guard = true, blurb = "Broken since 1963. The switch still moves.")
                }
            }
        }
        return out
    }

    // --------------------------------------------------------- bespoke bits

    /** Brass periscope eyepiece on a swan-neck, an alternative to the scanner. */
    private fun eyepiece(s: PartSink) {
        s.push()
        s.m(Materials.BRASS_WORN).lathe(
            listOf(
                ProfilePoint(0f, 0f), ProfilePoint(0.034f, 0f, true),
                ProfilePoint(0.032f, 0.012f), ProfilePoint(0.020f, 0.020f, true), ProfilePoint(0.020f, 0.030f)
            ), 26
        )
        val path = ArrayList<Vec3>()
        for (k in 0..10) {
            val t = k / 10f
            path.add(Vec3(0f, 0.030f + t * 0.150f, -sin(t * PI * 0.62f) * 0.075f))
        }
        s.m(Materials.BRASS).tube(path, 0.0155f, 16)
        s.push().translate(0f, 0.182f, -0.062f).rotateX(-52f * DEG)
        s.m(Materials.BRASS).lathe(
            listOf(
                ProfilePoint(0.017f, -0.012f, true), ProfilePoint(0.026f, -0.004f),
                ProfilePoint(0.028f, 0.010f, true), ProfilePoint(0.024f, 0.014f)
            ), 24
        )
        s.push().translate(0f, 0.012f, 0f)
        s.m(Materials.GLASS_SMOKED).disc(0.024f, 0f, 24, true)
        s.pop()
        s.push().translate(0f, -0.013f, 0f)
        s.m(Materials.RUBBER).lathe(
            listOf(ProfilePoint(0.017f, 0f, true), ProfilePoint(0.023f, 0.006f), ProfilePoint(0.021f, 0.012f)), 22
        )
        s.pop()
        s.pop()
        s.pop()
    }

    /** The analogue telephone on the communications panel. */
    private fun telephone(s: PartSink) {
        s.push()
        // Cradle.
        s.m(Materials.BAKELITE_BLACK).plate(0.115f, 0.062f, 0.014f, 0.008f, 3)
        for (sx in intArrayOf(-1, 1)) {
            s.push().translate(sx * 0.038f, 0.012f, 0f)
            s.m(Materials.BAKELITE_BLACK).roundedBox(0.020f, 0.011f, 0.040f, 0.004f, 2)
            s.pop()
        }
        // Handset lying in it.
        s.push().translate(0f, 0.026f, 0f)
        s.m(Materials.BAKELITE_BLACK).roundedBox(0.056f, 0.017f, 0.020f, 0.007f, 3)
        for (sx in intArrayOf(-1, 1)) {
            s.push().translate(sx * 0.043f, -0.004f, 0f)
            s.m(Materials.BAKELITE_BLACK).lathe(
                listOf(
                    ProfilePoint(0f, -0.012f), ProfilePoint(0.019f, -0.010f, true),
                    ProfilePoint(0.021f, 0.002f), ProfilePoint(0.017f, 0.011f), ProfilePoint(0f, 0.013f)
                ), 20
            )
            s.pop()
        }
        s.pop()
        // Coiled cord.
        val cord = ArrayList<Vec3>()
        for (k in 0..44) {
            val t = k / 44f
            val a = t * TAU * 5f
            cord.add(Vec3(0.056f + cos(a) * 0.009f, 0.014f + sin(a) * 0.009f + t * 0.002f, -0.030f - t * 0.055f))
        }
        s.m(Materials.BAKELITE_BLACK).tube(cord, 0.0032f, 7)
        s.pop()
    }

    /** A small bunsen burner. It is on the diagnostic panel and always has been. */
    private fun bunsen(s: PartSink) {
        s.push()
        s.m(Materials.IRON_CAST).lathe(
            listOf(
                ProfilePoint(0f, 0f), ProfilePoint(0.030f, 0f, true),
                ProfilePoint(0.028f, 0.008f), ProfilePoint(0.010f, 0.014f, true), ProfilePoint(0.009f, 0.020f)
            ), 24
        )
        s.m(Materials.BRASS_WORN).lathe(
            listOf(
                ProfilePoint(0.0090f, 0.020f, true), ProfilePoint(0.0090f, 0.088f),
                ProfilePoint(0.0105f, 0.092f, true), ProfilePoint(0.0080f, 0.096f)
            ), 22
        )
        s.push().translate(0f, 0.098f, 0f)
        s.m(Materials.INDICATOR_BLUE).lathe(
            listOf(ProfilePoint(0.0062f, 0f, true), ProfilePoint(0.0075f, 0.012f), ProfilePoint(0.0030f, 0.034f), ProfilePoint(0f, 0.046f)),
            16
        )
        s.pop()
        s.pop()
    }

    // --------------------------------------------------------------- rotor

    /**
     * The time rotor.
     *
     * Glass column, brass bells top and bottom, and an internal assembly that
     * rises and falls in flight. It is also the key light of the entire room,
     * so the emissive core is deliberately bright.
     */
    private fun rotor(s: PartSink, moving: PartSink): Float {
        val h = ROTOR_TOP_Y - ROTOR_BASE_Y

        // Lower bell.
        s.push().translate(0f, ROTOR_BASE_Y, 0f)
        s.m(Materials.BRASS).lathe(
            listOf(
                ProfilePoint(0.44f, -0.30f, true), ProfilePoint(0.42f, -0.24f),
                ProfilePoint(0.33f, -0.13f), ProfilePoint(0.285f, -0.045f, true),
                ProfilePoint(0.280f, 0.010f), ProfilePoint(0.262f, 0.030f, true),
                ProfilePoint(0.262f, 0.058f)
            ), 56
        )
        // Ring of small lamps around the base.
        for (i in 0 until 16) {
            val a = i / 16f * TAU
            s.push().translate(cos(a) * 0.318f, -0.086f, sin(a) * 0.318f)
            s.m(if (i % 2 == 0) Materials.INDICATOR_AMBER else Materials.INDICATOR_BLUE).sphere(0.0135f, 8, 12)
            s.pop()
        }
        s.pop()

        // Upper bell.
        s.push().translate(0f, ROTOR_TOP_Y, 0f)
        s.m(Materials.BRASS).lathe(
            listOf(
                ProfilePoint(0.262f, -0.055f), ProfilePoint(0.262f, -0.020f, true),
                ProfilePoint(0.290f, 0.005f), ProfilePoint(0.360f, 0.090f, true),
                ProfilePoint(0.395f, 0.140f), ProfilePoint(0.400f, 0.210f, true)
            ), 56
        )
        s.pop()

        // Six brass tie-rods running the height of the column.
        for (i in 0 until 6) {
            val a = i / 6f * TAU + 15f * DEG
            s.push().translate(cos(a) * 0.256f, ROTOR_BASE_Y + h * 0.5f, sin(a) * 0.256f)
            s.m(Materials.BRASS_WORN).cylinder(0.0125f, h * 0.98f, 12)
            s.pop()
        }
        // Collars at three heights.
        for (t in floatArrayOf(0.22f, 0.5f, 0.78f)) {
            s.push().translate(0f, ROTOR_BASE_Y + h * t, 0f).rotateX(PI * 0.5f)
            s.m(Materials.BRASS).torus(0.268f, 0.0165f, 48, 10)
            s.pop()
        }

        // The glass column, drawn last of the statics so it sorts sensibly.
        s.push().translate(0f, ROTOR_BASE_Y + h * 0.5f, 0f)
        s.m(Materials.GLASS).lathe(
            listOf(ProfilePoint(ROTOR_RADIUS, -h * 0.5f, true), ProfilePoint(ROTOR_RADIUS, h * 0.5f, true)), 56
        )
        s.pop()

        // --- moving internal assembly
        val travel = h * 0.30f
        moving.push()
        moving.translate(0f, ROTOR_BASE_Y + h * 0.30f, 0f)
        // Central glowing core.
        moving.m(Materials.ROTOR_GLOW).lathe(
            listOf(
                ProfilePoint(0.052f, -h * 0.22f, true), ProfilePoint(0.062f, -h * 0.16f),
                ProfilePoint(0.062f, h * 0.16f), ProfilePoint(0.052f, h * 0.22f, true)
            ), 28
        )
        // Stacked brass platters.
        for (k in -2..2) {
            moving.push().translate(0f, k * h * 0.075f, 0f)
            moving.m(Materials.BRASS).lathe(
                listOf(
                    ProfilePoint(0.062f, -0.012f, true), ProfilePoint(0.150f, -0.010f),
                    ProfilePoint(0.158f, 0f, true), ProfilePoint(0.150f, 0.010f),
                    ProfilePoint(0.062f, 0.012f, true)
                ), 40
            )
            moving.pop()
        }
        // Three glass tubes orbiting the core.
        for (i in 0 until 3) {
            val a = i / 3f * TAU
            moving.push().translate(cos(a) * 0.115f, 0f, sin(a) * 0.115f)
            moving.m(Materials.GLASS_SMOKED).cylinder(0.026f, h * 0.42f, 16)
            moving.push().translate(0f, 0f, 0f)
            moving.m(Materials.ROTOR_GLOW).cylinder(0.014f, h * 0.40f, 12)
            moving.pop()
            moving.pop()
        }
        moving.pop()

        return travel
    }
}
