package com.cuppasoup.tardis.world

/**
 * Biomes carry their own palette. The renderer never hard-codes a colour for a
 * place — it asks the biome, then lets the era and the local star shift it.
 * That is what lets a thousand worlds look like a thousand worlds.
 */
enum class Biome(
    val label: String,
    val groundA: Int,
    val groundB: Int,
    val rock: Int,
    val veg: Int,
    val accent: Int,
    val skyTop: Int,
    val skyLow: Int,
    val liquid: Int,
    val indoors: Boolean = false,
    val treeDensity: Float = 0.08f,
    val rockDensity: Float = 0.05f,
    val roughness: Float = 0.5f
) {
    GRASSLAND("Grassland", 0xFF5C6E45.toInt(), 0xFF6E7F52.toInt(), 0xFF7A756A.toInt(), 0xFF44582F.toInt(), 0xFF8E9668.toInt(), 0xFF4C6D8C.toInt(), 0xFF9CB0BE.toInt(), 0xFF3F5A6B.toInt(), treeDensity = 0.06f, roughness = 0.35f),
    MEADOW("Wildflower Meadow", 0xFF6B7A4A.toInt(), 0xFF7C8B55.toInt(), 0xFF837E70.toInt(), 0xFF4E6236.toInt(), 0xFFB08C58.toInt(), 0xFF5578A0.toInt(), 0xFFB6C6CE.toInt(), 0xFF3F5A6B.toInt(), treeDensity = 0.04f, roughness = 0.25f),
    FOREST("Deep Forest", 0xFF3E4E32.toInt(), 0xFF48593A.toInt(), 0xFF6C6A5F.toInt(), 0xFF2C3B22.toInt(), 0xFF5E6B3E.toInt(), 0xFF3E5A73.toInt(), 0xFF83969E.toInt(), 0xFF354C57.toInt(), treeDensity = 0.34f, roughness = 0.45f),
    JUNGLE("Jungle", 0xFF33482C.toInt(), 0xFF3C5432.toInt(), 0xFF5F6355.toInt(), 0xFF23361D.toInt(), 0xFF6E8438.toInt(), 0xFF4E7266.toInt(), 0xFF9FB59C.toInt(), 0xFF2F4C42.toInt(), treeDensity = 0.42f, roughness = 0.5f),
    DESERT("Desert", 0xFF9C8558.toInt(), 0xFFAD9564.toInt(), 0xFF8A7A5E.toInt(), 0xFF6E6B42.toInt(), 0xFFC4AC77.toInt(), 0xFF6E86A0.toInt(), 0xFFD3C6A8.toInt(), 0xFF5F7A78.toInt(), treeDensity = 0.01f, rockDensity = 0.07f, roughness = 0.55f),
    SALT_FLATS("Salt Flats", 0xFFB6B4A6.toInt(), 0xFFC3C1B2.toInt(), 0xFF9A9A90.toInt(), 0xFF8E9280.toInt(), 0xFFDCDACB.toInt(), 0xFF7E93A8.toInt(), 0xFFDCDDD6.toInt(), 0xFF7F9296.toInt(), treeDensity = 0.002f, roughness = 0.1f),
    ASHLAND("Ashland", 0xFF4A4644.toInt(), 0xFF55504D.toInt(), 0xFF3B3836.toInt(), 0xFF4C4438.toInt(), 0xFF6B5F52.toInt(), 0xFF5A4B48.toInt(), 0xFF8D7B72.toInt(), 0xFF453C38.toInt(), treeDensity = 0.02f, rockDensity = 0.09f, roughness = 0.6f),
    VOLCANIC("Volcanic", 0xFF3A3230.toInt(), 0xFF443A36.toInt(), 0xFF2E2624.toInt(), 0xFF52362A.toInt(), 0xFFB4522A.toInt(), 0xFF4A2E2C.toInt(), 0xFF8E5340.toInt(), 0xFFB4491E.toInt(), rockDensity = 0.12f, roughness = 0.8f),
    TUNDRA("Tundra", 0xFF6E7268.toInt(), 0xFF7A7E72.toInt(), 0xFF767A78.toInt(), 0xFF56604E.toInt(), 0xFF9AA096.toInt(), 0xFF63809A.toInt(), 0xFFB4C4CC.toInt(), 0xFF52707E.toInt(), treeDensity = 0.03f, roughness = 0.4f),
    ICE("Ice Waste", 0xFFA9BCC6.toInt(), 0xFFB8C9D2.toInt(), 0xFF8FA3B0.toInt(), 0xFF7E96A2.toInt(), 0xFFD6E4EC.toInt(), 0xFF6E8CA8.toInt(), 0xFFCBDCE6.toInt(), 0xFF6D93A6.toInt(), treeDensity = 0.004f, rockDensity = 0.05f, roughness = 0.45f),
    SWAMP("Mire", 0xFF44503A.toInt(), 0xFF4C5A40.toInt(), 0xFF5C5B4E.toInt(), 0xFF35452C.toInt(), 0xFF6A6A42.toInt(), 0xFF556553.toInt(), 0xFF98A493.toInt(), 0xFF3B4A3C.toInt(), treeDensity = 0.22f, roughness = 0.3f),
    SHALLOWS("Tidal Shallows", 0xFF6E7C74.toInt(), 0xFF7B8A80.toInt(), 0xFF77807E.toInt(), 0xFF546254.toInt(), 0xFF9BA8A0.toInt(), 0xFF5A7E96.toInt(), 0xFFAEC4CC.toInt(), 0xFF3E6472.toInt(), treeDensity = 0.02f, roughness = 0.2f),
    CRYSTAL("Crystal Fields", 0xFF56546A.toInt(), 0xFF615E78.toInt(), 0xFF6E6A88.toInt(), 0xFF4A5A78.toInt(), 0xFF9E8ED4.toInt(), 0xFF3E3A62.toInt(), 0xFF8C82B8.toInt(), 0xFF4A5C90.toInt(), rockDensity = 0.16f, roughness = 0.7f),
    FUNGAL("Fungal Forest", 0xFF4E4252.toInt(), 0xFF584B5C.toInt(), 0xFF5E5560.toInt(), 0xFF6A3E5E.toInt(), 0xFFAE6E86.toInt(), 0xFF3C3448.toInt(), 0xFF7E6A84.toInt(), 0xFF4A3E58.toInt(), treeDensity = 0.30f, roughness = 0.5f),
    MOONSCAPE("Airless Regolith", 0xFF636058.toInt(), 0xFF6E6B63.toInt(), 0xFF56534C.toInt(), 0xFF5A574F.toInt(), 0xFF87837A.toInt(), 0xFF090B14.toInt(), 0xFF1A1E2C.toInt(), 0xFF3A3A3A.toInt(), treeDensity = 0f, rockDensity = 0.1f, roughness = 0.6f),
    TOXIC("Toxic Flats", 0xFF5E6440.toInt(), 0xFF6A7048.toInt(), 0xFF5A5A46.toInt(), 0xFF4E5A2E.toInt(), 0xFF97B24A.toInt(), 0xFF5C6438.toInt(), 0xFFA8B67A.toInt(), 0xFF6E8434.toInt(), treeDensity = 0.03f, roughness = 0.45f),
    BONEFIELD("Bonefield", 0xFF7E7462.toInt(), 0xFF8A806D.toInt(), 0xFF9C9484.toInt(), 0xFF6A6450.toInt(), 0xFFC0B8A4.toInt(), 0xFF6A5E56.toInt(), 0xFFAEA294.toInt(), 0xFF5E5A4E.toInt(), rockDensity = 0.14f, roughness = 0.5f),
    GLASS("Vitrified Plain", 0xFF5A6068.toInt(), 0xFF666C74.toInt(), 0xFF7A8088.toInt(), 0xFF565C64.toInt(), 0xFF9EB0BE.toInt(), 0xFF44505E.toInt(), 0xFF8496A4.toInt(), 0xFF566878.toInt(), treeDensity = 0.005f, roughness = 0.25f),
    CLOUD_SEA("Cloud Deck", 0xFF8E96A6.toInt(), 0xFF9AA2B0.toInt(), 0xFF7C8494.toInt(), 0xFF808898.toInt(), 0xFFBEC6D4.toInt(), 0xFF6E86AC.toInt(), 0xFFC6D2E0.toInt(), 0xFF8C9AB0.toInt(), treeDensity = 0f, roughness = 0.15f),
    CORAL("Dry Coral", 0xFF8A6A5E.toInt(), 0xFF977668.toInt(), 0xFFA07E6E.toInt(), 0xFF7E5A50.toInt(), 0xFFC08C74.toInt(), 0xFF6E7E92.toInt(), 0xFFC0B2A6.toInt(), 0xFF64808C.toInt(), treeDensity = 0.18f, roughness = 0.55f),
    NEON_CITY("Neon Sprawl", 0xFF3A3C48.toInt(), 0xFF44464F.toInt(), 0xFF52545E.toInt(), 0xFF3A4A44.toInt(), 0xFF48C0D0.toInt(), 0xFF1C2030.toInt(), 0xFF3E4A66.toInt(), 0xFF2E4450.toInt(), treeDensity = 0.02f, roughness = 0.1f),
    METAL_CITY("Industrial City", 0xFF54524E.toInt(), 0xFF5E5C58.toInt(), 0xFF6A6864.toInt(), 0xFF48503E.toInt(), 0xFF8E7A56.toInt(), 0xFF4E5460.toInt(), 0xFF8A8E96.toInt(), 0xFF454E52.toInt(), treeDensity = 0.015f, roughness = 0.12f),
    VICTORIAN("Victorian Street", 0xFF4E4842.toInt(), 0xFF585048.toInt(), 0xFF6A6258.toInt(), 0xFF3E4A34.toInt(), 0xFF8A6E44.toInt(), 0xFF474C56.toInt(), 0xFF8E8A82.toInt(), 0xFF3E4642.toInt(), treeDensity = 0.02f, roughness = 0.1f),
    MEDIEVAL("Medieval Town", 0xFF5E5646.toInt(), 0xFF6A6250.toInt(), 0xFF78705E.toInt(), 0xFF445230.toInt(), 0xFF8E7448.toInt(), 0xFF4E6A88.toInt(), 0xFF9CACB4.toInt(), 0xFF44544E.toInt(), treeDensity = 0.05f, roughness = 0.2f),
    ROMAN("Classical City", 0xFF8A8272.toInt(), 0xFF968E7E.toInt(), 0xFFA69E8C.toInt(), 0xFF56603A.toInt(), 0xFFB8AE96.toInt(), 0xFF5A80A4.toInt(), 0xFFB8C6C8.toInt(), 0xFF52706E.toInt(), treeDensity = 0.04f, roughness = 0.15f),
    PREHISTORIC("Primordial", 0xFF4E5238.toInt(), 0xFF5A5E40.toInt(), 0xFF6E6A54.toInt(), 0xFF3A4A26.toInt(), 0xFF7E6A3E.toInt(), 0xFF7A6A5E.toInt(), 0xFFB09680.toInt(), 0xFF44544A.toInt(), treeDensity = 0.26f, roughness = 0.6f),
    RUINS("Ruins", 0xFF5E5A50.toInt(), 0xFF6A665C.toInt(), 0xFF7A766A.toInt(), 0xFF4A5238.toInt(), 0xFF8E8878.toInt(), 0xFF5A6068.toInt(), 0xFF9CA0A4.toInt(), 0xFF4A5250.toInt(), treeDensity = 0.09f, rockDensity = 0.12f, roughness = 0.5f),
    CAVERN("Cavern", 0xFF3E3A38.toInt(), 0xFF46423F.toInt(), 0xFF524C48.toInt(), 0xFF3A4438.toInt(), 0xFF6E6252.toInt(), 0xFF14161A.toInt(), 0xFF2A2C32.toInt(), 0xFF303C42.toInt(), indoors = true, rockDensity = 0.2f, roughness = 0.7f),
    STATION("Station Deck", 0xFF4A4E54.toInt(), 0xFF54585E.toInt(), 0xFF62666C.toInt(), 0xFF3E4A46.toInt(), 0xFF8A8E5E.toInt(), 0xFF0C0E16.toInt(), 0xFF1E2230.toInt(), 0xFF3A4650.toInt(), indoors = true, treeDensity = 0.01f, roughness = 0.05f),
    SHIP("Ship Interior", 0xFF44464C.toInt(), 0xFF4C4E54.toInt(), 0xFF5A5C62.toInt(), 0xFF3A443E.toInt(), 0xFF7E6E4A.toInt(), 0xFF0A0C12.toInt(), 0xFF1A1E28.toInt(), 0xFF36424C.toInt(), indoors = true, treeDensity = 0.005f, roughness = 0.05f),
    LIBRARY("Library Stacks", 0xFF5A4E42.toInt(), 0xFF645848.toInt(), 0xFF6E6252.toInt(), 0xFF4A4438.toInt(), 0xFF9E8656.toInt(), 0xFF1E1C1A.toInt(), 0xFF3A342E.toInt(), 0xFF44403A.toInt(), indoors = true, treeDensity = 0f, roughness = 0.05f),
    GARDEN("Formal Garden", 0xFF54683E.toInt(), 0xFF5E7446.toInt(), 0xFF7E7A6E.toInt(), 0xFF3E5230.toInt(), 0xFF9A9464.toInt(), 0xFF52789C.toInt(), 0xFFAEC0C8.toInt(), 0xFF44646E.toInt(), treeDensity = 0.16f, roughness = 0.15f),
    WASTELAND("Wasteland", 0xFF6A6252.toInt(), 0xFF746C5C.toInt(), 0xFF66605A.toInt(), 0xFF56543E.toInt(), 0xFF8E8268.toInt(), 0xFF706254.toInt(), 0xFFA89684.toInt(), 0xFF4E504A.toInt(), treeDensity = 0.02f, rockDensity = 0.1f, roughness = 0.55f),
    VORTEX_SHORE("Vortex Shore", 0xFF3E3654.toInt(), 0xFF463C5E.toInt(), 0xFF564A70.toInt(), 0xFF3A3A64.toInt(), 0xFF7E6ED0.toInt(), 0xFF241E3E.toInt(), 0xFF5A4E92.toInt(), 0xFF463A82.toInt(), rockDensity = 0.08f, roughness = 0.65f),
    MIRROR("Mirror World", 0xFF5A6266.toInt(), 0xFF646C70.toInt(), 0xFF74797E.toInt(), 0xFF4E5A5E.toInt(), 0xFFA8B4BA.toInt(), 0xFF2A3238.toInt(), 0xFF6E7A82.toInt(), 0xFF56666E.toInt(), roughness = 0.3f),
    GAS_PLATFORM("Gas Giant Platform", 0xFF6A5E56.toInt(), 0xFF746860.toInt(), 0xFF605850.toInt(), 0xFF565048.toInt(), 0xFFB08A54.toInt(), 0xFF7E5E3E.toInt(), 0xFFCCA070.toInt(), 0xFF8A6A48.toInt(), treeDensity = 0f, roughness = 0.08f);

    companion object {
        fun byName(n: String): Biome = entries.firstOrNull { it.name == n } ?: GRASSLAND
    }
}

enum class PlaceKind(val label: String) {
    PLANET("Planet"),
    MOON("Moon"),
    STATION("Space Station"),
    SHIP("Vessel"),
    CITY("City"),
    HISTORIC("Historic Site"),
    ASTEROID("Asteroid"),
    ANOMALY("Anomaly"),
    POCKET("Pocket Universe"),
    COLONY("Colony"),
    RUIN("Ruin"),
    WILDS("Wilderness")
}

/**
 * One place you can point the TARDIS at.
 *
 * [fromYear]/[toYear] bound when the place meaningfully exists — land outside
 * that window and you still arrive, but you get the empty version: bare rock
 * before the colony, cold ash after it. That is deliberate. Half the fun of a
 * time machine is turning up at the wrong end of a civilisation.
 */
data class Destination(
    val id: Int,
    val name: String,
    val kind: PlaceKind,
    val biome: Biome,
    val system: String,
    val faction: String,
    val fromYear: Long,
    val toYear: Long,
    val blurb: String,
    val canonical: Boolean,
    val seed: Long
) {
    val coords: String get() = com.cuppasoup.tardis.core.Names.coordinates(seed)

    fun existsAt(year: Long): Boolean = year in fromYear..toYear

    /** How settled the place is at a given year: 0 = empty, 1 = at its height. */
    fun occupancyAt(year: Long): Float {
        if (!existsAt(year)) return 0f
        val span = (toYear - fromYear).toDouble().coerceAtLeast(1.0)
        val t = ((year - fromYear).toDouble() / span).toFloat()
        // Rise, plateau, decline.
        return when {
            t < 0.15f -> t / 0.15f
            t > 0.85f -> (1f - t) / 0.15f
            else -> 1f
        }.coerceIn(0f, 1f)
    }
}
