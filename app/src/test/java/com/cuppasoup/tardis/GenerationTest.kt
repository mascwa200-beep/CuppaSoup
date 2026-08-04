package com.cuppasoup.tardis

import com.cuppasoup.tardis.core.Rng
import com.cuppasoup.tardis.tardis.DesktopTheme
import com.cuppasoup.tardis.tardis.InteriorGen
import com.cuppasoup.tardis.tardis.RoomKind
import com.cuppasoup.tardis.tardis.Tardis
import com.cuppasoup.tardis.world.Catalogue
import com.cuppasoup.tardis.world.Era
import com.cuppasoup.tardis.world.Eras
import com.cuppasoup.tardis.world.Events
import com.cuppasoup.tardis.world.MythRecord
import com.cuppasoup.tardis.world.Myths
import com.cuppasoup.tardis.world.TileMap
import com.cuppasoup.tardis.world.WorldGen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * These run on the JVM with no Android runtime, which is possible because all
 * the generation is plain Kotlin. They exist to answer the only questions that
 * actually matter for a procedural game: is there enough of it, and can you
 * walk around in what comes out?
 */
class GenerationTest {

    // ------------------------------------------------------------ catalogue

    @Test
    fun catalogueIsLargeEnough() {
        assertTrue("expected over 1000 destinations, got ${Catalogue.size}", Catalogue.size > 1000)
    }

    @Test
    fun catalogueIdsAreUniqueAndDense() {
        val ids = Catalogue.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(0, ids.min())
        assertEquals(Catalogue.size - 1, ids.max())
    }

    @Test
    fun curatedEntriesParsedCleanly() {
        val canon = Catalogue.canonical
        assertTrue("curated list looks too short: ${canon.size}", canon.size > 120)
        for (d in canon) {
            assertTrue("empty name in curated list", d.name.isNotBlank())
            assertTrue("${d.name} has no blurb", d.blurb.length > 10)
            assertTrue("${d.name} has an inverted lifespan", d.toYear >= d.fromYear)
        }
        // A few that must be present and correctly typed.
        assertNotNull(Catalogue.all.firstOrNull { it.name == "Gallifrey" })
        assertNotNull(Catalogue.all.firstOrNull { it.name == "Skaro" })
        assertNotNull(Catalogue.all.firstOrNull { it.name == "Pompeii" })
    }

    @Test
    fun catalogueIsStableAcrossReads() {
        val a = Catalogue.all.map { it.name }
        val b = Catalogue.all.map { it.name }
        assertEquals(a, b)
    }

    @Test
    fun searchFindsThingsBySeveralFields() {
        assertTrue(Catalogue.search("gallifrey").any { it.name == "Gallifrey" })
        assertTrue(Catalogue.search("kasterborous").isNotEmpty())
        assertTrue(Catalogue.search("dalek").isNotEmpty())
        assertTrue(Catalogue.search("zzzzqqqq").isEmpty())
    }

    // ----------------------------------------------------------------- eras

    @Test
    fun thousandsOfEras() {
        assertTrue("expected thousands of era presets, got ${Eras.size}", Eras.size >= 2000)
        assertTrue(Eras.bandNames.size >= 50)
    }

    @Test
    fun everyYearResolvesToABand() {
        val probes = longArrayOf(
            -13_800_000_000L, -300_000_000L, -5000L, -79L, 0L, 1066L, 1912L, 1969L, 2024L,
            5000L, 200_100L, 5_000_000_000L, 100_000_000_000_000L
        )
        for (y in probes) {
            val e = Eras.bandFor(y)
            assertTrue("no band for $y", e.band.isNotBlank())
            assertTrue("bad tech for $y", e.tech in 0..10)
        }
    }

    @Test
    fun yearFormattingReadsSensibly() {
        assertEquals("79 BC", Era.formatYear(-79))
        assertEquals("AD 1969", Era.formatYear(1969))
        assertTrue(Era.formatYear(5_000_000_000L).contains("billion"))
        assertTrue(Era.formatYear(-13_800_000_000L).contains("BC"))
    }

    // ------------------------------------------------------------ the world

    /** The nearest standable tile to a nominal point, matching the game's spawn logic. */
    private fun nearestOpen(map: TileMap, wx: Int, wy: Int): Pair<Int, Int> {
        if (map.walkable(wx, wy)) return wx to wy
        for (r in 1..12) {
            for (oy in -r..r) for (ox in -r..r) {
                if (maxOf(Math.abs(ox), Math.abs(oy)) != r) continue
                if (map.walkable(wx + ox, wy + oy)) return (wx + ox) to (wy + oy)
            }
        }
        return wx to wy
    }

    /** Flood fill from a start tile; returns the set of reachable tile indices. */
    private fun reachable(map: TileMap, sx: Int, sy: Int): BooleanArray {
        val seen = BooleanArray(map.size * map.size)
        if (!map.walkable(sx, sy)) return seen
        val stack = ArrayDeque<Int>()
        val start = sy * map.size + sx
        seen[start] = true
        stack.addLast(start)
        while (stack.isNotEmpty()) {
            val i = stack.removeLast()
            val x = i % map.size
            val y = i / map.size
            for (d in 0 until 4) {
                val nx = x + intArrayOf(1, -1, 0, 0)[d]
                val ny = y + intArrayOf(0, 0, 1, -1)[d]
                if (!map.inBounds(nx, ny)) continue
                val ni = ny * map.size + nx
                if (seen[ni] || !map.walkable(nx, ny)) continue
                seen[ni] = true
                stack.addLast(ni)
            }
        }
        return seen
    }

    @Test
    fun everyLandingIsOnStandableGroundWithRoomToMove() {
        val rng = Rng(20240804L)
        repeat(240) { n ->
            val dest = Catalogue.all[rng.nextInt(Catalogue.size)]
            // Mix of years inside and outside the destination's lifespan.
            val year = if (rng.bool()) {
                dest.fromYear + (rng.nextFloat() * (dest.toYear - dest.fromYear)).toLong()
            } else {
                rng.range(-4000, 4000).toLong()
            }
            val scene = WorldGen.generate(dest, year, rng.nextInt(50))
            val map = scene.map

            assertTrue(
                "landing tile not walkable on ${dest.name} (${dest.biome}) in $year",
                map.walkable(scene.landingX, scene.landingY)
            )

            // You must be able to actually go somewhere from where you land.
            val seen = reachable(map, scene.landingX, scene.landingY)
            val open = seen.count { it }
            assertTrue(
                "landing on ${dest.name} (${dest.biome}, $year) is boxed in: only $open tiles reachable",
                open >= 60
            )
        }
    }

    @Test
    fun actorsSpawnOnGroundTheyCanStandOn() {
        val rng = Rng(99L)
        repeat(60) {
            val dest = Catalogue.all[rng.nextInt(Catalogue.size)]
            val year = dest.fromYear + (dest.toYear - dest.fromYear) / 2
            val scene = WorldGen.generate(dest, year, 0)
            for (a in scene.actors) {
                assertTrue(
                    "actor spawned inside geometry on ${dest.name}",
                    scene.map.walkable(a.x.toInt(), a.y.toInt())
                )
            }
        }
    }

    @Test
    fun generationIsDeterministic() {
        val dest = Catalogue.all.first { it.name == "Skaro" }
        val a = WorldGen.generate(dest, 2000L, 3)
        val b = WorldGen.generate(dest, 2000L, 3)
        assertTrue(a.map.ground.contentEquals(b.map.ground))
        assertTrue(a.map.elev.contentEquals(b.map.elev))
        assertTrue(a.map.wall.contentEquals(b.map.wall))
        assertEquals(a.landingX, b.landingX)
        assertEquals(a.landingY, b.landingY)
        assertEquals(a.actors.size, b.actors.size)
    }

    @Test
    fun emptyErasProduceEmptyPlaces() {
        val dest = Catalogue.all.first { it.name == "Bowie Base One" }
        // Long before the base exists there should be nobody there.
        val scene = WorldGen.generate(dest, -50_000L, 0)
        assertEquals(0f, dest.occupancyAt(-50_000L))
        assertTrue("nobody should be here yet", scene.actors.none { it.role != "Wildlife" })
    }

    // ------------------------------------------------------------- the ship

    @Test
    fun interiorRoomsAreReachableFromTheConsole() {
        repeat(24) { wing ->
            val i = InteriorGen.generate(DesktopTheme.CORAL, wing % 4, 1234L + wing)
            val (sx, sy) = nearestOpen(i.map, i.consoleX, i.consoleY + 5)
            val seen = reachable(i.map, sx, sy)

            var reached = 0
            var total = 0
            for (r in i.rooms) {
                if (r.kind == RoomKind.CORRIDOR_JUNCTION) continue
                total++
                // A room counts as reached if any tile in it is.
                var ok = false
                outer@ for (y in r.y until r.y + r.h) {
                    for (x in r.x until r.x + r.w) {
                        if (seen[y * i.map.size + x]) { ok = true; break@outer }
                    }
                }
                if (ok) reached++
            }
            assertTrue("wing has no rooms", total > 8)
            assertTrue(
                "only $reached of $total rooms reachable in wing ${i.wing}",
                reached >= (total * 0.9f).toInt()
            )
        }
    }

    @Test
    fun consoleRoomHasItsFurnitureAndAWayOut() {
        val i = InteriorGen.generate(DesktopTheme.CORAL, 0, 777L)
        assertTrue("no exterior door in wing zero", i.doorX >= 0 && i.doorY >= 0)
        val (sx, sy) = nearestOpen(i.map, i.consoleX, i.consoleY + 5)
        assertTrue("spawn point is not standable", i.map.walkable(sx, sy))
        val seen = reachable(i.map, sx, sy)
        assertTrue("cannot reach the door", seen[i.doorY * i.map.size + i.doorX])
        assertTrue("cannot reach the way deeper in", seen[i.deeperY * i.map.size + i.deeperX])

        // The player must be able to get close enough to the column to use it.
        var closeAndOpen = false
        for (y in i.consoleY - 5..i.consoleY + 5) {
            for (x in i.consoleX - 5..i.consoleX + 5) {
                if (!i.map.inBounds(x, y) || !seen[y * i.map.size + x]) continue
                val dx = (x - i.consoleX).toFloat()
                val dy = (y - i.consoleY).toFloat()
                if (Math.sqrt((dx * dx + dy * dy).toDouble()) <= 4.5) closeAndOpen = true
            }
        }
        assertTrue("no reachable tile within range of the console", closeAndOpen)
    }

    @Test
    fun thereAreLotsOfKindsOfRoom() {
        assertTrue("expected 100+ room types, got ${RoomKind.entries.size}", RoomKind.entries.size >= 100)
        // Every wing should be a decent spread rather than the same six rooms.
        val kinds = HashSet<String>()
        repeat(12) { w -> InteriorGen.generate(DesktopTheme.CORAL, w, 5150L).rooms.forEach { kinds.add(it.kind.name) } }
        assertTrue("only ${kinds.size} distinct rooms across 12 wings", kinds.size >= 45)
    }

    // ------------------------------------------------------------- the myth

    @Test
    fun aLegendCannotPredateTheSighting() {
        val rec = MythRecord(0)
        rec.record(1000L, Rng(1L))
        assertEquals(0, Myths.levelAt(rec, 500L, 2))
        assertEquals(0, Myths.levelAt(rec, 1000L, 2))
        assertTrue(Myths.levelAt(rec, 100_000L, 2) > 0)
    }

    @Test
    fun legendsGrowWithTimeNotJustRepetition() {
        val once = MythRecord(0).apply { record(0L, Rng(1L)) }
        val soon = Myths.levelAt(once, 50L, 2)
        val later = Myths.levelAt(once, 50_000L, 2)
        assertTrue("time should build the story: $soon -> $later", later > soon)

        val many = MythRecord(0)
        repeat(6) { many.record(0L, Rng(1L)) }
        assertTrue(
            "more sightings should count for something",
            Myths.levelAt(many, 50_000L, 2) > Myths.levelAt(once, 50_000L, 2)
        )
    }

    @Test
    fun scepticalErasDampenTheLegend() {
        val rec = MythRecord(0)
        repeat(4) { rec.record(0L, Rng(7L)) }
        val bronze = Myths.levelAt(rec, 100_000L, 1)
        val modern = Myths.levelAt(rec, 100_000L, 9)
        assertTrue("a documented century should file it away: $bronze vs $modern", bronze > modern)
    }

    @Test
    fun mythTextChangesShapeWithTheCentury() {
        val dest = Catalogue.all.first { it.name == "Peladon" }
        val rec = MythRecord(dest.id)
        repeat(3) { rec.record(0L, Rng(3L)) }
        val early = Myths.describe(rec, dest, 40_000L, 1, Rng(1L))
        val late = Myths.describe(rec, dest, 40_000L, 9, Rng(1L))
        assertTrue(early.isNotBlank() && late.isNotBlank())
        assertTrue("register should differ by era", early != late)

        val unseen = Myths.describe(null, dest, 1000L, 3, Rng(1L))
        assertTrue(unseen.contains("has ever seen"))
    }

    // ------------------------------------------------------------- the ship

    @Test
    fun timeTravelCostsMoreThanSpaceTravel() {
        val t = Tardis()
        val shortHop = t.costOf(2000L, 2001L, sameDest = true)
        val longHop = t.costOf(2000L, 500_000_000L, sameDest = true)
        assertTrue("a jump across 500 million years should cost more", longHop > shortHop * 2)
        assertTrue("costs must stay in range", longHop <= 96f && shortHop >= 2f)

        val sameWorld = t.costOf(2000L, 2001L, sameDest = true)
        val elsewhere = t.costOf(2000L, 2001L, sameDest = false)
        assertTrue(elsewhere > sameWorld)
    }

    @Test
    fun jettisoningARoomAlwaysYieldsFuel() {
        val t = Tardis()
        t.artron = 0f
        val gain = t.jettison()
        assertTrue(gain > 0f)
        t.refuel(gain)
        assertTrue("should be able to fly again after jettisoning", t.artron > 0f)
        assertEquals(1, t.roomsJettisoned)
    }

    @Test
    fun eventsExistForEveryTechLevel() {
        val rng = Rng(4242L)
        for (tech in 0..10) {
            val dest = Catalogue.all[rng.nextInt(Catalogue.size)]
            val era = Eras.bandFor(2000L)
            val events = Events.forScene(rng, dest, 2000L, era, tech, 0.8f)
            assertTrue("no events available at tech $tech", events.isNotEmpty())
        }
        assertTrue(Events.archetypeCount > 50)
    }

    @Test
    fun fixedPointsFireOnTheirOwnDate() {
        val rng = Rng(11L)
        val pompeii = Catalogue.all.first { it.name == "Pompeii" }
        val era = Eras.bandFor(79L)
        val onTheDay = Events.forScene(rng, pompeii, 79L, era, 3, 1f)
        assertTrue("Volcano Day should fire in 79", onTheDay.any { it.fixedPoint })

        val centuriesEarly = Events.forScene(rng, pompeii, -400L, Eras.bandFor(-400L), 3, 1f)
        assertTrue("it should not fire in the wrong century", centuriesEarly.none { it.fixedPoint })
    }
}
