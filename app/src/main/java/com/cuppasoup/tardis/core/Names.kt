package com.cuppasoup.tardis.core

/**
 * Syllable-driven name generation. Everything is seeded, so a world called
 * "Threxidon Beta" is called that forever, on every device, for every player.
 */
object Names {

    private val PLANET_HEAD = arrayOf(
        "Ka", "Skar", "Tel", "Mon", "Gall", "Vor", "Ax", "Del", "Thra", "Zan", "Kri", "Lo", "Pel", "Sol",
        "Ur", "Mal", "Ves", "Tor", "Quin", "Dra", "Neb", "Hal", "Cyr", "Orr", "Ith", "Bal", "Xen", "Tir",
        "Ser", "Vand", "Grel", "Ony", "Pyr", "Ast", "Lum", "Hesp", "Cald", "Mor", "Rhen", "Sab", "Tyr",
        "Ul", "Vex", "Wynd", "Yar", "Zeph", "Aur", "Bry", "Cor", "Dun", "Eos", "Fal", "Gith", "Hor",
        "Ind", "Jor", "Kel", "Lan", "Mir", "Nul", "Oth", "Prax", "Quor", "Rav", "Syl", "Thal", "Umb",
        "Var", "Wex", "Xan", "Ylo", "Zir", "Ach", "Bel", "Cass", "Drav", "Elu", "Fen", "Gorm", "Hyx",
        "Isk", "Jael", "Kron", "Lyr", "Mek", "Nym", "Oss", "Pand", "Quel", "Rix", "Stro", "Trev", "Ulth",
        "Volm", "Wraith", "Xer", "Yal", "Zub", "Arth", "Bex", "Cad", "Dorn", "Emb"
    )

    private val PLANET_MID = arrayOf(
        "a", "o", "e", "i", "u", "an", "el", "or", "ir", "us", "ia", "ae", "yo", "ur", "il", "ar",
        "en", "os", "yn", "av", "ul", "im", "ec", "ath", "oth", "ess", "ond", "arr", "ell", "ott"
    )

    private val PLANET_TAIL = arrayOf(
        "os", "us", "ia", "on", "ar", "ex", "is", "or", "an", "el", "ith", "ax", "un", "ys", "ok",
        "ai", "eth", "ux", "il", "ad", "ur", "ome", "ara", "ine", "ova", "ico", "aal", "ien", "ryx",
        "dor", "mir", "gan", "tep", "vus", "zir", "lyn", "phon", "trum", "grad", "heim", "wyn"
    )

    private val PLANET_SUFFIX = arrayOf(
        "", "", "", "", "", "", " Prime", " Minor", " Major", " Beta", " Alpha", " Gamma", " Delta",
        " Secundus", " Tertius", " IV", " V", " VII", " IX", " XII", " Reach", " Rise", " Fall",
        " Ascendant", " Remnant", " Anew"
    )

    private val CITY_HEAD = arrayOf(
        "Arc", "Bel", "Cald", "Dun", "Ely", "Fen", "Gorse", "Hal", "Ith", "Jav", "Kes", "Lud", "Mar",
        "Nor", "Ost", "Per", "Quill", "Ryd", "Stan", "Thorn", "Ulla", "Vell", "Wark", "Yew", "Zel",
        "Bright", "Cinder", "Deep", "East", "Far", "Grey", "High", "Iron", "Low", "New", "Old",
        "Rain", "Salt", "Storm", "Under", "White", "Wind", "Ash", "Copper", "Glass", "Quiet"
    )

    private val CITY_TAIL = arrayOf(
        "hold", "gate", "moor", "burn", "fell", "haven", "reach", "mere", "combe", "stead", "wick",
        "port", "march", "cross", "vale", "spire", "keep", "watch", "rest", "market", "run", "ford",
        "barrow", "hollow", "landing", "terrace", "quarter", "row", "yard", "arcade", "junction"
    )

    private val SHIP_PREFIX = arrayOf(
        "SS", "HMS", "ISS", "GSV", "TSV", "CSS", "NCV", "MSV", "The", "Free Trader", "Hauler",
        "Ark", "Pilgrim Vessel", "Survey Craft", "Lifeboat"
    )

    private val SHIP_NAME = arrayOf(
        "Madame de Pompadour", "Bright Star", "Long Patience", "Reasonable Doubt", "Slow Amber",
        "Wandering Fen", "Ninth Hour", "Iron Kestrel", "Quiet Departure", "Salt of Morning",
        "Half-Remembered", "Winter Anchor", "Gravitas", "Persistent Question", "Cold Argument",
        "Last Tuesday", "Pale Horizon", "Kindly Meant", "Terminus Bound", "Unlikely Arrival",
        "Bell of Thanet", "Perihelion", "Ceaseless", "Dead Reckoning", "Small Mercies",
        "Grand Recursion", "Thin Ice", "Broad Daylight", "Second Guess", "Nothing Urgent",
        "Marrowbone", "Cassiopeia's Regret", "Anvil of Days", "Threadbare", "Copper Kettle",
        "Loose Thread", "Fair Warning", "Blunt Instrument", "Soft Landing", "Hard Vacuum",
        "Emissary", "Widening Gyre", "Errant", "Foundling", "Tallow Lamp", "Nine of Swords"
    )

    private val STATION_NAME = arrayOf(
        "Relay", "Beacon", "Waystation", "Anchorage", "Platform", "Hub", "Outpost", "Depot",
        "Habitat", "Spindle", "Terminal", "Refuge", "Drydock", "Array", "Nexus", "Halt"
    )

    private val STAR_NAME = arrayOf(
        "Kasterborous", "Mutter's Spiral", "Isop Galaxy", "Seventh Galaxy", "Ninth System",
        "Cygnus Reach", "Andromeda Fringe", "The Rift Belt", "Scutum Arm", "Tau Ceti Deep",
        "Perseus Verge", "Draconis Shoal", "Coalsack Deeps", "Helical Cluster", "Veil Nebula",
        "Lagoon Drift", "Pillar Country", "Sagittarian Shelf", "Orion Spur", "Norma Arm",
        "The Long Dark", "Sunless Reach", "Ember Cluster", "Bootes Void Edge", "Antares Wash",
        "Threefold Cluster", "Barnard Chain", "Hydra Fields", "Auriga Belt", "Fornax Trail",
        "Lyra Shallows", "Circinus Whorl", "Vela Remnant", "Carina Rift", "Cepheid Ladder",
        "Ophiuchus Sink", "Serpens Cauda", "Monoceros Ring", "Puppis Drift", "Cetus Hollow"
    )

    private val FACTION = arrayOf(
        "Free Colonists", "Mining Guild", "Terran Federation", "Earth Empire", "Shadow Proclamation",
        "The Silence", "Judoon Corps", "Sontaran Battle Fleet", "Rutan Host", "Draconian Realm",
        "Ice Warrior Clans", "Cyber Legions", "Dalek Expeditionary Wing", "Time Agency",
        "Corporate Concordat", "Monastic Order", "Nomad Convoy", "Salvage Cartel", "Cloister Watch",
        "Church of the Papal Mainframe", "Silurian Hibernation Council", "Zygon Sleeper Cell",
        "Vinvocci Salvage", "Ood Operations Remnant", "Sisterhood of Karn", "Alliance of Worlds",
        "Slitheen Family Trust", "Weeping Silence", "Great Vampire Cult", "Osiran Remnant",
        "Nestene Vanguard", "Kraal Survey", "Chelonian Empire", "Wirrn Swarm", "Voord Enclave",
        "Menoptra Flight", "Chameleon Tours", "Gubbage Cone Collective", "Usurian Company",
        "Lakertyan Council", "Tetrap Roost", "Krynoid Bloom", "Vervoid Grove", "Haemovore Tide",
        "Nimon Herd", "Mandrel Pack", "Zarbi Hive", "Solonian Mutant Kin", "Argolin Consortium",
        "Foamasi Delegation", "Tractator Colony", "Terileptil Refuge", "Marshmen", "Kinda Circle",
        "Trion Exiles", "Rills", "Optera", "Xeraphin Composite", "Malmooth Conglomeration",
        "Adipose Industries", "Vespiform Hive", "Racnoss Web", "Carrionite Coven", "Pyrovile Legion",
        "Sycorax Warcamp", "Krillitane Flock", "Gelth Gaseous Refugees", "Jagaroth Remnant",
        "Fendahl Cult", "Rani's Concern", "Master's Interest", "Faction Paradox", "None"
    )

    private val FIRST = arrayOf(
        "Ada", "Bram", "Cass", "Dorn", "Ely", "Fitz", "Gwen", "Hal", "Ines", "Jaro", "Kit", "Lira",
        "Mox", "Nell", "Osric", "Petra", "Quill", "Rowan", "Sable", "Tam", "Ulla", "Vex", "Wren",
        "Xia", "Yuri", "Zell", "Beatrix", "Corin", "Delphine", "Emrys", "Fara", "Gideon", "Hester",
        "Isolde", "Jonas", "Keziah", "Lucian", "Maud", "Nero", "Ottoline", "Piers", "Quennel",
        "Rosalind", "Silas", "Thea", "Ursa", "Verity", "Waverly", "Xanthe", "Yolanda", "Zephrine",
        "Arik", "Bel", "Cadi", "Doran", "Esk", "Farin", "Gale", "Hux", "Ivo", "Jen", "Kova", "Lem",
        "Mira", "Nix", "Orin", "Pol", "Rhea", "Sten", "Tova", "Urs", "Vela", "Wist", "Yann", "Zora"
    )

    private val LAST = arrayOf(
        "Ashcroft", "Bellweather", "Cordwainer", "Dray", "Ellinghurst", "Fairweather", "Gantry",
        "Holloway", "Ingot", "Jessop", "Kettlewell", "Larkin", "Merridew", "Nightingale", "Oakley",
        "Pemberton", "Quarrie", "Redfern", "Stallard", "Thistlewood", "Underhill", "Vance",
        "Waterhouse", "Yardley", "Zennor", "Marrow", "Crane", "Quick", "Salter", "Bramble",
        "Hollis", "Vellum", "Cinderby", "Threlfall", "Grimsditch", "Postlethwaite", "Ravensworth",
        "Ilkeston", "Fenwick", "Dunlop", "Cobb", "Askew", "Brightwell", "Chastain", "Dunmore",
        "Ferrers", "Glasswright", "Harrowgate", "Ivorson", "Joule", "Kestrel", "Lockhart"
    )

    private val TITLE = arrayOf(
        "Doctor", "Professor", "Captain", "Sergeant", "Brigadier", "Curator", "Archivist",
        "Magistrate", "Envoy", "Chancellor", "Cardinal", "Warden", "Ranger", "Prospector",
        "Innkeeper", "Priest", "Scribe", "Herald", "Quartermaster", "Steward", "Surveyor",
        "Engineer", "Physician", "Pilot", "Marshal", "Vendor", "Chronicler", "Watchkeeper"
    )

    fun planet(rng: Rng): String {
        val sb = StringBuilder()
        sb.append(rng.pick(PLANET_HEAD))
        if (rng.chance(0.55f)) sb.append(rng.pick(PLANET_MID))
        sb.append(rng.pick(PLANET_TAIL))
        sb.append(rng.pick(PLANET_SUFFIX))
        return sb.toString()
    }

    fun city(rng: Rng): String {
        return if (rng.chance(0.3f)) {
            rng.pick(CITY_HEAD) + " " + rng.pick(arrayOf("Cross", "End", "Bar", "Gate", "Quay", "Wharf", "Steps"))
        } else {
            rng.pick(CITY_HEAD) + rng.pick(CITY_TAIL)
        }
    }

    fun ship(rng: Rng): String = rng.pick(SHIP_PREFIX) + " " + rng.pick(SHIP_NAME)

    fun station(rng: Rng): String {
        val n = rng.pick(STATION_NAME)
        return when (rng.nextInt(3)) {
            0 -> "$n ${rng.range(2, 989)}"
            1 -> "${rng.pick(CITY_HEAD)} $n"
            else -> "$n of ${rng.pick(PLANET_HEAD)}${rng.pick(PLANET_TAIL)}"
        }
    }

    fun system(rng: Rng): String = rng.pick(STAR_NAME)

    fun faction(rng: Rng): String = rng.pick(FACTION)

    fun person(rng: Rng): String {
        return if (rng.chance(0.25f)) "${rng.pick(TITLE)} ${rng.pick(LAST)}"
        else "${rng.pick(FIRST)} ${rng.pick(LAST)}"
    }

    fun role(rng: Rng): String = rng.pick(TITLE)

    /** Reads a set of TARDIS-style spatial coordinates back as text. */
    fun coordinates(seed: Long): String {
        val r = Rng(seed)
        val a = r.range(0, 9)
        val b = r.range(0, 9)
        val c = r.range(0, 9)
        val d = r.range(0, 9)
        val g = r.range(0, 9)
        val h = r.range(0, 9)
        return "$a$b$c-$d$g$h"
    }
}
