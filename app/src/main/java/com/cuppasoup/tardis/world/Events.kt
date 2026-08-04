package com.cuppasoup.tardis.world

import com.cuppasoup.tardis.core.Rng

/**
 * Something happening while you are standing there.
 *
 * Events are the reason to get out of the ship. Each one has a place and a
 * moment: walk into the marker before the clock runs out and you have witnessed
 * it, and it goes in the journal in your handwriting rather than the ship's.
 */
class SceneEvent(
    val title: String,
    val detail: String,
    val x: Int,
    val y: Int,
    /** Seconds after arrival that it begins. */
    val startsAt: Float,
    val duration: Float,
    val fixedPoint: Boolean,
    val rarity: Int
) {
    var witnessed = false
    var announced = false

    fun active(elapsed: Float): Boolean = elapsed >= startsAt && elapsed <= startsAt + duration
    fun over(elapsed: Float): Boolean = elapsed > startsAt + duration
}

object Events {

    /** title | detail | minTech | maxTech | needsPeople | rarity */
    private const val GENERIC = """
A ship comes down|Something enters the atmosphere too fast and lands badly over the ridge.|0|10|0|1
First light|The local star clears the horizon and the whole colour of the place changes at once.|0|10|0|1
Migration|Ten thousand somethings cross overhead in one continuous shape.|0|6|0|2
The market opens|Shutters go up, arguments start, and somebody is already overcharging.|2|8|1|1
A funeral|The whole settlement walks the same road, quietly, carrying one of their own.|1|9|1|2
A wedding|Two families who have not spoken in a generation are managing to be polite.|1|9|1|2
The harvest|Everyone who can hold a tool is in the fields and nobody will stop to talk.|1|6|1|1
A storm front|The sky goes the wrong colour and the air pressure drops through the floor.|0|10|0|1
Aurora|Charged particles hit the upper atmosphere and the whole sky ripples.|0|10|0|2
Meteor shower|Somebody's asteroid belt, arriving in pieces, beautifully.|0|10|0|2
An eclipse|A moon crosses the star and every animal in earshot stops talking at once.|0|10|0|2
The tide goes out|Further than it should. Much further. It will come back all at once.|0|10|0|3
Groundquake|The ground moves in a long slow wave and everything unsecured falls over.|0|10|0|2
A trial|Somebody is being judged in public, and the crowd has already decided.|2|9|1|2
Riot|A grievance that has been building for a decade finds a door to kick in.|3|9|1|3
A parade|Uniforms, noise, and a flag that will not exist in a hundred years.|3|9|1|2
The bell rings|Every bell in the settlement, at once, and nobody will say what for.|2|6|1|3
Shift change|The whole workforce turns over in six minutes with no words exchanged.|6|10|1|1
A launch|Something enormous leaves the ground on a column of fire.|6|10|1|2
Reactor test|The lights dim across the whole settlement and then come back too bright.|7|10|1|2
Blackout|Every light dies. It takes eleven minutes for anyone to fix it.|6|10|1|2
Quarantine drill|Doors seal, alarms sound, and everyone moves like they have done it before.|7|10|1|2
Broadcast|A public address that the whole population stops to listen to.|5|10|1|1
Salvage crew arrives|Somebody has come to take the useful bits of this place away.|5|10|0|2
The diggers find something|A work crew stops. Word spreads. Nobody goes back to work.|1|9|1|3
Weather control failure|The managed climate slips and it rains indoors.|8|10|1|3
A judgement from orbit|Something in high orbit fires once, precisely, at something else.|7|10|0|4
The lights come on|A settlement gets electricity for the first time and stays up all night for it.|5|6|1|3
A birth|A crowd waiting outside a doorway, and then the sound everybody was waiting for.|0|10|1|2
Ice calving|A shelf the size of a district lets go into the water.|0|10|0|3
Geyser field erupts|Forty vents go up together in a line, on a schedule nobody has worked out.|0|10|0|3
Bloom|Every plant for miles flowers on the same afternoon, once a century.|0|8|0|4
Spore fall|The air fills with drifting light and everyone puts on a mask without hurrying.|0|10|0|2
Whale-fall|Something enormous and long-dead settles out of the upper atmosphere.|0|10|0|4
Sandstorm arrival|The horizon becomes a wall and the settlement closes itself like a fist.|0|10|0|2
A duel|Two people, an old argument, and a circle of onlookers who will not intervene.|1|7|1|3
The archive burns|Somebody's entire written history, going up, and a queue passing buckets.|2|7|1|4
Contact|A ship none of them recognise sets down and the doors do not open for a long time.|3|8|1|4
Evacuation|The settlement is leaving. All of it. Today.|4|10|1|3
Return|Somebody comes home after so long that nobody recognises them.|1|10|1|3
The machines stop|Everything automated halts simultaneously and the silence is enormous.|8|10|1|3
Signal from the deep|A repeating transmission from somewhere there should be nothing.|6|10|0|4
Time slip|A minute repeats. Only you notice, and that is the unsettling bit.|0|10|0|5
A crack in the wall|A thin split in the air with light behind it that is the wrong shape.|0|10|0|5
Something is not there|A building everybody remembers is gone, and only you find that strange.|0|10|1|5
The stars go out|One at a time, from the east, and then back on again.|0|10|0|5
"""

    /** destination | year | title | detail — moments pinned to a place and a date. */
    private const val FIXED = """
Pompeii|79|Volcano Day|Vesuvius goes, the sky fills with ash, and this one cannot be changed. Not by anyone.
RMS Titanic|1912|The iceberg|Twenty-three forty. Starboard side. Everybody on deck is about to change their mind about the night.
Tranquility Base|1969|One small step|Six hundred million people watching a grainy picture of a man on a ladder.
Krakatoa|1883|The loudest sound|The island removes itself. You will hear it for the rest of your life.
Great Fire of London|1666|Pudding Lane|A bakery, a dry September, and a Lord Mayor who thought it would keep.
The Blitz|1941|The all-clear|Sirens down, dust settling, and a child in a gas mask standing in the road.
Earth's Last Day|5000000000|The sun expands|The Earth burns while an audience on Platform One is served drinks.
Malcassairo|100000000000000|Utopia|The last rocket lights and everyone aboard believes in where it is going.
Event One|-13800000000|The beginning|Everything that will ever exist, in one place, for one instant, extremely bright.
Logopolis|1981|The CVE opens|The murmuring stops. The universe notices immediately.
Trenzalore|3400000|The fall|The last battle of the last Time Lord, at a place he was told he could not go.
Demons Run|5100|Demons run|An army turns and runs when a good man goes to war. Nobody is proud of any of it.
Skaro|-500|The neutron war|Five hundred years of it end in one afternoon and the survivors go underground.
Mondas|1986|The return|A planet nobody expected comes back for its twin, and it is far too cold aboard.
Satellite Five|200100|Floor five hundred|The temperature on the top floor rises, and the news changes for everyone below.
The Library|5100|Silence in the library|Four thousand and twenty-two people saved, and every shadow suddenly has two.
Bowie Base One|2059|The Flood|A fixed point, and a base commander who knows exactly what she has to do.
Platform One|5000000000|Earthdeath|Sunfilters down, and the audience applauds a planet.
Arcadia|3400000|The fall of Arcadia|The second city, and the day everyone stops saying it will hold.
Vulcan|2020|The capsule opens|Something buried in the mercury swamps for centuries is brought inside and switched on.
"""

    private data class Generic(
        val title: String, val detail: String, val minTech: Int, val maxTech: Int,
        val needsPeople: Boolean, val rarity: Int
    )

    private val generics: List<Generic> by lazy {
        GENERIC.trim().lines().mapNotNull { raw ->
            val f = raw.trim().split('|')
            if (f.size < 6) null else Generic(
                f[0], f[1], f[2].toIntOrNull() ?: 0, f[3].toIntOrNull() ?: 10,
                (f[4].toIntOrNull() ?: 0) == 1, f[5].toIntOrNull() ?: 1
            )
        }
    }

    private data class Fixed(val place: String, val year: Long, val title: String, val detail: String)

    private val fixed: List<Fixed> by lazy {
        FIXED.trim().lines().mapNotNull { raw ->
            val f = raw.trim().split('|')
            if (f.size < 4) null else Fixed(f[0], f[1].toLongOrNull() ?: 0L, f[2], f[3])
        }
    }

    /** Total distinct things that can be witnessed, for the journal's counter. */
    val archetypeCount: Int get() = generics.size + fixed.size

    fun forScene(
        rng: Rng, dest: Destination, year: Long, era: Era, tech: Int, occupancy: Float
    ): MutableList<SceneEvent> {
        val out = ArrayList<SceneEvent>()
        val half = WorldGen.SIZE / 2

        // A fixed point takes priority and always fires.
        for (f in fixed) {
            if (f.place == dest.name && closeEnough(year, f.year)) {
                out.add(
                    SceneEvent(
                        title = f.title, detail = f.detail,
                        x = half + rng.range(-16, 16), y = half + rng.range(-16, 16),
                        startsAt = rng.nextFloat(12f, 40f), duration = 90f,
                        fixedPoint = true, rarity = 5
                    )
                )
            }
        }

        val hasPeople = occupancy > 0.1f
        val pool = generics.filter {
            tech >= it.minTech && tech <= it.maxTech && (!it.needsPeople || hasPeople)
        }
        if (pool.isEmpty()) return out

        val count = rng.range(1, 3) + (if (occupancy > 0.6f) 1 else 0)
        repeat(count) {
            // Rare events are rare.
            val g = rng.weighted(pool) { 1f / it.rarity }
            if (out.any { e -> e.title == g.title }) return@repeat
            out.add(
                SceneEvent(
                    title = g.title, detail = g.detail,
                    x = half + rng.range(-40, 40), y = half + rng.range(-40, 40),
                    startsAt = rng.nextFloat(8f, 150f), duration = rng.nextFloat(45f, 120f),
                    fixedPoint = false, rarity = g.rarity
                )
            )
        }
        return out
    }

    /** Fixed points are dates, not instants — turning up in the right year counts. */
    private fun closeEnough(year: Long, target: Long): Boolean {
        val tol = when {
            kotlin.math.abs(target) > 1_000_000_000L -> 500_000_000L
            kotlin.math.abs(target) > 1_000_000L -> 100_000L
            kotlin.math.abs(target) > 10_000L -> 200L
            else -> 1L
        }
        return kotlin.math.abs(year - target) <= tol
    }
}
