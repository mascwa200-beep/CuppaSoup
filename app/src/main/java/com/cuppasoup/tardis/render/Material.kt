package com.cuppasoup.tardis.render

import com.cuppasoup.tardis.math.Vec3

/**
 * A metallic/roughness PBR material.
 *
 * There are no texture files anywhere in this project; [pattern] selects a
 * procedural surface synthesised at load time — the brush direction on steel,
 * the grain of oak, the tarnish in the recesses of brass. The base parameters
 * here are the physically meaningful ones, and the pattern perturbs them.
 */
class Material(
    val name: String,
    /** Linear-space base colour. Metals put their tint here; dielectrics stay near their real albedo. */
    val albedo: Vec3,
    val metallic: Float,
    val roughness: Float,
    /** Dielectric reflectance at normal incidence, as a 0..1 remap of F0 (0.5 => 4%). */
    val reflectance: Float = 0.5f,
    /** Linear emissive radiance, in the same units as scene lighting. */
    val emissive: Vec3 = Vec3(0f, 0f, 0f),
    val pattern: Pattern = Pattern.PLAIN,
    /** How strongly the procedural normal map perturbs the surface. */
    val normalStrength: Float = 1f,
    /** UV repeat for the procedural pattern. */
    val tiling: Float = 1f,
    val alpha: Float = 1f,
    val transmission: Float = 0f,
    /** Clear coat over the base layer — lacquered wood, painted metal, enamel. */
    val clearCoat: Float = 0f,
    val clearCoatRoughness: Float = 0.06f,
    /** Anisotropic highlight stretch, for brushed and turned metal. */
    val anisotropy: Float = 0f
) {
    val isTransparent: Boolean get() = alpha < 0.999f || transmission > 0.001f
    val isEmissive: Boolean get() = emissive.x > 0f || emissive.y > 0f || emissive.z > 0f

    enum class Pattern {
        PLAIN,
        BRUSHED,        // linear brush marks, anisotropic
        MACHINED,       // concentric turning marks, for lathe-cut faces
        KNURLED,        // diamond knurl, for grip surfaces on knobs
        CAST,           // fine pitted casting texture
        HAMMERED,       // beaten metal dimples
        OAK,            // open-grain hardwood
        LEATHER,
        BAKELITE,       // slightly mottled phenolic resin
        RUBBER,
        GLASS,
        CERAMIC,
        PAINT_WORN,     // paint with wear breaking through on edges
        CORAL,          // organic, grown, irregular
        ROUNDEL,        // the ship's wall panels
        GRATING,        // perforated deck plate
        VERDIGRIS       // aged copper with green in the recesses
    }

    fun withEmissive(e: Vec3): Material = Material(
        name, albedo, metallic, roughness, reflectance, e, pattern,
        normalStrength, tiling, alpha, transmission, clearCoat, clearCoatRoughness, anisotropy
    )
}

/**
 * The material palette for the whole ship.
 *
 * Kept in one place because coherence is what makes a set look built rather
 * than assembled: the brass on the console is the same brass as the door
 * furniture, and every roughness value here was chosen relative to the others
 * rather than in isolation.
 */
object Materials {

    private fun rgb(r: Int, g: Int, b: Int): Vec3 {
        // sRGB -> linear. Getting this wrong is the single most common reason
        // a PBR scene looks like plastic.
        fun c(v: Int): Float {
            val s = v / 255f
            return if (s <= 0.04045f) s / 12.92f else Math.pow(((s + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
        }
        return Vec3(c(r), c(g), c(b))
    }

    // ------------------------------------------------------------- metals

    val BRASS = Material(
        "brass", rgb(215, 172, 90), 1f, 0.30f,
        pattern = Material.Pattern.MACHINED, tiling = 8f, anisotropy = 0.4f
    )
    val BRASS_WORN = Material(
        "brass_worn", rgb(186, 148, 82), 1f, 0.44f,
        pattern = Material.Pattern.VERDIGRIS, tiling = 5f, normalStrength = 1.3f
    )
    val COPPER = Material("copper", rgb(200, 117, 79), 1f, 0.35f, pattern = Material.Pattern.HAMMERED, tiling = 6f)
    val STEEL = Material(
        "steel", rgb(178, 180, 184), 1f, 0.28f,
        pattern = Material.Pattern.BRUSHED, tiling = 10f, anisotropy = 0.7f
    )
    val STEEL_DARK = Material("steel_dark", rgb(96, 100, 106), 1f, 0.42f, pattern = Material.Pattern.BRUSHED, tiling = 8f)
    val IRON_CAST = Material("iron_cast", rgb(74, 74, 78), 1f, 0.70f, pattern = Material.Pattern.CAST, tiling = 6f)
    val CHROME = Material("chrome", rgb(232, 234, 238), 1f, 0.07f)
    val GOLD_TRIM = Material("gold_trim", rgb(236, 196, 118), 1f, 0.20f, pattern = Material.Pattern.MACHINED, tiling = 12f)
    val ALUMINIUM = Material("aluminium", rgb(198, 200, 205), 1f, 0.34f, pattern = Material.Pattern.BRUSHED, tiling = 12f)

    // -------------------------------------------------------- dielectrics

    val OAK = Material(
        "oak", rgb(112, 76, 44), 0f, 0.52f,
        pattern = Material.Pattern.OAK, tiling = 3f, clearCoat = 0.5f, clearCoatRoughness = 0.10f
    )
    val OAK_DARK = Material(
        "oak_dark", rgb(64, 41, 24), 0f, 0.48f,
        pattern = Material.Pattern.OAK, tiling = 3f, clearCoat = 0.6f, clearCoatRoughness = 0.08f
    )
    val BAKELITE_BLACK = Material("bakelite_black", rgb(26, 25, 26), 0f, 0.46f, pattern = Material.Pattern.BAKELITE, tiling = 6f)
    val BAKELITE_RED = Material("bakelite_red", rgb(122, 26, 22), 0f, 0.38f, pattern = Material.Pattern.BAKELITE, tiling = 6f)
    val BAKELITE_CREAM = Material("bakelite_cream", rgb(206, 190, 158), 0f, 0.40f, pattern = Material.Pattern.BAKELITE, tiling = 6f)
    val RUBBER = Material("rubber", rgb(30, 30, 32), 0f, 0.82f, pattern = Material.Pattern.RUBBER, tiling = 9f)
    val LEATHER = Material("leather", rgb(72, 46, 32), 0f, 0.58f, pattern = Material.Pattern.LEATHER, tiling = 5f)
    val CERAMIC = Material("ceramic", rgb(224, 220, 210), 0f, 0.18f, pattern = Material.Pattern.CERAMIC, tiling = 4f)

    val GLASS = Material(
        "glass", rgb(226, 236, 240), 0f, 0.03f,
        alpha = 0.16f, transmission = 0.9f, pattern = Material.Pattern.GLASS
    )
    val GLASS_SMOKED = Material(
        "glass_smoked", rgb(96, 108, 116), 0f, 0.08f,
        alpha = 0.42f, transmission = 0.6f, pattern = Material.Pattern.GLASS
    )

    /**
     * The 2010 box. A deeper cobalt than the 2005 one, and gloss rather than
     * flat — the clear coat is what makes it read as painted timber under a
     * hard sun instead of coloured plastic.
     */
    val PAINT_BLUE = Material(
        // Semi-gloss, not lacquer. Large flat panels under a hard sun turn any
        // strong clear coat into a mirror, and painted timber is not a mirror.
        "paint_blue", rgb(24, 62, 116), 0f, 0.52f,
        pattern = Material.Pattern.PAINT_WORN, tiling = 5f,
        clearCoat = 0.18f, clearCoatRoughness = 0.38f, normalStrength = 0.85f
    )
    val PAINT_CREAM = Material("paint_cream", rgb(224, 214, 186), 0f, 0.38f, pattern = Material.Pattern.PAINT_WORN, tiling = 4f)

    /** Window frames and glazing bars — white, and worn where hands and weather reach. */
    val PAINT_WHITE_TRIM = Material(
        "paint_white", rgb(232, 230, 224), 0f, 0.36f,
        pattern = Material.Pattern.PAINT_WORN, tiling = 7f,
        clearCoat = 0.5f, clearCoatRoughness = 0.16f, normalStrength = 0.8f
    )

    /** The sign ground. Black, and matte so the white lettering carries. */
    val SIGN_BLACK = Material(
        "sign_black", rgb(16, 16, 18), 0f, 0.52f,
        pattern = Material.Pattern.PAINT_WORN, tiling = 6f, normalStrength = 0.5f
    )

    /** Sign lettering: white, lit from behind by the fascia lamps. */
    val SIGN_WHITE = Material(
        "sign_white", rgb(242, 240, 232), 0f, 0.42f,
        emissive = Vec3(0.55f, 0.52f, 0.44f), pattern = Material.Pattern.PAINT_WORN, tiling = 8f
    )

    /**
     * Window glazing.
     *
     * Frosted and faintly lit from within, because the box is never dark
     * inside — that glow through the windows is half of why it reads as
     * occupied rather than as a prop standing in a field.
     */
    val WINDOW_FROSTED = Material(
        "window_frosted", rgb(206, 214, 218), 0f, 0.44f,
        emissive = Vec3(0.50f, 0.56f, 0.62f), pattern = Material.Pattern.CERAMIC, tiling = 5f
    )

    // ------------------------------------------------------------- the ship

    val CORAL_STRUT = Material("coral", rgb(96, 74, 52), 0f, 0.62f, pattern = Material.Pattern.CORAL, tiling = 1.0f, normalStrength = 0.9f)
    val ROUNDEL_WALL = Material("roundel", rgb(88, 74, 58), 0f, 0.46f, pattern = Material.Pattern.ROUNDEL, tiling = 1f, normalStrength = 1.2f)
    val DECK_GRATING = Material("grating", rgb(78, 74, 70), 1f, 0.58f, pattern = Material.Pattern.GRATING, tiling = 6f, normalStrength = 1.5f)

    // -------------------------------------------------------- the Doctor

    /** The coat. Heavy wool, and the biggest single shape on the figure. */
    val TWEED = Material(
        "tweed", rgb(74, 62, 52), 0f, 0.78f,
        pattern = Material.Pattern.LEATHER, tiling = 26f, normalStrength = 0.55f
    )
    val CLOTH_DARK = Material(
        "cloth_dark", rgb(48, 44, 46), 0f, 0.82f,
        pattern = Material.Pattern.LEATHER, tiling = 30f, normalStrength = 0.4f
    )
    val SHIRT = Material(
        "shirt", rgb(196, 190, 178), 0f, 0.68f,
        pattern = Material.Pattern.LEATHER, tiling = 34f, normalStrength = 0.3f
    )
    val BOOT = Material("boot", rgb(38, 28, 24), 0f, 0.46f, pattern = Material.Pattern.LEATHER, tiling = 12f)
    /** Skin. Kept matte — a glossy face is the fastest way to look like plastic. */
    val SKIN = Material("skin", rgb(198, 152, 126), 0f, 0.62f, pattern = Material.Pattern.CERAMIC, tiling = 22f)
    val HAIR = Material("hair", rgb(52, 38, 30), 0f, 0.58f, pattern = Material.Pattern.BRUSHED, tiling = 30f)

    // ---------------------------------------------------------- emissives

    /** The rotor. Cyan-white, and bright enough to be the key light of the room. */
    val ROTOR_GLOW = Material(
        "rotor_glow", rgb(180, 226, 246), 0f, 0.10f,
        emissive = Vec3(1.5f, 3.4f, 4.4f), alpha = 0.55f, transmission = 0.7f
    )
    val INDICATOR_AMBER = Material("ind_amber", rgb(255, 176, 64), 0f, 0.22f, emissive = Vec3(3.2f, 1.3f, 0.25f))
    val INDICATOR_GREEN = Material("ind_green", rgb(120, 255, 140), 0f, 0.22f, emissive = Vec3(0.6f, 3.0f, 0.9f))
    val INDICATOR_RED = Material("ind_red", rgb(255, 84, 64), 0f, 0.22f, emissive = Vec3(3.4f, 0.5f, 0.3f))
    val INDICATOR_BLUE = Material("ind_blue", rgb(120, 190, 255), 0f, 0.22f, emissive = Vec3(0.5f, 1.7f, 3.4f))
    val PANEL_BACKLIGHT = Material("panel_backlight", rgb(240, 232, 208), 0f, 0.30f, emissive = Vec3(0.62f, 0.53f, 0.40f))

    /** Under the glass gantry — bright enough to read, dim enough to keep detail. */
    val FLOOR_GLOW = Material("floor_glow", rgb(96, 104, 112), 0f, 0.55f, emissive = Vec3(0.16f, 0.19f, 0.24f))
    val SCREEN = Material("screen", rgb(40, 60, 70), 0f, 0.14f, emissive = Vec3(0.5f, 1.6f, 1.9f))

    // ------------------------------------------------------------ the box

    /** The lit "POLICE PUBLIC CALL BOX" fascia — warm, and dimmer than it looks in photographs. */
    val SIGN_LIT = Material(
        "sign_lit", rgb(238, 231, 208), 0f, 0.34f,
        emissive = Vec3(1.05f, 0.94f, 0.72f), pattern = Material.Pattern.PAINT_WORN, tiling = 3f
    )

    /** The roof lamp. The one thing on the box that has to carry across a landscape. */
    val LAMP_GLOW = Material(
        "lamp_glow", rgb(255, 244, 222), 0f, 0.08f,
        emissive = Vec3(5.4f, 4.8f, 3.8f), alpha = 0.62f, transmission = 0.7f
    )

    /** Ground at the destination — dry, dusty, and not competing with the box. */
    val GROUND = Material(
        "ground", rgb(104, 92, 74), 0f, 0.92f,
        pattern = Material.Pattern.CAST, tiling = 240f, normalStrength = 0.55f
    )

    /**
     * Sky bands.
     *
     * The dome is split into latitude bands, each its own material, because a
     * flat emissive dome reads as a painted wall. Interpolating a handful of
     * bands costs nothing and gives a real horizon-to-zenith falloff without
     * touching the shader.
     */
    fun skyBand(t: Float): Material {
        // Scaled to sit a few times above a sunlit surface, not ten times: the
        // sky should read as bright, and the ground under it should still read.
        val horizon = Vec3(0.82f, 0.90f, 1.06f)
        val zenith = Vec3(0.10f, 0.22f, 0.62f)
        val e = Vec3(
            horizon.x + (zenith.x - horizon.x) * t,
            horizon.y + (zenith.y - horizon.y) * t,
            horizon.z + (zenith.z - horizon.z) * t
        )
        return Material("sky_$t", Vec3(0f, 0f, 0f), 0f, 1f, reflectance = 0f, emissive = e)
    }

    val ALL: List<Material> = listOf(
        BRASS, BRASS_WORN, COPPER, STEEL, STEEL_DARK, IRON_CAST, CHROME, GOLD_TRIM, ALUMINIUM,
        OAK, OAK_DARK, BAKELITE_BLACK, BAKELITE_RED, BAKELITE_CREAM, RUBBER, LEATHER, CERAMIC,
        GLASS, GLASS_SMOKED, PAINT_BLUE, PAINT_CREAM,
        CORAL_STRUT, ROUNDEL_WALL, DECK_GRATING,
        ROTOR_GLOW, INDICATOR_AMBER, INDICATOR_GREEN, INDICATOR_RED, INDICATOR_BLUE,
        PANEL_BACKLIGHT, FLOOR_GLOW, SCREEN
    )
}
