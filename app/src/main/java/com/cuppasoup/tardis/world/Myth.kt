package com.cuppasoup.tardis.world

import com.cuppasoup.tardis.core.Rng
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max

/**
 * What a place remembers about a blue box.
 *
 * You land. People see you. You leave. Then you come back four hundred years
 * later and there is a shrine, or a warning carved into a lintel, or a
 * children's rhyme, or a dismissive footnote in a proper academic history — and
 * whichever of those it is depends on how many times you were seen, how long
 * the story has had to travel, and how sceptical the century is.
 *
 * Nothing else in the game causes this. Only you.
 */
class MythRecord(
    val destId: Int,
    var sightings: Int = 0,
    /** Earliest year in which the ship was seen here. */
    var firstSeenYear: Long = Long.MAX_VALUE,
    var lastSeenYear: Long = Long.MIN_VALUE,
    var strand: Int = -1,
    /** Years at which sightings happened, capped — used to date the legends. */
    val seenYears: MutableList<Long> = ArrayList()
) {
    fun record(year: Long, rng: Rng) {
        sightings++
        if (year < firstSeenYear) firstSeenYear = year
        if (year > lastSeenYear) lastSeenYear = year
        if (strand < 0) strand = rng.nextInt(Myths.STRANDS.size)
        if (seenYears.size < 64) seenYears.add(year)
    }
}

object Myths {

    /** The shape a legend takes. Picked once per place and then it sticks. */
    val STRANDS = arrayOf(
        Strand(
            "The Blue Sanctuary",
            "a shelter that appears for those with nowhere left to go",
            "The Door That Waits", "the Kindly Box", "the Standing Blue"
        ),
        Strand(
            "The Box That Takes",
            "a blue door that opens once and takes whoever answers it",
            "The Taking Door", "the Hollow Blue", "the Quiet Thief"
        ),
        Strand(
            "The Pilgrim's Door",
            "a threshold that is holy, and walking through it is a journey nobody returns from unchanged",
            "The Threshold", "the Blue Gate", "the Pilgrim Door"
        ),
        Strand(
            "The Storm Herald",
            "a blue box that arrives just before the worst day, and is gone by the morning after",
            "The Warning", "the Storm Box", "the Last Blue Thing"
        ),
        Strand(
            "The Physician",
            "a stranger who steps out of a blue cupboard, fixes what is broken, and refuses payment",
            "The Mender", "the Blue Physician", "the One Who Fixes"
        ),
        Strand(
            "The Watcher",
            "something that stands at the edge of the settlement and does not move for a hundred years",
            "The Sentinel", "the Standing Thing", "the Blue Watchman"
        ),
        Strand(
            "The Trickster",
            "a box that is not a box, run by somebody who lies constantly and is always right",
            "The Liar's Cupboard", "the Blue Trick", "the Wrong Box"
        ),
        Strand(
            "The Lantern",
            "a light on top of a blue pillar that means help is coming and has always meant that",
            "The Lamp", "the Blue Beacon", "the Light That Comes"
        ),
        Strand(
            "The Impossible House",
            "a dwelling with more rooms inside than the outside can account for",
            "The Deeper Room", "the Folded House", "the Bigger Inside"
        ),
        Strand(
            "The Judge",
            "a blue booth that appears when a wrong is done and is gone when it is answered for",
            "The Reckoning Box", "the Blue Assize", "the Weighing Door"
        ),
        Strand(
            "The Ancestor",
            "a shrine to somebody who came before writing and left a blue mark on everything since",
            "The First Visitor", "the Old Blue", "the One Before"
        ),
        Strand(
            "The Rumour",
            "an anecdote that will not go away no matter how many times it is checked",
            "The Persistent Story", "the Blue Report", "the Thing People Say"
        )
    )

    class Strand(val name: String, val premise: String, val altA: String, val altB: String, val altC: String)

    /**
     * How strongly the legend is present in a given year.
     *
     * Zero before the first sighting — you cannot be famous before you arrive.
     * After that it grows with the number of sightings and with the centuries
     * the story has had to spread, and it is damped hard in sceptical eras.
     */
    fun levelAt(rec: MythRecord?, year: Long, tech: Int): Int {
        if (rec == null || rec.sightings <= 0) return 0
        if (year <= rec.firstSeenYear) return 0
        val gap = (year - rec.firstSeenYear).toDouble()
        // Stories need time. A decade does little; a millennium does a lot.
        val spread = ln(1.0 + gap / 30.0).coerceAtLeast(0.0)
        var level = (rec.sightings * 3.2 * spread * 0.55).toInt()
        // A sceptical, well-documented century files it away rather than carving it.
        level = when {
            tech >= 9 -> level / 5
            tech >= 7 -> level / 3
            tech >= 5 -> (level * 2) / 3
            tech <= 2 -> (level * 3) / 2
            else -> level
        }
        return level.coerceIn(0, 60)
    }

    /** The paragraph the journal shows for a place at a moment. */
    fun describe(rec: MythRecord?, dest: Destination, year: Long, tech: Int, rng: Rng): String {
        val level = levelAt(rec, year, tech)
        if (rec == null || rec.sightings == 0) {
            return "Nobody on ${dest.name} has ever seen the ship. Whatever they believe in here, you are not part of it yet."
        }
        if (year <= rec.firstSeenYear) {
            return "You have been seen on ${dest.name}, but not yet. In this year the story has not started. " +
                "Its first telling is ${Era.formatYear(rec.firstSeenYear)}."
        }
        val strand = STRANDS[rec.strand.coerceIn(0, STRANDS.size - 1)]
        val name = rng.pick(arrayOf(strand.altA, strand.altB, strand.altC))
        val gapYears = year - rec.firstSeenYear
        val age = ageWord(gapYears)

        val core = "On ${dest.name} they tell of ${strand.premise}. Locally it is called $name."

        val strength = when {
            level == 0 -> "The story has not taken. One or two people half-remember something, and are not sure they were awake."
            level < 4 -> "It is a small story, told badly, by people who heard it from someone who heard it."
            level < 10 -> "It is a proper local story now. Children know the shape of it and adults change the subject."
            level < 20 -> "It has become a custom. There are marks cut into doorframes and a night in the year set aside for it."
            level < 34 -> "It is a religion in all but the paperwork. There are shrines, an order of some sort, and an argument about doctrine."
            else -> "It is the founding myth of this place. The calendar is anchored to it. There is a building at the centre of town and it is blue."
        }

        val register = when {
            tech >= 9 -> "The current era has it fully catalogued: cross-referenced, statistically dismissed, and quietly maintained on a list that nobody deletes."
            tech >= 7 -> "This century treats it as folklore with an unexplained residue — three separate committees have looked into it and none of them enjoyed the experience."
            tech >= 5 -> "The newspapers of the period run it every few years as a curiosity, always with the same engraving and always slightly wrong."
            tech >= 3 -> "The scribes have it in the margins, in a smaller hand than the rest, which is how you can tell they believed it."
            else -> "It is not written anywhere. It does not need to be. Everyone here has known it since before they could speak."
        }

        val timing = "$age since the first sighting, and the ship has been seen here ${rec.sightings} " +
            (if (rec.sightings == 1) "time" else "times") + "."

        return "$core\n\n$strength\n\n$register\n\n$timing"
    }

    /** A one-line rumour an NPC can say to you in the street. */
    fun rumour(rec: MythRecord?, year: Long, tech: Int, rng: Rng): String? {
        val level = levelAt(rec, year, tech)
        if (level <= 0) return null
        val strand = STRANDS[(rec?.strand ?: 0).coerceIn(0, STRANDS.size - 1)]
        val name = rng.pick(arrayOf(strand.altA, strand.altB, strand.altC))
        val lines = when {
            level < 6 -> arrayOf(
                "My grandmother saw something like that. Nobody believed her.",
                "There's a story about a blue door. Probably nothing.",
                "You're the second person this month to ask about $name.",
                "Don't. Just don't ask about that here."
            )
            level < 18 -> arrayOf(
                "$name. Everyone knows it. Not everyone will say it.",
                "We leave the light on for it. Habit, mostly.",
                "You'll want the old road if you're looking for where it stood.",
                "It's the wrong time of year for that question."
            )
            level < 34 -> arrayOf(
                "You've come for $name. Of course you have.",
                "The shrine's up the hill. Take something with you. They'll expect it.",
                "My family has kept the door painted for nine generations.",
                "It comes back. That's the whole of the teaching, really."
            )
            else -> arrayOf(
                "You stand in front of it and you ask. That's all there is to it.",
                "$name is why this town is here. Everything else came after.",
                "We count the years from it. What year do you count from?",
                "You look like the pictures. That's — no. Sorry. Never mind."
            )
        }
        return rng.pick(lines)
    }

    private fun ageWord(gap: Long): String {
        val a = abs(gap)
        return when {
            a >= 1_000_000_000L -> "Something like ${a / 1_000_000_000L} billion years"
            a >= 1_000_000L -> "About ${a / 1_000_000L} million years"
            a >= 10_000L -> "Some ${a / 1000L} thousand years"
            a >= 1000L -> "${a / 100L * 100L} years or so"
            a >= 100L -> "$a years"
            a >= 10L -> "$a years"
            a >= 2L -> "Only $a years"
            else -> "Barely a year"
        }
    }

    /** Would the locals notice the ship at all? Empty worlds keep their secrets. */
    fun witnessChance(occupancy: Float, tech: Int): Float {
        if (occupancy <= 0.02f) return 0f
        return (0.25f + occupancy * 0.55f + tech * 0.02f).coerceIn(0f, 0.95f)
    }

    fun mythLevelForScene(rec: MythRecord?, year: Long, tech: Int): Int = levelAt(rec, year, tech)

    /** Total number of legends the player has started, for the journal counter. */
    fun startedCount(records: Collection<MythRecord>): Int = records.count { it.sightings > 0 }

    fun strongestStrand(records: Collection<MythRecord>): String? {
        val best = records.filter { it.sightings > 0 }.maxByOrNull { it.sightings } ?: return null
        return STRANDS[best.strand.coerceIn(0, STRANDS.size - 1)].name
    }

    fun totalSightings(records: Collection<MythRecord>): Int = records.sumOf { max(0, it.sightings) }
}
