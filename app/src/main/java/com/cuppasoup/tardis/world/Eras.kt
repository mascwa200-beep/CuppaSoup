package com.cuppasoup.tardis.world

import com.cuppasoup.tardis.core.Rng
import kotlin.math.abs

/**
 * A single settable point on the temporal dial.
 *
 * [tech] is what the era actually looks like on the ground — 0 is flint, 10 is
 * a civilisation that has stopped needing objects. The renderer reads it, the
 * crowd generator reads it, and the myth system reads it hardest of all: a
 * blue box seen by people at tech 2 becomes a god, at tech 6 a conspiracy,
 * and at tech 9 a footnote somebody already checked.
 */
data class Era(
    val id: Int,
    val year: Long,
    val band: String,
    val tech: Int,
    val mood: String
) {
    val label: String get() = "$band — ${formatYear(year)}"
    val shortLabel: String get() = formatYear(year)

    companion object {
        fun formatYear(y: Long): String {
            val a = abs(y)
            return when {
                a >= 1_000_000_000_000L -> "${trim(y / 1_000_000_000_000.0)} trillion ${suffix(y)}"
                a >= 1_000_000_000L -> "${trim(y / 1_000_000_000.0)} billion ${suffix(y)}"
                a >= 1_000_000L -> "${trim(y / 1_000_000.0)} million ${suffix(y)}"
                a >= 10_000L -> "${fmtGrouped(a)} ${suffix(y)}"
                y < 0 -> "$a BC"
                else -> "AD $y"
            }
        }

        private fun suffix(y: Long): String = if (y < 0) "BC" else "AD"

        private fun trim(v: Double): String {
            val a = abs(v)
            // Enough significant figures that consecutive steps stay distinct —
            // a band running in 10-million-year steps was printing "13.8
            // billion BC" for every single entry.
            val s = when {
                a >= 100 -> String.format("%.1f", a)
                a >= 10 -> String.format("%.2f", a)
                else -> String.format("%.3f", a)
            }
            return s.trimEnd('0').trimEnd('.').ifEmpty { "0" }
        }

        private fun fmtGrouped(v: Long): String {
            val s = v.toString()
            val sb = StringBuilder()
            for ((i, c) in s.withIndex()) {
                if (i > 0 && (s.length - i) % 3 == 0) sb.append(',')
                sb.append(c)
            }
            return sb.toString()
        }
    }
}

object Eras {

    // band | from | to | step | tech | mood
    private data class Band(
        val label: String, val from: Long, val to: Long, val step: Long,
        val tech: Int, val mood: String
    )

    private val BANDS = listOf(
        Band("The First Light", -13_800_000_000L, -13_700_000_000L, 10_000_000L, 0, "Everything is hot and nothing has anywhere to be."),
        Band("The Dark Ages of the Cosmos", -13_700_000_000L, -13_000_000_000L, 50_000_000L, 0, "No stars yet. Just gas, cooling, and patience."),
        Band("First Stars", -13_000_000_000L, -12_000_000_000L, 100_000_000L, 0, "The first furnaces light. Everything heavier than helium starts here."),
        Band("Galaxy Formation", -12_000_000_000L, -9_000_000_000L, 200_000_000L, 0, "Great slow collisions. The spiral is being drawn."),
        Band("The Old Time", -9_000_000_000L, -5_000_000_000L, 250_000_000L, 10, "Before the Time Lords wrote the laws down. Things were allowed."),
        Band("Formation of Sol", -5_000_000_000L, -4_000_000_000L, 100_000_000L, 0, "A disc of rubble deciding to be planets."),
        Band("Hadean", -4_000_000_000L, -3_800_000_000L, 25_000_000L, 0, "Molten, bombarded, and not remotely ready for visitors."),
        Band("Archean", -3_800_000_000L, -2_500_000_000L, 100_000_000L, 0, "Warm shallow water and the first things that copy themselves."),
        Band("Proterozoic", -2_500_000_000L, -541_000_000L, 100_000_000L, 0, "Oxygen arrives and poisons almost everything that made it."),
        Band("Cambrian", -541_000_000L, -485_000_000L, 5_000_000L, 0, "Everything invents eyes at once and immediately regrets it."),
        Band("Ordovician", -485_000_000L, -443_000_000L, 4_000_000L, 0, "Shallow seas, coral, and the first stumble onto land."),
        Band("Silurian Dominion", -443_000_000L, -419_000_000L, 2_000_000L, 6, "The reptile civilisation, in the warm, before the sky changed."),
        Band("Devonian", -419_000_000L, -359_000_000L, 4_000_000L, 0, "Fish with ambitions. Forests, first draft."),
        Band("Carboniferous", -359_000_000L, -299_000_000L, 4_000_000L, 0, "Too much oxygen. The insects have taken full advantage."),
        Band("Permian", -299_000_000L, -252_000_000L, 3_000_000L, 0, "One supercontinent, and the worst extinction that ever happened, ahead."),
        Band("Triassic", -252_000_000L, -201_000_000L, 3_000_000L, 0, "Recovery. Everything is small and nervous and getting bigger."),
        Band("Jurassic", -201_000_000L, -145_000_000L, 3_000_000L, 0, "Warm, green, loud, and the scale of things is genuinely upsetting."),
        Band("Cretaceous", -145_000_000L, -66_000_000L, 3_000_000L, 0, "Flowers appear. So do bees. And it ends very suddenly."),
        Band("Paleogene", -66_000_000L, -23_000_000L, 2_000_000L, 0, "After the rock. Small warm things inherit everything."),
        Band("Neogene", -23_000_000L, -2_600_000L, 1_000_000L, 0, "Grass spreads, apes descend, the world dries out."),
        Band("Pleistocene", -2_600_000L, -12_000L, 50_000L, 1, "Ice comes and goes eleven times. Somebody starts drawing on walls."),
        Band("The Long Thaw", -12_000L, -9_000L, 100L, 1, "The ice pulls back. The rivers change their minds. Everyone follows the herds."),
        Band("Neolithic", -9_000L, -3_300L, 100L, 1, "Seeds, fences, pots, and the invention of owning things."),
        Band("Bronze Age", -3_300L, -1_200L, 50L, 2, "Cities, kings, tax records, and the first bureaucratic complaint letters."),
        Band("Iron Age", -1_200L, -500L, 25L, 2, "Cheaper metal, bigger armies, and a great deal of hill fort."),
        Band("Classical Antiquity", -500L, 476L, 10L, 3, "Marble, philosophy, plumbing, and an empire that thinks it is permanent."),
        Band("Early Medieval", 476L, 1000L, 10L, 2, "Fewer roads, smaller ambitions, and monks copying everything by hand."),
        Band("High Medieval", 1000L, 1350L, 5L, 3, "Cathedrals, guilds, crusades, and a plague arriving by ship."),
        Band("Late Medieval", 1350L, 1500L, 5L, 3, "Half of everyone is dead and wages have never been better."),
        Band("Renaissance", 1500L, 1650L, 5L, 4, "Perspective, printing, gunpowder, and a lot of ceilings."),
        Band("Age of Sail", 1650L, 1780L, 2L, 4, "Charts, scurvy, empire, and money moving faster than news."),
        Band("Industrial Revolution", 1780L, 1860L, 2L, 5, "Steam, soot, mills, and the timetable as a form of government."),
        Band("Victorian Era", 1860L, 1901L, 1L, 5, "Gaslight, telegraph, séances, and confidence that will not survive the century."),
        Band("Edwardian", 1901L, 1914L, 1L, 5, "The last long summer, in retrospect."),
        Band("The Great War", 1914L, 1918L, 1L, 5, "Wire and mud and a generation posted overseas."),
        Band("Interwar", 1918L, 1939L, 1L, 6, "Radio, cinema, jazz, and a bill coming due."),
        Band("The Second War", 1939L, 1945L, 1L, 6, "Blackout, rationing, and physics being asked terrible questions."),
        Band("Post-War", 1945L, 1963L, 1L, 6, "Concrete, penicillin, and a sky suddenly full of things."),
        Band("The Space Age", 1963L, 1990L, 1L, 6, "Transistors, moon landings, and a very great deal of orange."),
        Band("Late Twentieth Century", 1990L, 2005L, 1L, 7, "Modems, mobile phones, and the last of the analogue."),
        Band("Contemporary", 2005L, 2035L, 1L, 7, "Everyone is carrying a camera and nobody has read the terms."),
        Band("Near Future", 2035L, 2100L, 1L, 7, "Weather with a grudge, and cities learning to swim."),
        Band("The Consolidation", 2100L, 2200L, 2L, 8, "Orbital industry, arcologies, and the first proper colonies."),
        Band("First Expansion", 2200L, 2400L, 5L, 8, "Sublight ships, generation ark contracts, and terrible corporate law."),
        Band("Second Expansion", 2400L, 2800L, 10L, 8, "Faster ships, worse borders, and the Draconian question."),
        Band("The Federation Era", 2800L, 3500L, 10L, 8, "Treaties, trisilicate, and delegates who dislike each other formally."),
        Band("Empire Rising", 3500L, 4500L, 25L, 9, "Earth's second empire, and the tolls on every jump point."),
        Band("The Great Boom", 4500L, 6000L, 25L, 9, "Cheap travel, mass migration, and a hundred worlds a decade."),
        Band("The Silence Years", 6000L, 12000L, 100L, 9, "Records thin out. Something is editing the archives."),
        Band("Post-Empire", 12000L, 30000L, 250L, 9, "Successor states, salvage, and very good ruins."),
        Band("The Solar Flares", 30000L, 60000L, 500L, 8, "Earth is uninhabitable and everyone has been asleep for ages."),
        Band("The Return", 60000L, 200000L, 1000L, 9, "People come back to a world that has forgotten them entirely."),
        Band("The Fourth Empire", 200000L, 1000000L, 5000L, 9, "News management as a state religion. Floor five hundred is very warm."),
        Band("Deep Future", 1000000L, 10000000L, 50000L, 9, "Human is a broad word by now and getting broader."),
        Band("The Diaspora", 10000000L, 500000000L, 2500000L, 10, "The species is scattered past counting and past recognising."),
        Band("Solar Twilight", 500000000L, 5000000000L, 50000000L, 10, "The sun swells. Earth is a heritage property with a preservation trust."),
        Band("After Earth", 5000000000L, 100000000000L, 1000000000L, 10, "New Earth, and the ones after that, and the habit of naming them."),
        Band("The Long Cooling", 100000000000L, 10000000000000L, 200000000000L, 10, "Star formation is finished. What is lit stays lit for a while."),
        Band("The End of Time", 10000000000000L, 100000000000000L, 2000000000000L, 10, "Utopia. The last of everyone, and something waiting past the door.")
    )

    val all: List<Era> by lazy { build() }

    val size: Int get() = all.size

    private fun build(): List<Era> {
        val out = ArrayList<Era>(6000)
        var id = 0
        for (b in BANDS) {
            var y = b.from
            while (y < b.to) {
                out.add(Era(id++, y, b.label, b.tech, b.mood))
                y += b.step
                // Guard against a band that would run away.
                if (out.size > 20000) break
            }
        }
        return out
    }

    /** The band description for any arbitrary year, including ones typed by hand. */
    fun bandFor(year: Long): Era {
        var best = all.first()
        for (b in BANDS) {
            if (year >= b.from && year < b.to) {
                return Era(-1, year, b.label, b.tech, b.mood)
            }
        }
        // Off the end of the table in either direction.
        return if (year < BANDS.first().from) Era(-1, year, "Before the First Light", 0, "There is no 'before'. You are here anyway.")
        else Era(-1, year, "Past the End", 10, "Nothing is left to happen and it is very quiet.").also { best = it }
    }

    fun techAt(year: Long): Int = bandFor(year).tech

    fun random(rng: Rng): Era = all[rng.nextInt(all.size)]

    fun search(query: String, limit: Int = 60): List<Era> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return all.take(limit)
        // A bare number jumps straight to that year.
        val asYear = q.replace(",", "").toLongOrNull()
        if (asYear != null) {
            val near = all.minByOrNull { abs(it.year - asYear) }
            val list = ArrayList<Era>()
            list.add(bandFor(asYear))
            if (near != null) list.add(near)
            return list
        }
        val out = ArrayList<Era>(limit)
        for (e in all) {
            if (e.band.lowercase().contains(q) || e.shortLabel.lowercase().contains(q)) {
                out.add(e)
                if (out.size >= limit) break
            }
        }
        return out
    }

    /** Distinct band names, for the era browser's first column. */
    val bandNames: List<String> by lazy { BANDS.map { it.label } }

    fun erasInBand(band: String): List<Era> = all.filter { it.band == band }
}
