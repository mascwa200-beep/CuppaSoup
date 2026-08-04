package com.cuppasoup.tardis.world

import com.cuppasoup.tardis.core.Names
import com.cuppasoup.tardis.core.Rng

/**
 * Every place the ship can reach.
 *
 * Two halves. The first is hand-written: worlds and moments worth knowing by
 * name. The second is grown from seeds, deterministically, until the catalogue
 * is comfortably past a thousand entries — and it is stable, so the drifting
 * asteroid mine you found on Tuesday is still there on Friday.
 */
object Catalogue {

    // name | kind | biome | system | faction | fromYear | toYear | blurb
    private const val CURATED = """
Gallifrey|PLANET|WASTELAND|Kasterborous|Time Lords|-8000000|3500000|Orange sky, silver-leaved trees, and a citadel under glass. Continent of Wild Endeavour, mountains of Solace and Solitude.
Skaro|PLANET|ASHLAND|Seventh Galaxy|Dalek Expeditionary Wing|-500000|4500|Petrified jungle and a thousand-year war fought to a chemical standstill. The dust never settles here.
Telos|PLANET|ICE|Ninth System|Cyber Legions|-2000|2600|Frozen tombs cut into the rock, and something patient inside them counting down.
Mondas|PLANET|TUNDRA|Sol Fringe|Cyber Legions|-15000|1986|Earth's twin, drifted out into the dark, and the people on it decided to fix themselves with steel.
Karn|PLANET|VOLCANIC|Kasterborous|Sisterhood of Karn|-100000|900000|A sacred flame, an elixir that will not let you die, and a sisterhood who decide who deserves it.
Logopolis|PLANET|RUINS|Coalsack Deeps|Monastic Order|-40000|1981|Mathematicians murmuring block transfer computations in the streets. The universe is held up by the sound of it.
Trenzalore|PLANET|WASTELAND|Kasterborous|Church of the Papal Mainframe|1000000|3400000|A field of cracked headstones under a permanently overcast sky, and one grave far too large.
Androzani Major|PLANET|METAL_CITY|Sirius Sector|Corporate Concordat|2200|2900|Gunrunners, a spectrox monopoly, and a very civilised sort of misery.
Androzani Minor|PLANET|CAVERN|Sirius Sector|Corporate Concordat|2200|2900|Mud bursts, bat colonies, and caves where the raw spectrox will kill you slowly.
Peladon|PLANET|MEDIEVAL|Ninth Galaxy|Alliance of Worlds|-1000|4000|Cold stone citadel on a mountain, superstition thick as the fog, and a beast in the tunnels.
Metebelis III|PLANET|JUNGLE|Acteon Group|Free Colonists|-3000|3500|Famous blue crystals, a blue sun, and giant spiders who worked out what the crystals do.
Sarn|PLANET|VOLCANIC|Sol Fringe|Trion Exiles|-2000|2000|A penal colony on a firepit. The locals worship the volcano and they are not entirely wrong to.
Necros|PLANET|GLASS|Ninth System|Corporate Concordat|3000|4200|Tranquil Repose, where the very rich are frozen until medicine catches up. It rarely does.
Terra Alpha|PLANET|NEON_CITY|Perseus Verge|Terran Federation|1980000|2000000|Happiness is compulsory. The penalty for sadness is death, and the sweets are excellent.
Vulcan|PLANET|TOXIC|Tau Ceti Deep|Free Colonists|2000|2200|Mercury swamps, a struggling colony, and a capsule buried in the mud for centuries.
Uxarieus|PLANET|WASTELAND|Scutum Arm|Free Colonists|2400|2600|Failing crops, a mining consortium, and a doomsday weapon nobody remembers building.
Spiridon|PLANET|JUNGLE|Ninth System|Dalek Expeditionary Wing|-2000|2600|Invisible natives, eruptions of liquid ice, and ten thousand Daleks in cold storage.
Exxilon|PLANET|WASTELAND|Ninth System|None|-100000|2600|A living city that threw out its own builders. It glows, and it does not want visitors.
Kastria|PLANET|ICE|Draconis Shoal|None|-1000000|1980|Cold and dead and booby-trapped by a race who preferred extinction to being outlived.
Zeos|PLANET|GLASS|Helical Cluster|None|20000|20500|Automated, deserted, and losing a war it has already won.
Atrios|PLANET|RUINS|Helical Cluster|None|20000|20500|The last habitable pocket of a world that has been bombed for a generation.
Argolis|PLANET|GLASS|Cygnus Reach|Argolin Consortium|2200|2400|The Leisure Hive, built by a sterile people on the ruins of a war that lasted twenty minutes.
Manussa|PLANET|DESERT|Scutum Arm|None|-2000|2500|The Federation's jewel, and beneath it the Mara, waiting in the minds of the sleeping.
Sto|PLANET|METAL_CITY|Cygnus Reach|Corporate Concordat|4000|4600|Home of Max Capricorn Cruiseliners. Ask about the customer satisfaction figures.
Midnight|PLANET|GLASS|Xion Cluster|Corporate Concordat|4000|4200|Diamonds and sapphire waterfalls under X-tonic sunlight that will boil you in seconds.
Messaline|PLANET|CAVERN|Orion Spur|Free Colonists|6000|6200|A generation war fought underground by soldiers cloned that morning.
San Helios|PLANET|DESERT|Scutum Arm|None|2000|2200|Was a city of a hundred billion. Now sand, all the way down, and something ate the difference.
Malcassairo|PLANET|WASTELAND|The Long Dark|Free Colonists|99999999999990|100000000000010|The last planet, the last rocket, and a silo full of people who still believe in Utopia.
New Earth|PLANET|MEADOW|Sol Fringe|Terran Federation|5000000000|5400000000|Applegrass, New New York, and a hospital run by cats with a filing problem.
Apalapucia|PLANET|GARDEN|Andromeda Fringe|None|4000|6000|Two suns, glass gardens, and a kindness facility where a day can last a lifetime.
Akhaten|PLANET|VORTEX_SHORE|Rings of Akhaten|Monastic Order|-30000|4000|Seven worlds around a sun that sleeps, paid in songs and things that are treasured.
Demons Run|STATION|STATION|Cygnus Reach|Church of the Papal Mainframe|5100|5200|An asteroid fortress and a very old rule: good men don't need rules.
Vortis|PLANET|CRYSTAL|Isop Galaxy|Menoptra Flight|-3000|3000|Web-strung, low gravity, and the sky belongs to butterflies who are losing a war to ants.
Dulkis|PLANET|MEADOW|Ninth System|Free Colonists|-500|2200|The most peaceful world in the sector, which is why the bomb testing is so awkward.
Jaconda|PLANET|GARDEN|Cygnus Reach|None|-2000|3000|Bird-people, orchards, and gastropods in the cellar eating the roots.
Tigella|PLANET|JUNGLE|Vela Remnant|Monastic Order|-4000|2000|Split between the scientists and the priests, and the plant life is winning the argument.
Traken|PLANET|GARDEN|Metula Orionsis|Monastic Order|-10000|1981|So good that evil calcifies at the gates. Until it doesn't.
Castrovalva|POCKET|MEDIEVAL|Recursion|None|-2000|2000|A pleasant hill town with far too many staircases and no way out of it.
Alzarius|PLANET|SWAMP|E-Space|None|-100000|100000|Mistfall every fifty years, and the marshmen come up out of the water because they always did.
Terradon|PLANET|FOREST|E-Space|Free Colonists|-1000|1000|Everyone aboard the Starliner is from here. None of them have ever been.
Ribos|PLANET|ICE|Cyrrhenic Empire|None|-500|2000|Icetime and Suntime, a con trick with jethrik, and a shrievalty who burn heretics.
Tara|PLANET|FOREST|Cyrrhenic Empire|None|-500|2000|Swordfights, androids, and an aristocracy who have never once done their own work.
Zanak|PLANET|METAL_CITY|Bootes Void Edge|Salvage Cartel|-2000|2000|A hollow planet that jumps around other planets and mines them dry. Pirates, essentially.
Calufrax|PLANET|ICE|Bootes Void Edge|None|-2000|2000|Cold, dense, and about to be somewhere else entirely.
Delta Magna|PLANET|SWAMP|Scutum Arm|Terran Federation|3000|3200|Colonists on top, Swampies underneath, and a methane refinery in between.
Chloris|PLANET|JUNGLE|Vela Remnant|None|-1000|2000|Too much green, not enough metal, and something in a pit that would like both.
Skonnos|PLANET|RUINS|Vela Remnant|Nimon Herd|-2000|1000|A collapsed empire buying its return with tribute paid in people.
Deva Loka|PLANET|JUNGLE|Kinda Sector|Kinda Circle|-5000|2500|A paradise the survey team keeps failing to survey. The locals do not speak. They don't need to.
Frontios|PLANET|WASTELAND|The Long Dark|Free Colonists|10000000|10000500|Last of humanity, bombarded by meteors, and the ground keeps taking the bodies.
Varos|PLANET|CAVERN|Cetus Hollow|Corporate Concordat|2200|2400|Punishment as entertainment, broadcast live, and the vote is by referendum.
Thoros Beta|PLANET|SHALLOWS|Mutter's Spiral|None|2000|2400|Pink seas, green sky, and a marketplace where they sell the contents of your head.
Krontep|PLANET|WASTELAND|Mutter's Spiral|None|-2000|3000|Warrior kings who expect to die badly and are rarely disappointed.
Svartos|PLANET|ICE|Perseus Verge|Salvage Cartel|2000|2400|Iceworld: a spaceport on a frozen world, a treasure vault, and a dragon in the tunnels.
Lakertya|PLANET|DESERT|Lyra Shallows|Lakertyan Council|-1000|2000|Idle, elegant lizard people and a Rani with plans for their sun.
Segonax|PLANET|DESERT|Ophiuchus Sink|None|-2000|2000|Dust, a bad-tempered stallholder, and a circus that nobody leaves.
Marinus|PLANET|GLASS|Isop Galaxy|None|-3000|1000|Acid seas, glass beaches, and five keys hidden badly across a whole planet.
Xeros|PLANET|MOONSCAPE|Isop Galaxy|Morok Remnant|-3000|2000|The Space Museum. Exhibits arranged in cases, and one case is the wrong size.
Kembel|PLANET|JUNGLE|Ninth System|Dalek Expeditionary Wing|3000|4100|The most hostile jungle in the galaxy, chosen deliberately for a conference.
Desperus|PLANET|SWAMP|Ninth System|None|3000|4100|Convict planet. No guards. There is nowhere to go and the screamers do the rest.
Aridius|PLANET|DESERT|Isop Galaxy|None|-5000|1000|The sea dried up. The Aridians stayed. The Mire Beasts did too.
Dido|PLANET|WASTELAND|Sagittarian Shelf|None|-2000|2500|A hundred gentle people on a quiet world, and one survivor's story that doesn't add up.
Voga|MOON|CAVERN|Sol Fringe|None|-3000|2900|The Planet of Gold, hidden from the Cybermen, and mistrustful of absolutely everyone.
Zeta Minor|PLANET|JUNGLE|The Long Dark|None|-1000|38000|Where this universe touches the other one. Do not take anything home with you.
Ravolox|PLANET|RUINS|Mutter's Spiral|None|2000|3000|Formerly Earth. Moved several light years, scorched, and nobody has owned up to it.
Terra Nova|COLONY|TUNDRA|Tau Ceti Deep|Free Colonists|2100|2600|First real colony, still proud of it, still cold.
Raxacoricofallapatorius|PLANET|SHALLOWS|Isop Galaxy|Slitheen Family Trust|-2000|5000|Calcium-based, family-run, and the death sentence involves acid and a lot of paperwork.
Clom|PLANET|TOXIC|Isop Galaxy|None|-2000|5000|Raxacoricofallapatorius's twin, and the twin nobody talks about.
Woman Wept|PLANET|ICE|Perseus Verge|None|-6000|3000|A continent shaped like a woman weeping, and an ocean that froze mid-wave.
Griffoth|PLANET|VOLCANIC|Ophiuchus Sink|None|-1000|4000|Home of the Vinvocci and the finest salvage yard for six sectors.
Barcelona|PLANET|MEADOW|Perseus Verge|Free Colonists|3000|4000|Dogs with no noses. It's funnier when you're there.
Shan Shen|PLANET|NEON_CITY|Antares Wash|Corporate Concordat|4000|4400|Lantern-lit market, fortune tellers, and one of them is not pretending.
Pyrovillia|PLANET|VOLCANIC|Ember Cluster|Pyrovile Legion|-3000|100|Cold now. It wasn't always. Twenty-six planets went missing and this was one of them.
Adipose 3|PLANET|MEADOW|Cetus Hollow|Adipose Industries|-1000|4000|Breeding world for a species made of other people's spare weight.
Pluto|PLANET|ICE|Sol|Usurian Company|3000|4000|Six artificial suns, a company town, and a tax rate you would not believe.
Titan|MOON|ICE|Sol|Corporate Concordat|4000|4500|Refuelling station on the edge of everything, and something in the pipes.
Nerva Beacon|STATION|STATION|Sol|Terran Federation|3000|30000|Warning beacon, then an ark, then a museum of everyone who used to be alive.
Space Station Camera|STATION|STATION|Sol|Terran Federation|2800|3200|A wheel of scientists in orbit, and a transmat that arrived with a passenger.
The Ark in Space|STATION|STATION|Sol|Terran Federation|15000|17000|Thousands of sleepers waiting out a solar flare that ended a long time ago.
Platform One|STATION|STATION|Sol|Corporate Concordat|5000000000|5000000001|Observation deck for the end of the world. Refreshments provided. Sunfilters recommended.
Satellite Five|STATION|STATION|Sol|Terran Federation|199900|200200|Six hundred channels broadcasting from floor 500, where the walls are made of gold.
Starship UK|SHIP|SHIP|Sol Fringe|Terran Federation|3200|3400|A whole country on the back of something that would rather not be discussed.
The Library|PLANET|LIBRARY|Coalsack Deeps|None|5100|5200|A planet with a bookshelf on every continent, four thousand and twenty-two saved, and nobody home.
Bowie Base One|COLONY|MOONSCAPE|Sol|Terran Federation|2058|2060|First human colony on Mars. It has a fixed date and everybody there knows it.
Utopia|STATION|STATION|The Long Dark|Free Colonists|99999999999990|100000000000010|The last hope, at the end of everything, and it is not where they think it is.
Darillium|PLANET|CRYSTAL|Cygnus Reach|None|4000|8000|The Singing Towers. A restaurant with a good view and one very long night.
Villengard|PLANET|JUNGLE|Ophiuchus Sink|Corporate Concordat|4000|6000|Was a weapons factory. Now it's a banana grove, which is an improvement.
Akhaten Rings|ASTEROID|VORTEX_SHORE|Rings of Akhaten|Monastic Order|-30000|4000|A pyramid, a market of seven worlds, and a lullaby that keeps a god asleep.
The Powell Estate|CITY|VICTORIAN|Sol|None|1980|2012|Concrete walkways, a corner shop, and a wheelie bin that ate somebody's boyfriend.
Cardiff Rift|CITY|VICTORIAN|Sol|Time Agency|1800|2200|A scar in space and time running through the middle of a perfectly nice city.
Pompeii|HISTORIC|ROMAN|Sol|Roman Empire|-700|79|Volcano Day. A fixed point, and the marble merchant will not thank you for mentioning it.
Ancient Rome|HISTORIC|ROMAN|Sol|Roman Empire|-750|476|Bread, circuses, aqueducts and a fire that Nero definitely did not start.
Troy|HISTORIC|ROMAN|Sol|None|-1250|-1180|A ten-year siege and a wooden horse that was somebody's terrible idea.
Tenochtitlan|HISTORIC|ROMAN|Sol|Aztec Empire|1325|1521|Floating gardens, a great temple, and a high priest who is not fooled.
Revolutionary Paris|HISTORIC|VICTORIAN|Sol|None|1789|1799|The Terror, the tumbrils, and a great many people writing frantically in cellars.
Victorian London|HISTORIC|VICTORIAN|Sol|None|1837|1901|Fog, gas lamps, hansom cabs, and a great deal happening in the sewers.
Krakatoa|HISTORIC|VOLCANIC|Sol|None|1880|1884|August 1883. You will hear it three thousand miles away.
RMS Titanic|SHIP|SHIP|Sol|None|1912|1913|Four days out of Southampton and the ice is not on the charts.
The Somme|HISTORIC|WASTELAND|Sol|None|1914|1918|Mud, wire, and a Christmas where everyone briefly stopped.
Tranquility Base|HISTORIC|MOONSCAPE|Sol|Terran Federation|1969|1970|One small step, broadcast to six hundred million people, and something is watching the broadcast.
The Blitz|HISTORIC|VICTORIAN|Sol|None|1940|1941|Barrage balloons, blackout curtains, and a child in a gas mask asking for his mother.
Dunkirk|HISTORIC|SHALLOWS|Sol|None|1940|1941|Little ships, a long beach, and three hundred thousand people waiting.
Great Fire of London|HISTORIC|MEDIEVAL|Sol|None|1666|1667|Pudding Lane. It really was a bakery, and it really was that quick.
Salem|HISTORIC|MEDIEVAL|Sol|None|1692|1693|A very small town deciding, collectively, to be wrong about something.
The Cretaceous|HISTORIC|PREHISTORIC|Sol|None|-145000000|-66000000|Warm, wet, loud, and the last few million years are about to be interesting.
Silurian Earth|HISTORIC|PREHISTORIC|Sol|Silurian Hibernation Council|-300000000|-200000000|The first civilisation on this planet, and they saw the moon coming.
The Permian|HISTORIC|TOXIC|Sol|None|-299000000|-252000000|Just before the worst thing that ever happened to life on Earth.
Earth's Last Day|HISTORIC|VOLCANIC|Sol|None|5000000000|5000000001|The sun expands, the continents go, and there is an audience with canapés.
Skaro Thals Plateau|WILDS|ASHLAND|Seventh Galaxy|Thal Remnant|-500|3000|Above the petrified forest, where the people who chose not to become tanks still farm.
Arcadia|CITY|RUINS|Kasterborous|Time Lords|3400000|3400001|The second city. It has never fallen. It is falling.
The Death Zone|WILDS|WASTELAND|Kasterborous|Time Lords|-8000000|3500000|Where the old Time Lords made things fight each other for sport. The tower is still there.
Mount Perdition|WILDS|WASTELAND|Kasterborous|Time Lords|-8000000|3500000|Red grass, silver trees, a barn, and a very good view of somebody running away.
The Untempered Schism|ANOMALY|VORTEX_SHORE|Kasterborous|Time Lords|-8000000|3500000|A gap in the fabric of reality that eight-year-olds are made to look into.
Kasterborous Drift|ANOMALY|VORTEX_SHORE|Kasterborous|None|-8000000|3500000|Where the transduction barriers used to hum. Now it just aches.
The Eye of Orion|WILDS|MEADOW|Ophiuchus Sink|None|-100000|100000|The most restful place in the universe. High background radiation. Very soothing.
Florana|PLANET|SHALLOWS|Antares Wash|None|-2000|4000|Seas of effervescent liquid, flowers the size of houses, and nobody has ever hurried here.
Iceworld Trading Post|STATION|STATION|Perseus Verge|Salvage Cartel|2000|2400|Duty free, dubious clientele, and a treasure that is also a map.
Gatehouse Station|STATION|STATION|Draconis Shoal|Judoon Corps|2500|3500|Judoon customs post. Bring documentation. Bring a lot of documentation.
The Shadow Proclamation|STATION|STATION|Coalsack Deeps|Shadow Proclamation|-4000|5000|Convention, architecture, and rhino police who take Article Fifty-Seven very seriously.
Sontar|PLANET|METAL_CITY|Draconis Shoal|Sontaran Battle Fleet|-50000|30000|A cloning world with a birth rate of a million every four minutes. All of them furious.
Ruta III|PLANET|ICE|Draconis Shoal|Rutan Host|-50000|30000|Ice, and shapeshifters who have been at war with Sontar since before either had a word for it.
Draconia|PLANET|MEDIEVAL|Draconis Shoal|Draconian Realm|-3000|4000|Fifteenth Emperor, rigid honour, and a border war that started with a misunderstanding.
Mars|PLANET|MOONSCAPE|Sol|Ice Warrior Clans|-1000000|3000|Red dust and buried warriors who consider it rude to be woken.
Peladon Mines|WILDS|CAVERN|Ninth Galaxy|Alliance of Worlds|-1000|4000|Trisilicate, bad air, and miners who have their own opinion about the Federation.
Terileptil Colony|COLONY|SWAMP|Antares Wash|Terileptil Refuge|1600|1700|Escaped prisoners, a taste for beauty, and a plan involving rats.
Tersurus|PLANET|TOXIC|Vela Remnant|None|-4000|2000|A dead world where a very dishonest man has hidden a very useful machine.
The Nightmare Child|ANOMALY|VORTEX_SHORE|Kasterborous|None|3400000|3400001|Something from the Last Great Time War. Do not look directly at it.
Kaldor City|CITY|METAL_CITY|Vela Remnant|Corporate Concordat|2800|3200|Sandminers, robots with pleasant voices, and a founding family with a robophobia problem.
The Sandminer|SHIP|SHIP|Vela Remnant|Corporate Concordat|2800|3200|A crawler the size of a town, harvesting storms for minerals, and one of the crew is dead.
Nostalgia Tours Shuttle|SHIP|SHIP|Xion Cluster|Corporate Concordat|4000|4200|Four hours to the sapphire waterfall, complimentary drinks, and the hostess is lying.
Nerva Ark Cryodeck|SHIP|SHIP|Sol|Terran Federation|15000|17000|Row after row of sleeping people, and a hand in one of the pallets that is not human.
The Wooden Ship|SHIP|SHIP|Sol|None|1670|1720|Privateers, scurvy, a chest of something valuable, and no wind for six days.
The Byzantium|SHIP|SHIP|Cygnus Reach|Church of the Papal Mainframe|5100|5200|Galaxy-class starliner, crashed in a maze, and there is something wrong with the statues.
Chronotis's Rooms|POCKET|LIBRARY|Sol|Time Lords|1960|1980|A set of college rooms in Cambridge that are also a TARDIS, occupied by a very forgetful professor.
The Land of Fiction|POCKET|LIBRARY|Recursion|None|-1000|1000|A white void with a story in it, run by a machine that would like an author.
E-Space|POCKET|VORTEX_SHORE|E-Space|None|-100000|100000|Exo-space. Green. Smaller. Getting smaller. The way out is not where you left it.
The Matrix|POCKET|MIRROR|Kasterborous|Time Lords|-8000000|3500000|Every dead Time Lord's mind in one archive. It has opinions and it dreams badly.
The Zero Room Annexe|POCKET|GARDEN|Recursion|Time Lords|-8000000|3500000|Cut off from the rest of the universe. Nothing gets in. That is the point of it.
The Cloisters|POCKET|CAVERN|Kasterborous|Time Lords|-8000000|3500000|Where the ship keeps the dead and the wiring, and there is no clear line between them.
Bad Wolf Bay|WILDS|SHALLOWS|Pete's World|None|2005|2015|A Norwegian beach in a universe next door, and everybody there is saying goodbye.
Pete's World London|CITY|NEON_CITY|Pete's World|Corporate Concordat|2005|2012|Zeppelins over the Thames and an earpod in everyone's head.
The Void|ANOMALY|VORTEX_SHORE|Between|None|-100000|100000|Nothing. Not empty — nothing. Things that fell out of the universe are in here.
The Medusa Cascade|ANOMALY|VORTEX_SHORE|Medusa Cascade|None|-100000|100000|A rift in time, one second out of sync with the rest of creation.
Charged Vacuum Emboitement|ANOMALY|VORTEX_SHORE|Between|None|-100000|100000|A doorway between universes that is only ever open by accident.
The Rift Belt|ANOMALY|VORTEX_SHORE|The Rift Belt|Time Agency|-100000|100000|Debris of a hundred timelines washed up on a spatial shoreline.
Event One|ANOMALY|VORTEX_SHORE|Everywhere|None|-13800000000|-13799999999|The creation of the universe. Very bright, very brief, and extremely crowded with tourists.
Heat Death|ANOMALY|MOONSCAPE|Everywhere|None|100000000000000|100000000000010|The last of the light going out. Bring a coat and something to read.
"""

    /** Kinds and biomes that the procedural half draws from, weighted for variety. */
    private val PROC_TEMPLATES: List<Triple<PlaceKind, Biome, String>> = listOf(
        Triple(PlaceKind.PLANET, Biome.GRASSLAND, "A temperate world of long grass and longer afternoons."),
        Triple(PlaceKind.PLANET, Biome.FOREST, "Old forest, close-grown, and the canopy keeps the ground dark."),
        Triple(PlaceKind.PLANET, Biome.JUNGLE, "Wet heat, layered green, and something calling that never repeats itself."),
        Triple(PlaceKind.PLANET, Biome.DESERT, "Dune country. The wind rearranges the map every night."),
        Triple(PlaceKind.PLANET, Biome.ICE, "Glacial. The air hurts. The light is very good."),
        Triple(PlaceKind.PLANET, Biome.TUNDRA, "Low scrub, permafrost, and a horizon that does not interrupt itself."),
        Triple(PlaceKind.PLANET, Biome.VOLCANIC, "Active. The ground is warm through the soles of your boots."),
        Triple(PlaceKind.PLANET, Biome.SWAMP, "Standing water, gas, and paths that are only paths for part of the year."),
        Triple(PlaceKind.PLANET, Biome.CRYSTAL, "Silicate growth in fields, and it rings when the wind gets up."),
        Triple(PlaceKind.PLANET, Biome.FUNGAL, "Spore-lit, soft underfoot, and the forest is one organism."),
        Triple(PlaceKind.PLANET, Biome.TOXIC, "Breathable for about an hour. The colour is a warning."),
        Triple(PlaceKind.PLANET, Biome.SHALLOWS, "Warm shallow sea over most of it, and the tide goes out for miles."),
        Triple(PlaceKind.PLANET, Biome.SALT_FLATS, "A dry lake bed the size of a continent, flat to the millimetre."),
        Triple(PlaceKind.PLANET, Biome.MEADOW, "Flowering plains that were seeded, deliberately, by somebody long gone."),
        Triple(PlaceKind.PLANET, Biome.GLASS, "Vitrified. Something happened here, all at once, and then stopped."),
        Triple(PlaceKind.PLANET, Biome.CORAL, "Dead reef, standing dry, bleached into architecture."),
        Triple(PlaceKind.PLANET, Biome.BONEFIELD, "Bones the size of buildings, and no agreement about what left them."),
        Triple(PlaceKind.PLANET, Biome.PREHISTORIC, "Early. Very early. Nothing here has a name for anything yet."),
        Triple(PlaceKind.MOON, Biome.MOONSCAPE, "Airless, cratered, and tidally locked to something spectacular."),
        Triple(PlaceKind.MOON, Biome.ICE, "An ice moon with an ocean underneath and a crust that groans."),
        Triple(PlaceKind.MOON, Biome.CAVERN, "Hollowed out. Somebody has been mining here for a very long time."),
        Triple(PlaceKind.COLONY, Biome.WASTELAND, "A colony that arrived optimistic and has since revised its estimates."),
        Triple(PlaceKind.COLONY, Biome.TUNDRA, "Prefab domes, hydroponics, and a supply run that is four years late."),
        Triple(PlaceKind.COLONY, Biome.METAL_CITY, "Company town. The company owns the air and bills accordingly."),
        Triple(PlaceKind.CITY, Biome.NEON_CITY, "Vertical, rain-lit, and the advertising talks back."),
        Triple(PlaceKind.CITY, Biome.METAL_CITY, "Foundry district. Everything tastes faintly of iron."),
        Triple(PlaceKind.CITY, Biome.MEDIEVAL, "Walled town, market square, and a curfew nobody explains."),
        Triple(PlaceKind.CITY, Biome.VICTORIAN, "Terraces, soot, and a river doing most of the work."),
        Triple(PlaceKind.CITY, Biome.ROMAN, "Colonnades and a forum, built by people confident of lasting."),
        Triple(PlaceKind.STATION, Biome.STATION, "Orbital. Corridors, viewports, and a hum you stop hearing after a day."),
        Triple(PlaceKind.STATION, Biome.SHIP, "Deep-space relay. Three crew, nine months on, and the coffee ran out."),
        Triple(PlaceKind.SHIP, Biome.SHIP, "Under way, between systems, and the manifest does not match the mass."),
        Triple(PlaceKind.SHIP, Biome.STATION, "Generation ship. The people aboard have stopped believing in the destination."),
        Triple(PlaceKind.ASTEROID, Biome.MOONSCAPE, "A rock with a docking clamp and somebody's whole life bolted to it."),
        Triple(PlaceKind.ASTEROID, Biome.CAVERN, "Mined hollow, then lived in, then abandoned, then lived in again."),
        Triple(PlaceKind.RUIN, Biome.RUINS, "Somebody built well here. Nobody can agree who, or when they stopped."),
        Triple(PlaceKind.RUIN, Biome.BONEFIELD, "A city that was eaten. The street plan is still legible."),
        Triple(PlaceKind.WILDS, Biome.FOREST, "Unclaimed, unmapped, and the survey drones never came back."),
        Triple(PlaceKind.WILDS, Biome.WASTELAND, "Post-everything. The ruins have had time to become scenery."),
        Triple(PlaceKind.WILDS, Biome.GARDEN, "A garden with no house attached, and it is still being tended."),
        Triple(PlaceKind.ANOMALY, Biome.VORTEX_SHORE, "Time does not run evenly here. Watch your own watch."),
        Triple(PlaceKind.ANOMALY, Biome.MIRROR, "Everything is duplicated, one second late, and slightly wrong."),
        Triple(PlaceKind.POCKET, Biome.LIBRARY, "A folded space with a door at each end and far too many shelves."),
        Triple(PlaceKind.POCKET, Biome.GARDEN, "A pocket dimension somebody made for one afternoon and then forgot."),
        Triple(PlaceKind.PLANET, Biome.CLOUD_SEA, "No surface. Just decks, floating, and a very long way down."),
        Triple(PlaceKind.PLANET, Biome.GAS_PLATFORM, "A refinery platform in the upper atmosphere of something enormous."),
        Triple(PlaceKind.HISTORIC, Biome.ROMAN, "A place people will write about later, on the day itself."),
        Triple(PlaceKind.HISTORIC, Biome.MEDIEVAL, "A town on the day the messenger arrives."),
        Triple(PlaceKind.HISTORIC, Biome.VICTORIAN, "Industry, empire, and a discovery nobody is ready for."),
        Triple(PlaceKind.HISTORIC, Biome.PREHISTORIC, "Before writing. Before agreement. Before almost everything.")
    )

    /** How many places are grown to top up the hand-written half. */
    private const val PROCEDURAL_COUNT = 1150

    val all: List<Destination> by lazy { build() }

    val canonical: List<Destination> by lazy { all.filter { it.canonical } }

    /** Index for quick lookup by id. */
    private val byId: Map<Int, Destination> by lazy { all.associateBy { it.id } }

    fun byId(id: Int): Destination = byId[id] ?: all[0]

    val size: Int get() = all.size

    private fun build(): List<Destination> {
        val out = ArrayList<Destination>(PROCEDURAL_COUNT + 200)
        var id = 0

        for (raw in CURATED.trim().lines()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val f = line.split('|')
            if (f.size < 8) continue
            val kind = runCatching { PlaceKind.valueOf(f[1]) }.getOrDefault(PlaceKind.PLANET)
            val biome = Biome.byName(f[2])
            out.add(
                Destination(
                    id = id++,
                    name = f[0],
                    kind = kind,
                    biome = biome,
                    system = f[3],
                    faction = f[4],
                    fromYear = f[5].toLongOrNull() ?: -1000L,
                    toYear = f[6].toLongOrNull() ?: 3000L,
                    blurb = f[7],
                    canonical = true,
                    seed = Rng.seedOf(f[0])
                )
            )
        }

        // Grow the rest. Fixed seed => the same catalogue on every device, forever.
        val rng = Rng(0x7A5D15L)
        repeat(PROCEDURAL_COUNT) {
            val t = rng.pick(PROC_TEMPLATES)
            val kind = t.first
            val biome = t.second
            val name = when (kind) {
                PlaceKind.SHIP -> Names.ship(rng)
                PlaceKind.STATION -> Names.station(rng)
                PlaceKind.CITY, PlaceKind.HISTORIC -> Names.city(rng)
                PlaceKind.ASTEROID -> "${Names.planet(rng)} Fragment ${rng.range(2, 400)}"
                PlaceKind.RUIN -> "Ruins of ${Names.planet(rng)}"
                PlaceKind.WILDS -> "${Names.planet(rng)} Wilds"
                PlaceKind.ANOMALY -> "${Names.planet(rng)} Anomaly"
                PlaceKind.POCKET -> "The ${Names.city(rng)} Fold"
                PlaceKind.MOON -> "${Names.planet(rng)} ${rng.pick(arrayOf("Minor", "II", "III", "IV", "Moon", "Companion"))}"
                PlaceKind.COLONY -> "${Names.city(rng)} Colony"
                else -> Names.planet(rng)
            }
            // Give each place a lifespan somewhere on the great long line.
            val (from, to) = lifespan(rng, kind)
            out.add(
                Destination(
                    id = id++,
                    name = name,
                    kind = kind,
                    biome = biome,
                    system = Names.system(rng),
                    faction = if (rng.chance(0.22f)) "None" else Names.faction(rng),
                    fromYear = from,
                    toYear = to,
                    blurb = t.third,
                    canonical = false,
                    seed = Rng.seedOf(name.hashCode().toLong(), id.toLong())
                )
            )
        }
        return out
    }

    private fun lifespan(rng: Rng, kind: PlaceKind): Pair<Long, Long> {
        // Buckets spread across deep past, human history, near future, far future.
        return when (rng.nextInt(10)) {
            0 -> { val s = -rng.range(60_000_000, 900_000_000).toLong(); s to s + rng.range(1_000_000, 40_000_000) }
            1 -> { val s = -rng.range(4_000, 200_000).toLong(); s to s + rng.range(500, 40_000) }
            2, 3 -> { val s = rng.range(-3000, 1900).toLong(); s to s + rng.range(80, 2200) }
            4, 5 -> { val s = rng.range(1900, 3400).toLong(); s to s + rng.range(60, 900) }
            6, 7 -> { val s = rng.range(3000, 90_000).toLong(); s to s + rng.range(200, 20_000) }
            8 -> { val s = rng.range(100_000, 9_000_000).toLong(); s to s + rng.range(5_000, 900_000) }
            else -> {
                val s = when (kind) {
                    PlaceKind.ANOMALY, PlaceKind.POCKET -> -13_000_000_000L
                    else -> rng.range(10_000_000, 2_000_000_000).toLong()
                }
                s to s + rng.range(1_000_000, 900_000_000).toLong()
            }
        }
    }

    /** Search by name, system or faction. Cheap enough to run per keystroke. */
    fun search(query: String, limit: Int = 60): List<Destination> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return all.take(limit)
        val out = ArrayList<Destination>(limit)
        for (d in all) {
            if (d.name.lowercase().contains(q) ||
                d.system.lowercase().contains(q) ||
                d.faction.lowercase().contains(q) ||
                d.kind.label.lowercase().contains(q) ||
                d.biome.label.lowercase().contains(q)
            ) {
                out.add(d)
                if (out.size >= limit) break
            }
        }
        return out
    }

    /** A place the ship could plausibly drift to when the coordinates are left blank. */
    fun random(rng: Rng): Destination = all[rng.nextInt(all.size)]

    /** A place that actually exists at the given year — for the randomiser. */
    fun randomAlive(rng: Rng, year: Long): Destination {
        repeat(200) {
            val d = all[rng.nextInt(all.size)]
            if (d.existsAt(year)) return d
        }
        return random(rng)
    }
}
