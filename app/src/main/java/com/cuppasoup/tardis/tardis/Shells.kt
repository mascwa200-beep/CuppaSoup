package com.cuppasoup.tardis.tardis

/** The silhouette the renderer draws for an exterior shell. */
enum class ShellForm { BOX, COLUMN, PYRAMID, HUT, TREE, GATE, STONE, CABINET, ORGAN, SEDAN, WALL, CUBE, STATUE, KIOSK, TENT, ARCH }

/**
 * The outside of the ship.
 *
 * The chameleon circuit is famously stuck on a 1963 police box, and by default
 * it stays stuck — that is the whole point of the thing. But the circuit can be
 * coaxed, repaired at a rift, or bypassed by hand, and the ship remembers every
 * shape it ever wore.
 */
enum class ExteriorShell(
    val label: String,
    val shellA: Int,
    val shellB: Int,
    val trim: Int,
    val lamp: Int,
    val form: ShellForm,
    val blurb: String,
    val default: Boolean = false
) {
    POLICE_BOX_MK1("Police Box, Mk I", 0xFF1E3A5F.toInt(), 0xFF162C48.toInt(), 0xFF0E1E33.toInt(), 0xFFEDE4C8.toInt(), ShellForm.BOX, "St John Ambulance badge, hinged windows, and the signage still slightly wrong.", default = true),
    POLICE_BOX_MK2("Police Box, Mk II", 0xFF23456E.toInt(), 0xFF1A3454.toInt(), 0xFF11233A.toInt(), 0xFFF2E9CE.toInt(), ShellForm.BOX, "Brighter blue, stacked windows, and a phone panel that actually opens."),
    POLICE_BOX_WEATHERED("Police Box, Weathered", 0xFF2A4463.toInt(), 0xFF1E3049.toInt(), 0xFF152436.toInt(), 0xFFDED3B4.toInt(), ShellForm.BOX, "Peeling paint, moss in the panel joints, and a lamp that has seen things."),
    POLICE_BOX_DARK("Police Box, Storm Blue", 0xFF16283F.toInt(), 0xFF101E30.toInt(), 0xFF0A1420.toInt(), 0xFFC8BE9C.toInt(), ShellForm.BOX, "Almost black in shadow. Somebody repainted her after a bad century."),
    POLICE_BOX_BRIGHT("Police Box, Pantone Blue", 0xFF2C5A96.toInt(), 0xFF224678.toInt(), 0xFF16304F.toInt(), 0xFFFFF6DC.toInt(), ShellForm.BOX, "Fresh from the works. Almost cheerful, which is unsettling."),
    POLICE_BOX_WOOD("Police Box, Bare Timber", 0xFF6B5334.toInt(), 0xFF574227.toInt(), 0xFF3D2E1B.toInt(), 0xFFE8DCB8.toInt(), ShellForm.BOX, "Stripped back to the wood. She hated it and let everyone know."),
    POLICE_BOX_SNOW("Police Box, Snowbound", 0xFF3E5A78.toInt(), 0xFF2E4660.toInt(), 0xFFB8C8D4.toInt(), 0xFFFFF8E4.toInt(), ShellForm.BOX, "Capped with snow that does not melt, from a landing she has not forgotten."),
    POLICE_BOX_SCORCHED("Police Box, Scorched", 0xFF2A3646.toInt(), 0xFF1E2833.toInt(), 0xFF141A22.toInt(), 0xFFD8A868.toInt(), ShellForm.BOX, "Blast-marked down one side. The doors still work perfectly."),
    POLICE_BOX_CORAL("Police Box, Coral Grown", 0xFF2E4A66.toInt(), 0xFF223A50.toInt(), 0xFF6E5A46.toInt(), 0xFFF0E2BE.toInt(), ShellForm.BOX, "The shell has grown rather than been built. The corners are not quite corners."),
    POLICE_BOX_BRASS("Police Box, Brass Fitted", 0xFF24405E.toInt(), 0xFF1A3049.toInt(), 0xFF9E7A38.toInt(), 0xFFFFF0CC.toInt(), ShellForm.BOX, "Somebody spent a long weekend with polish and an unreasonable amount of brass."),
    SIEGE_CUBE("Siege Mode", 0xFF6E6A5E.toInt(), 0xFF56534A.toInt(), 0xFF3E3C36.toInt(), 0xFF9AD0E0.toInt(), ShellForm.CUBE, "A featureless cube with no way in. Impregnable, and extremely inconvenient."),
    IONIC_COLUMN("Ionic Column", 0xFFCFC6B0.toInt(), 0xFFB4AB96.toInt(), 0xFF8E8672.toInt(), 0xFFEFE6C8.toInt(), ShellForm.COLUMN, "Classical, fluted, and about two feet too tall for the colonnade it is hiding in."),
    PYRAMID("Small Pyramid", 0xFFB89A6A.toInt(), 0xFF9C8256.toInt(), 0xFF7A6440.toInt(), 0xFFE8D8A8.toInt(), ShellForm.PYRAMID, "Limestone, capped, and utterly convinced it has always been there."),
    STONE_HUT("Stone Hut", 0xFF7E7A70.toInt(), 0xFF66635C.toInt(), 0xFF4E4C46.toInt(), 0xFFCEC4A8.toInt(), ShellForm.HUT, "Drystone, turf roof, and a doorway you have to stoop through."),
    OAK_TREE("Oak Tree", 0xFF5E4A32.toInt(), 0xFF473827.toInt(), 0xFF3E5230.toInt(), 0xFFC8D89A.toInt(), ShellForm.TREE, "Fully grown, correct for the region, and the door is in the trunk."),
    GARDEN_GATE("Garden Gate", 0xFF7A6A4E.toInt(), 0xFF5E523C.toInt(), 0xFF4A4030.toInt(), 0xFFDCD0AC.toInt(), ShellForm.GATE, "A gate. Freestanding. In a field. Going through it is the strange part."),
    STANDING_STONE("Standing Stone", 0xFF74726C.toInt(), 0xFF5C5A55.toInt(), 0xFF464440.toInt(), 0xFFC0BCA8.toInt(), ShellForm.STONE, "Weathered granite, lichen, and a circle of others who are not the ship."),
    ORGAN("Church Organ", 0xFF5A4636.toInt(), 0xFF453529.toInt(), 0xFFA89058.toInt(), 0xFFE4D4A4.toInt(), ShellForm.ORGAN, "Pipes, stops, and a keyboard. It plays. That was not intended."),
    SEDAN_CHAIR("Sedan Chair", 0xFF4E3A46.toInt(), 0xFF3B2C35.toInt(), 0xFF9A7A50.toInt(), 0xFFE0CCA8.toInt(), ShellForm.SEDAN, "Lacquered, curtained, and awaiting bearers who are not coming."),
    BRICK_WALL("Section of Wall", 0xFF6E4E42.toInt(), 0xFF563D34.toInt(), 0xFF44342C.toInt(), 0xFFC8B49C.toInt(), ShellForm.WALL, "Nine feet of brick wall with nothing either side. Very committed."),
    WARDROBE("Wardrobe", 0xFF5E4632.toInt(), 0xFF483626.toInt(), 0xFF32251A.toInt(), 0xFFDCC8A0.toInt(), ShellForm.CABINET, "Mahogany, mirrored door, and a great deal more room than the outside suggests."),
    PHONE_KIOSK("Telephone Kiosk", 0xFF8E2A26.toInt(), 0xFF6E201D.toInt(), 0xFF4E1614.toInt(), 0xFFF0E0C0.toInt(), ShellForm.KIOSK, "K6 pattern. Red, crowned, and smelling faintly of coins."),
    PILLAR_BOX("Pillar Box", 0xFF8A2622.toInt(), 0xFF691C19.toInt(), 0xFF2E2A26.toInt(), 0xFFE8D8B0.toInt(), ShellForm.COLUMN, "Post box. The slot is real, and letters posted in it do get delivered. Eventually."),
    MARBLE_STATUE("Marble Statue", 0xFFC8C2B4.toInt(), 0xFFACA69A.toInt(), 0xFF88837A.toInt(), 0xFFE8E2D0.toInt(), ShellForm.STATUE, "A figure with an arm raised. Please do not blink at it out of habit."),
    BELL_TENT("Bell Tent", 0xFFB8AE92.toInt(), 0xFF9A9179.toInt(), 0xFF6E6754.toInt(), 0xFFE8DEBE.toInt(), ShellForm.TENT, "Canvas, guy ropes, and a flap that opens onto a cathedral."),
    STONE_ARCH("Stone Arch", 0xFF8A8478.toInt(), 0xFF6E6960.toInt(), 0xFF54504A.toInt(), 0xFFCAC0A8.toInt(), ShellForm.ARCH, "Freestanding archway. Walking under it is fine. Walking into it is the trick."),
    SHIPPING_CRATE("Shipping Crate", 0xFF5E6A5E.toInt(), 0xFF485248.toInt(), 0xFF383F38.toInt(), 0xFFB8C0A8.toInt(), ShellForm.BOX, "Stencilled, banded, and addressed to a bonded warehouse that closed in 2247."),
    ICE_BLOCK("Block of Ice", 0xFF9EC0CE.toInt(), 0xFF7EA2B2.toInt(), 0xFF5E8090.toInt(), 0xFFDCF0F8.toInt(), ShellForm.CUBE, "Frozen solid. The doors open regardless, which is worse somehow."),
    OBSIDIAN_MONOLITH("Obsidian Monolith", 0xFF26242C.toInt(), 0xFF1B1A20.toInt(), 0xFF121116.toInt(), 0xFF8A7ED0.toInt(), ShellForm.STONE, "Black glass, perfectly proportioned, and it does not reflect you properly."),
    HEDGE("Garden Hedge", 0xFF41562F.toInt(), 0xFF334424.toInt(), 0xFF2A3820.toInt(), 0xFFBED09A.toInt(), ShellForm.WALL, "Neatly clipped privet with a gap in it. The gap is the door."),
    BEACH_HUT("Beach Hut", 0xFF3E7A8E.toInt(), 0xFF2F5F70.toInt(), 0xFFD8D0BC.toInt(), 0xFFFFF4D8.toInt(), ShellForm.HUT, "Striped, cheerful, and the sand never quite gets swept out of it."),
    SENTRY_BOX("Sentry Box", 0xFF3A4A34.toInt(), 0xFF2C3928.toInt(), 0xFF9A2622.toInt(), 0xFFE8DCB4.toInt(), ShellForm.BOX, "Regimental. Whoever should be standing in it is on their break."),
    LIFT_CAR("Lift Car", 0xFF6A6E72.toInt(), 0xFF53565A.toInt(), 0xFF9A9EA2.toInt(), 0xFFD8DCE0.toInt(), ShellForm.BOX, "Brass gate, floor indicator, and it goes to rather more than eight floors."),
    VENDING_MACHINE("Vending Machine", 0xFF3A4E5E.toInt(), 0xFF2C3C48.toInt(), 0xFF9A2622.toInt(), 0xFFE0F0F8.toInt(), ShellForm.CABINET, "Hums. Sells nothing. The coin return is a lie."),
    TARDIS_UNCLOAKED("Bare Shell", 0xFF4A4E56.toInt(), 0xFF383B42.toInt(), 0xFF2A2C31.toInt(), 0xFF9AD8E8.toInt(), ShellForm.CUBE, "Chameleon circuit fully off. What is actually under there, and it is not comforting.");

    companion object {
        fun byName(n: String): ExteriorShell = entries.firstOrNull { it.name == n } ?: POLICE_BOX_MK1
    }
}

/**
 * Console room desktop themes. The ship keeps them all archived and can be
 * asked to change, which she does at her own pace and not necessarily to the
 * theme you asked for.
 */
enum class DesktopTheme(
    val label: String,
    val floor: Int,
    val wall: Int,
    val roundel: Int,
    val console: Int,
    val rotor: Int,
    val glow: Int,
    val blurb: String
) {
    CORAL("Coral", 0xFF4E4034.toInt(), 0xFF3A3028.toInt(), 0xFF6E5C46.toInt(), 0xFF5A4A38.toInt(), 0xFF7ED0E8.toInt(), 0xFF3E8AA0.toInt(), "Grown, not built. Struts like ribs and a light that comes from underneath."),
    ROUNDEL_WHITE("White Roundel", 0xFFC8C4BC.toInt(), 0xFFDAD6CE.toInt(), 0xFFEDEAE2.toInt(), 0xFF9A968E.toInt(), 0xFF8ECAE0.toInt(), 0xFFB0D8E8.toInt(), "Clinical, bright, and every wall is roundels. The classic look."),
    WOOD_PANEL("Wood Panelled", 0xFF5A4634.toInt(), 0xFF443428.toInt(), 0xFF7A6244.toInt(), 0xFF6E5638.toInt(), 0xFFC8A860.toInt(), 0xFF9A7C40.toInt(), "The secondary control room. Brass, mahogany, and a hatstand."),
    BRASS_STEAM("Brass and Steam", 0xFF4A3E30.toInt(), 0xFF383024.toInt(), 0xFF8A6E38.toInt(), 0xFF7A6234.toInt(), 0xFFE0B060.toInt(), 0xFFB08A3E.toInt(), "Rivets, gauges, pressure. It hisses when it lands and nobody minds."),
    CRYSTAL_HALL("Crystal Hall", 0xFF3E4458.toInt(), 0xFF2E3444.toInt(), 0xFF5A6488.toInt(), 0xFF4A5470.toInt(), 0xFFA0C0F0.toInt(), 0xFF7098D0.toInt(), "Faceted, cold, and the light refracts into places light should not reach."),
    ORANGE_INDUSTRIAL("Industrial Orange", 0xFF4A423A.toInt(), 0xFF38322C.toInt(), 0xFF6E5A40.toInt(), 0xFF5E5040.toInt(), 0xFFE89040.toInt(), 0xFFC07030.toInt(), "Girders, grating, and a light like a foundry at four in the morning."),
    GOTHIC("Gothic", 0xFF3A3438.toInt(), 0xFF2C272A.toInt(), 0xFF544A50.toInt(), 0xFF463C42.toInt(), 0xFFB08AC0.toInt(), 0xFF7E5E90.toInt(), "Vaulting, ironwork, and a great deal of unnecessary but effective drama."),
    CHALKBOARD("Chalkboard", 0xFF3A3E3A.toInt(), 0xFF2C302C.toInt(), 0xFF4E544E.toInt(), 0xFF444A44.toInt(), 0xFFD8D0B8.toInt(), 0xFFA8A088.toInt(), "Blackboards on every surface, covered in working. Do not rub anything out."),
    LIBRARY_THEME("Library", 0xFF54463A.toInt(), 0xFF3E342C.toInt(), 0xFF6E5C48.toInt(), 0xFF5E4E3E.toInt(), 0xFFD0B078.toInt(), 0xFF9A8050.toInt(), "Shelves floor to ceiling, ladders on rails, and an armchair by the rotor."),
    ART_DECO("Art Deco", 0xFF44404A.toInt(), 0xFF333039.toInt(), 0xFF8A7A58.toInt(), 0xFF6A5E50.toInt(), 0xFFE8C878.toInt(), 0xFFB89A50.toInt(), "Chrome, black lacquer, sunburst inlay. Somebody had a Thirties phase."),
    SUBMARINE("Submarine", 0xFF3A4448.toInt(), 0xFF2C3438.toInt(), 0xFF4E5C60.toInt(), 0xFF445054.toInt(), 0xFF80B8C0.toInt(), 0xFF5A8E98.toInt(), "Rivets and red lighting, wheels on the hatches, and a persistent drip."),
    GREENHOUSE_THEME("Greenhouse", 0xFF48583C.toInt(), 0xFF36432E.toInt(), 0xFF5E7048.toInt(), 0xFF4E6040.toInt(), 0xFFA8D080.toInt(), 0xFF78A058.toInt(), "The console is in a bed of something flowering. It has to be pruned."),
    BONE("Bone", 0xFF9A9284.toInt(), 0xFF847C70.toInt(), 0xFFB4AC9C.toInt(), 0xFF8E8678.toInt(), 0xFFD8CCB0.toInt(), 0xFFB0A488.toInt(), "Pale, ribbed, warm to the touch. The ship went through something."),
    NEON("Neon", 0xFF2A2E3A.toInt(), 0xFF20242E.toInt(), 0xFF3A4050.toInt(), 0xFF323848.toInt(), 0xFF50E0D0.toInt(), 0xFFE050A0.toInt(), "Edge-lit everything. Legible in the dark, exhausting in the light."),
    RUST("Rust", 0xFF4E3E34.toInt(), 0xFF3A2E27.toInt(), 0xFF6E4E38.toInt(), 0xFF5E4634.toInt(), 0xFFC07840.toInt(), 0xFF8E5828.toInt(), "Neglected for a few centuries. Structurally fine. Aesthetically honest."),
    TOYROOM("Toy Room", 0xFF6E5A6A.toInt(), 0xFF534453.toInt(), 0xFF8A6E88.toInt(), 0xFF7A6076.toInt(), 0xFFF0C860.toInt(), 0xFFD09850.toInt(), "Primary colours, oversized controls, and a rotor that plays a tune."),
    STONE_TEMPLE("Stone Temple", 0xFF6A6458.toInt(), 0xFF524D45.toInt(), 0xFF7E7868.toInt(), 0xFF6E6858.toInt(), 0xFFC8B888.toInt(), 0xFF9E8E60.toInt(), "Carved out of one rock. Nobody knows which rock, or whose."),
    VOID("Void", 0xFF1A1A20.toInt(), 0xFF141418.toInt(), 0xFF262630.toInt(), 0xFF20202A.toInt(), 0xFF9080E0.toInt(), 0xFF5A4E90.toInt(), "Black, seamless, and the console floats in it. Popular, briefly, with everyone."),
    KITCHEN_THEME("Kitchen", 0xFF6E6658.toInt(), 0xFF524C42.toInt(), 0xFF8A8070.toInt(), 0xFF7A7060.toInt(), 0xFFD8C090.toInt(), 0xFFA89060.toInt(), "The console is a kitchen table. The rotor is a very tall kettle. It works."),
    SOUP_KITCHEN_THEME("Soup Kitchen", 0xFF5E4E3E.toInt(), 0xFF463A2E.toInt(), 0xFF7A6448.toInt(), 0xFF6A5640.toInt(), 0xFFE0A050.toInt(), 0xFFB07830.toInt(), "Copper pans, a long counter, and a pot on permanently. Smells extraordinary.");

    companion object {
        fun byName(n: String): DesktopTheme = entries.firstOrNull { it.name == n } ?: CORAL
    }
}
