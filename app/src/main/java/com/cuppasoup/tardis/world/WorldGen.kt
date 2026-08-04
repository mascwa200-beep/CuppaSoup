package com.cuppasoup.tardis.world

import com.cuppasoup.tardis.core.Names
import com.cuppasoup.tardis.core.Noise
import com.cuppasoup.tardis.core.Rng
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class Weather(val label: String) {
    CLEAR("Clear"), OVERCAST("Overcast"), RAIN("Rain"), STORM("Storm"), SNOW("Snow"),
    FOG("Fog"), ASHFALL("Ashfall"), DUST("Dust Storm"), SPORES("Spore Drift"), NONE("Still Air")
}

class Actor(
    var x: Float,
    var y: Float,
    val name: String,
    val role: String,
    val kind: ActorKind,
    val tint: Int,
    val seed: Long
) {
    var dx = 0f
    var dy = 0f
    var facing = 0
    var wanderTimer = 0f
    var homeX = x
    var homeY = y
    var said: String = ""
    var sayTimer = 0f
    var noticedBox = false
}

enum class ActorKind { HUMANOID, ROBOT, BEAST, FLOATER, TALL, SMALL }

/** One generated patch of somewhere, ready to walk around in. */
class Scene(
    val map: TileMap,
    val destination: Destination,
    val year: Long,
    val era: Era,
    val weather: Weather,
    val timeOfDay: Float,
    val actors: MutableList<Actor>,
    val landingX: Int,
    val landingY: Int,
    val events: MutableList<SceneEvent>,
    val mythSightings: Int,
    val indoors: Boolean
) {
    var elapsed = 0f
    val biome: Biome get() = destination.biome
}

object WorldGen {

    const val SIZE = 132

    /** Ceiling on the fraction of tiles that may carry a blocking prop. */
    private const val MAX_BLOCKING = 0.32f

    /** Minimum tiles that must be walkable from the landing point. */
    private const val MIN_OPEN_AREA = 900

    fun generate(dest: Destination, year: Long, mythLevel: Int, extraSeed: Long = 0L): Scene {
        val era = Eras.bandFor(year)
        val seed = Rng.seedOf(dest.seed, year / erasGranularity(year), extraSeed)
        val rng = Rng(seed)
        val map = TileMap(SIZE)
        val biome = dest.biome
        val occupancy = dest.occupancyAt(year)
        val tech = effectiveTech(dest, era, occupancy)

        val weather = pickWeather(rng, biome)
        val timeOfDay = rng.nextFloat()

        if (biome.indoors) {
            buildInterior(map, rng, biome, tech)
        } else {
            buildTerrain(map, rng, biome, seed)
            scatterNature(map, rng, biome, seed)
            if (occupancy > 0.05f) {
                buildSettlement(map, rng, biome, tech, occupancy)
            }
            if (occupancy < 0.4f && rng.chance(0.45f)) {
                scatterRuins(map, rng, biome)
            }
        }

        // Somewhere sensible to put the ship down: flat, clear, near the middle.
        val (lx, ly) = findLanding(map, rng)

        placeMythMarks(map, rng, mythLevel, tech, lx, ly)
        openUpLanding(map, lx, ly)

        map.bakeShade()

        val actors = ArrayList<Actor>()
        populate(actors, map, rng, dest, era, tech, occupancy, lx, ly)

        val events = Events.forScene(rng, dest, year, era, tech, occupancy)

        return Scene(
            map = map,
            destination = dest,
            year = year,
            era = era,
            weather = weather,
            timeOfDay = timeOfDay,
            actors = actors,
            landingX = lx,
            landingY = ly,
            events = events,
            mythSightings = mythLevel,
            indoors = biome.indoors
        )
    }

    /**
     * How finely time is sliced for regeneration. Land twice in the same minute
     * of the Bronze Age and you get the same village; come back a century later
     * and it has moved on.
     */
    private fun erasGranularity(year: Long): Long = when {
        abs(year) > 1_000_000L -> 100_000L
        abs(year) > 10_000L -> 500L
        else -> 5L
    }

    private fun effectiveTech(dest: Destination, era: Era, occupancy: Float): Int {
        if (occupancy <= 0.05f) return 0
        var t = era.tech
        // A station or a starship is advanced whenever it is.
        when (dest.kind) {
            PlaceKind.STATION, PlaceKind.SHIP -> t = max(t, 8)
            PlaceKind.RUIN -> t = max(0, t - 3)
            PlaceKind.WILDS -> t = max(0, t - 4)
            else -> {}
        }
        when (dest.biome) {
            Biome.NEON_CITY -> t = max(t, 8)
            Biome.METAL_CITY -> t = max(t, 7)
            Biome.VICTORIAN -> t = 5
            Biome.MEDIEVAL -> t = 3
            Biome.ROMAN -> t = 3
            Biome.PREHISTORIC -> t = 0
            Biome.STATION, Biome.SHIP -> t = max(t, 8)
            else -> {}
        }
        return t.coerceIn(0, 10)
    }

    private fun pickWeather(rng: Rng, biome: Biome): Weather = when (biome) {
        Biome.ICE, Biome.TUNDRA -> rng.pick(arrayOf(Weather.SNOW, Weather.SNOW, Weather.CLEAR, Weather.FOG, Weather.STORM))
        Biome.DESERT, Biome.SALT_FLATS -> rng.pick(arrayOf(Weather.CLEAR, Weather.CLEAR, Weather.DUST, Weather.OVERCAST))
        Biome.VOLCANIC, Biome.ASHLAND -> rng.pick(arrayOf(Weather.ASHFALL, Weather.ASHFALL, Weather.OVERCAST, Weather.CLEAR))
        Biome.SWAMP, Biome.JUNGLE -> rng.pick(arrayOf(Weather.RAIN, Weather.FOG, Weather.OVERCAST, Weather.CLEAR))
        Biome.FUNGAL -> rng.pick(arrayOf(Weather.SPORES, Weather.SPORES, Weather.FOG, Weather.OVERCAST))
        Biome.MOONSCAPE, Biome.STATION, Biome.SHIP, Biome.LIBRARY, Biome.CAVERN -> Weather.NONE
        Biome.VICTORIAN -> rng.pick(arrayOf(Weather.FOG, Weather.RAIN, Weather.OVERCAST, Weather.OVERCAST))
        else -> rng.pick(arrayOf(Weather.CLEAR, Weather.CLEAR, Weather.OVERCAST, Weather.RAIN, Weather.FOG))
    }

    // ---------------------------------------------------------------- terrain

    private fun buildTerrain(map: TileMap, rng: Rng, biome: Biome, seed: Long) {
        val s = map.size
        val scale = 0.035f + biome.roughness * 0.02f
        val relief = 4f + biome.roughness * 26f
        val moistSalt = seed + 4242L

        for (y in 0 until s) {
            for (x in 0 until s) {
                val fx = x * scale
                val fy = y * scale
                var h = Noise.fbm(fx, fy, seed, 5)
                if (biome.roughness > 0.6f) {
                    h = h * 0.55f + Noise.ridged(fx * 0.7f, fy * 0.7f, seed + 99L, 4) * 0.45f
                }
                // Pull the edges of the patch down a touch so it reads as a bowl,
                // which keeps the player from wandering to a hard border.
                val edge = edgeFalloff(x, y, s)
                val e = ((h * relief) * edge).toInt().coerceIn(0, 55)
                map.setElev(x, y, e)

                val moist = Noise.fbm(fx * 1.6f, fy * 1.6f, moistSalt, 3)
                map.setGround(x, y, groundFor(biome, h, moist, e))
                map.tint[map.idx(x, y)] = (Rng.hash01(x, y, seed) * 255f).toInt().toByte()
            }
        }

        // Water fills the lowest ground on worlds that have any.
        if (hasWater(biome)) {
            val level = waterLevel(biome)
            for (y in 0 until s) for (x in 0 until s) {
                if (map.elevAt(x, y) <= level) {
                    map.setGround(x, y, if (biome == Biome.VOLCANIC) Ground.LAVA else Ground.WATER)
                }
            }
        }
    }

    private fun edgeFalloff(x: Int, y: Int, s: Int): Float {
        val m = 14
        val dx = min(x, s - 1 - x)
        val dy = min(y, s - 1 - y)
        val d = min(dx, dy)
        return if (d >= m) 1f else 0.35f + 0.65f * (d.toFloat() / m)
    }

    private fun hasWater(b: Biome): Boolean = when (b) {
        Biome.MOONSCAPE, Biome.SALT_FLATS, Biome.GLASS, Biome.CLOUD_SEA, Biome.STATION,
        Biome.SHIP, Biome.LIBRARY, Biome.GAS_PLATFORM -> false
        else -> true
    }

    private fun waterLevel(b: Biome): Int = when (b) {
        Biome.SHALLOWS -> 6
        Biome.SWAMP -> 4
        Biome.VOLCANIC -> 2
        Biome.DESERT, Biome.ASHLAND, Biome.WASTELAND -> 0
        Biome.ICE -> 3
        else -> 2
    }

    private fun groundFor(b: Biome, h: Float, moist: Float, elev: Int): Ground {
        val high = h > 0.72f
        val low = h < 0.3f
        return when (b) {
            Biome.GRASSLAND, Biome.MEADOW -> if (high) Ground.ROCK else if (moist > 0.6f) Ground.TALL_GRASS else Ground.GRASS
            Biome.FOREST -> if (high) Ground.ROCK else if (moist > 0.55f) Ground.MOSS else Ground.SOIL
            Biome.JUNGLE -> if (moist > 0.5f) Ground.MOSS else Ground.SOIL
            Biome.DESERT -> if (high) Ground.ROCK else Ground.SAND
            Biome.SALT_FLATS -> if (moist > 0.7f) Ground.GRAVEL else Ground.SALT
            Biome.ASHLAND -> if (high) Ground.ROCK else Ground.ASH
            Biome.VOLCANIC -> if (high) Ground.ROCK else if (low) Ground.LAVA else Ground.ASH
            Biome.TUNDRA -> if (high) Ground.ROCK else if (moist > 0.6f) Ground.MUD else Ground.GRAVEL
            Biome.ICE -> if (high) Ground.ICE else Ground.SNOW
            Biome.SWAMP -> if (moist > 0.5f) Ground.MUD else Ground.TALL_GRASS
            Biome.SHALLOWS -> if (high) Ground.ROCK else Ground.SAND
            Biome.CRYSTAL -> if (high) Ground.CRYSTAL else Ground.GRAVEL
            Biome.FUNGAL -> if (moist > 0.5f) Ground.FUNGUS else Ground.SOIL
            Biome.MOONSCAPE -> if (high) Ground.ROCK else Ground.GRAVEL
            Biome.TOXIC -> if (moist > 0.6f) Ground.MUD else Ground.SOIL
            Biome.BONEFIELD -> if (moist > 0.65f) Ground.BONE else Ground.SAND
            Biome.GLASS -> if (high) Ground.ROCK else Ground.GLASSED
            Biome.CLOUD_SEA -> Ground.PLATED
            Biome.CORAL -> if (high) Ground.ROCK else Ground.SAND
            Biome.NEON_CITY, Biome.METAL_CITY -> if (moist > 0.75f) Ground.GRATE else Ground.PAVING
            Biome.VICTORIAN -> if (moist > 0.7f) Ground.COBBLE else Ground.PAVING
            Biome.MEDIEVAL -> if (moist > 0.6f) Ground.COBBLE else Ground.SOIL
            Biome.ROMAN -> if (moist > 0.55f) Ground.PAVING else Ground.SOIL
            Biome.PREHISTORIC -> if (moist > 0.55f) Ground.TALL_GRASS else Ground.SOIL
            Biome.RUINS -> if (high) Ground.RUBBLE else Ground.GRAVEL
            Biome.WASTELAND -> if (moist > 0.7f) Ground.SOIL else Ground.GRAVEL
            Biome.GARDEN -> if (moist > 0.5f) Ground.GRASS else Ground.PAVING
            Biome.VORTEX_SHORE -> if (high) Ground.CRYSTAL else Ground.GLASSED
            Biome.MIRROR -> Ground.GLASSED
            Biome.GAS_PLATFORM -> Ground.PLATED
            else -> Ground.SOIL
        }
    }

    private fun scatterNature(map: TileMap, rng: Rng, biome: Biome, seed: Long) {
        val s = map.size
        val treeProp = when (biome) {
            Biome.FOREST, Biome.GRASSLAND, Biome.MEADOW, Biome.GARDEN -> Prop.TREE
            Biome.TUNDRA -> Prop.PINE
            Biome.JUNGLE, Biome.CORAL -> Prop.PALM
            Biome.FUNGAL -> Prop.FUNGUS_CAP
            Biome.SWAMP -> Prop.DEAD_TREE
            Biome.PREHISTORIC -> Prop.ALIEN_TREE
            Biome.WASTELAND, Biome.ASHLAND, Biome.RUINS -> Prop.DEAD_TREE
            else -> Prop.ALIEN_TREE
        }
        val rockProp = when (biome) {
            Biome.CRYSTAL, Biome.VORTEX_SHORE -> Prop.CRYSTAL_SPIRE
            Biome.ICE -> Prop.ICE_SPUR
            Biome.CAVERN -> Prop.STALAGMITE
            Biome.BONEFIELD -> Prop.RIBCAGE
            else -> Prop.BOULDER
        }

        for (y in 2 until s - 2) {
            for (x in 2 until s - 2) {
                if (!map.walkable(x, y)) continue
                val g = map.groundAt(x, y)
                if (g == Ground.WATER || g == Ground.LAVA) continue
                val n = Rng.hash01(x, y, seed + 7717L)
                // Clumping: trees prefer to be near other trees.
                val clump = Noise.fbm(x * 0.06f, y * 0.06f, seed + 313L, 3)
                var density = biome.treeDensity * (0.35f + clump * 1.6f)
                var rocks = biome.rockDensity
                // Random blocking placement stops percolating somewhere around
                // 0.4 occupancy, and a jungle at full clump was well past it —
                // which walled the player into a pocket of a few dozen tiles.
                val blocking = density + rocks
                if (blocking > MAX_BLOCKING) {
                    val k = MAX_BLOCKING / blocking
                    density *= k
                    rocks *= k
                }
                when {
                    n < density -> map.setProp(x, y, treeProp)
                    n < density + rocks -> map.setProp(x, y, rockProp)
                    n < density + rocks + 0.035f -> map.setProp(
                        x, y,
                        when (biome) {
                            Biome.SWAMP, Biome.SHALLOWS -> Prop.REEDS
                            Biome.BONEFIELD -> Prop.BONE_PILE
                            Biome.FUNGAL -> Prop.SPORE_POD
                            Biome.VOLCANIC -> Prop.LAVA_VENT
                            Biome.MOONSCAPE, Biome.GLASS -> Prop.ROCK_SMALL
                            else -> Prop.BUSH
                        }
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------ settlements

    private fun buildSettlement(map: TileMap, rng: Rng, biome: Biome, tech: Int, occupancy: Float) {
        val s = map.size
        val palette = architecture(biome, tech)
        val buildingCount = ((6 + tech * 3) * occupancy).toInt().coerceIn(2, 46)

        // Lay a road spine through the middle, then branch off it.
        val roadGround = palette.road
        val cx = s / 2
        val cy = s / 2
        carveRoad(map, cx, 6, cx, s - 7, roadGround, if (tech >= 5) 3 else 2)
        carveRoad(map, 6, cy, s - 7, cy, roadGround, if (tech >= 5) 3 else 2)
        repeat(2 + tech / 3) {
            val a = rng.range(14, s - 15)
            if (rng.bool()) carveRoad(map, 8, a, s - 9, a, roadGround, 2)
            else carveRoad(map, a, 8, a, s - 9, roadGround, 2)
        }

        val placed = ArrayList<IntArray>()
        var attempts = 0
        while (placed.size < buildingCount && attempts < buildingCount * 24) {
            attempts++
            val bw = rng.range(palette.minSize, palette.maxSize)
            val bh = rng.range(palette.minSize, palette.maxSize)
            val bx = rng.range(8, s - 9 - bw)
            val by = rng.range(8, s - 9 - bh)
            if (!areaClear(map, bx - 2, by - 2, bw + 4, bh + 4, placed)) continue
            // Buildings want to be near a road, not on top of one.
            if (!nearRoad(map, bx, by, bw, bh, roadGround)) continue
            buildBuilding(map, rng, bx, by, bw, bh, palette, tech)
            placed.add(intArrayOf(bx, by, bw, bh))
        }

        // Street furniture along the roads.
        val furnishChance = 0.02f + tech * 0.004f
        for (y in 4 until s - 4) for (x in 4 until s - 4) {
            if (map.groundAt(x, y) != roadGround) continue
            if (map.propAt(x, y) != Prop.NONE) continue
            if (!rng.chance(furnishChance)) continue
            val p = when {
                tech >= 8 -> rng.pick(arrayOf(Prop.HOLO_SIGN, Prop.NEON_SIGN, Prop.BOLLARD, Prop.VENT, Prop.CONDUIT, Prop.TERMINAL))
                tech >= 5 -> rng.pick(arrayOf(Prop.LAMP_POST, Prop.BENCH, Prop.STREET_SIGN, Prop.BOLLARD, Prop.PLANT_POT))
                tech >= 2 -> rng.pick(arrayOf(Prop.TORCH, Prop.WELL, Prop.CART, Prop.MARKET_STALL, Prop.SIGNPOST, Prop.BRAZIER))
                else -> rng.pick(arrayOf(Prop.CAMPFIRE, Prop.SIGNPOST, Prop.BONE_PILE))
            }
            // Set it beside the road rather than in it.
            val ox = x + rng.range(-1, 1)
            val oy = y + rng.range(-1, 1)
            if (map.walkable(ox, oy) && map.groundAt(ox, oy) != roadGround) map.setProp(ox, oy, p)
        }
    }

    private class Arch(
        val wall: Wall,
        val floor: Ground,
        val road: Ground,
        val minSize: Int,
        val maxSize: Int,
        val interiorProps: Array<Prop>
    )

    private fun architecture(biome: Biome, tech: Int): Arch = when {
        tech <= 1 -> Arch(Wall.WOOD, Ground.SOIL, Ground.TRACK, 4, 7, arrayOf(Prop.CAMPFIRE, Prop.BED, Prop.CRATE_OPEN, Prop.BONE_PILE))
        tech <= 3 -> Arch(Wall.STONE, Ground.WOOD_FLOOR, Ground.COBBLE, 5, 10, arrayOf(Prop.TABLE, Prop.CHAIR, Prop.BED, Prop.BARREL, Prop.LOOM, Prop.ANVIL, Prop.TORCH))
        tech <= 5 -> Arch(Wall.BRICK, Ground.WOOD_FLOOR, Ground.COBBLE, 6, 12, arrayOf(Prop.TABLE, Prop.CHAIR, Prop.BOOKSHELF, Prop.BED, Prop.CABINET, Prop.GRANDFATHER_CLOCK, Prop.LANTERN, Prop.ARMCHAIR))
        tech <= 7 -> Arch(Wall.CONCRETE, Ground.TILE_FLOOR, Ground.ROAD, 7, 14, arrayOf(Prop.DESK, Prop.CHAIR, Prop.TERMINAL, Prop.CABINET, Prop.BED, Prop.SHELF_JUNK, Prop.PLANT_POT))
        else -> Arch(
            if (biome == Biome.NEON_CITY) Wall.GLASS else Wall.BULKHEAD,
            Ground.PLATED, Ground.PAVING, 8, 16,
            arrayOf(Prop.CONSOLE_BANK, Prop.TERMINAL, Prop.CONTROL_PANEL, Prop.CABINET, Prop.BED, Prop.SOLAR_PANEL, Prop.PIPE_RUN, Prop.VENT)
        )
    }

    private fun areaClear(map: TileMap, x: Int, y: Int, w: Int, h: Int, placed: List<IntArray>): Boolean {
        if (x < 3 || y < 3 || x + w >= map.size - 3 || y + h >= map.size - 3) return false
        for (b in placed) {
            if (x < b[0] + b[2] + 2 && x + w + 2 > b[0] && y < b[1] + b[3] + 2 && y + h + 2 > b[1]) return false
        }
        // Refuse to build on water, lava or a steep slope.
        var minE = 999
        var maxE = -999
        for (yy in y until y + h) for (xx in x until x + w) {
            val g = map.groundAt(xx, yy)
            if (g == Ground.WATER || g == Ground.LAVA || g == Ground.NONE) return false
            val e = map.elevAt(xx, yy)
            minE = min(minE, e); maxE = max(maxE, e)
        }
        return maxE - minE <= 3
    }

    private fun nearRoad(map: TileMap, x: Int, y: Int, w: Int, h: Int, road: Ground): Boolean {
        for (d in 1..4) {
            for (xx in x - d..x + w + d) {
                if (map.groundAt(xx, y - d) == road || map.groundAt(xx, y + h + d) == road) return true
            }
            for (yy in y - d..y + h + d) {
                if (map.groundAt(x - d, yy) == road || map.groundAt(x + w + d, yy) == road) return true
            }
        }
        return false
    }

    private fun buildBuilding(map: TileMap, rng: Rng, x: Int, y: Int, w: Int, h: Int, a: Arch, tech: Int) {
        // Flatten the footprint.
        var e = 0
        for (yy in y until y + h) for (xx in x until x + w) e += map.elevAt(xx, yy)
        e /= (w * h)
        for (yy in y until y + h) for (xx in x until x + w) {
            map.setElev(xx, yy, e)
            map.setGround(xx, yy, a.floor)
            map.setProp(xx, yy, Prop.NONE)
        }
        // Walls around the edge.
        for (xx in x until x + w) {
            map.setWall(xx, y, a.wall)
            map.setWall(xx, y + h - 1, a.wall)
        }
        for (yy in y until y + h) {
            map.setWall(x, yy, a.wall)
            map.setWall(x + w - 1, yy, a.wall)
        }
        // Windows on the long sides, for anything that has glass.
        if (tech >= 4) {
            for (xx in x + 2 until x + w - 2 step 2) {
                if (rng.chance(0.55f)) map.setWall(xx, y, Wall.WINDOW_WALL)
                if (rng.chance(0.55f)) map.setWall(xx, y + h - 1, Wall.WINDOW_WALL)
            }
        }
        // A door on a random side.
        when (rng.nextInt(4)) {
            0 -> map.setWall(x + w / 2, y, Wall.DOORWAY)
            1 -> map.setWall(x + w / 2, y + h - 1, Wall.DOORWAY)
            2 -> map.setWall(x, y + h / 2, Wall.DOORWAY)
            else -> map.setWall(x + w - 1, y + h / 2, Wall.DOORWAY)
        }
        // Internal partition for the larger ones.
        if (w > 9 && h > 7 && rng.chance(0.6f)) {
            val px = x + w / 2
            for (yy in y + 1 until y + h - 1) map.setWall(px, yy, a.wall)
            map.setWall(px, y + rng.range(2, h - 3), Wall.DOORWAY)
        }
        // Furnish.
        for (yy in y + 1 until y + h - 1) for (xx in x + 1 until x + w - 1) {
            if (map.wallAt(xx, yy) != Wall.NONE) continue
            if (rng.chance(0.13f)) map.setProp(xx, yy, rng.pick(a.interiorProps))
        }
        if (rng.chance(0.35f)) {
            map.setProp(x + rng.range(1, w - 2), y + rng.range(1, h - 2), Prop.SUPPLY_CACHE)
        }
    }

    private fun carveRoad(map: TileMap, x0: Int, y0: Int, x1: Int, y1: Int, g: Ground, width: Int) {
        val steps = max(abs(x1 - x0), abs(y1 - y0))
        if (steps == 0) return
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val px = (x0 + (x1 - x0) * t).toInt()
            val py = (y0 + (y1 - y0) * t).toInt()
            for (oy in -width / 2..width / 2) for (ox in -width / 2..width / 2) {
                val xx = px + ox
                val yy = py + oy
                if (!map.inBounds(xx, yy)) continue
                if (map.groundAt(xx, yy) == Ground.WATER || map.groundAt(xx, yy) == Ground.LAVA) continue
                map.setGround(xx, yy, g)
                map.setProp(xx, yy, Prop.NONE)
                map.setWall(xx, yy, Wall.NONE)
            }
        }
    }

    private fun scatterRuins(map: TileMap, rng: Rng, biome: Biome) {
        val s = map.size
        repeat(rng.range(3, 12)) {
            val bw = rng.range(4, 12)
            val bh = rng.range(4, 12)
            val bx = rng.range(6, s - 7 - bw)
            val by = rng.range(6, s - 7 - bh)
            for (yy in by until by + bh) for (xx in bx until bx + bw) {
                if (!map.inBounds(xx, yy)) continue
                val edge = xx == bx || yy == by || xx == bx + bw - 1 || yy == by + bh - 1
                if (edge && rng.chance(0.55f)) {
                    map.setWall(xx, yy, if (biome == Biome.BONEFIELD) Wall.BONE_WALL else Wall.RUBBLE_WALL)
                } else if (!edge && rng.chance(0.3f)) {
                    map.setGround(xx, yy, Ground.RUBBLE)
                    if (rng.chance(0.25f)) map.setProp(xx, yy, Prop.DEBRIS)
                }
            }
            if (rng.chance(0.4f)) {
                map.setProp(bx + bw / 2, by + bh / 2, rng.pick(arrayOf(Prop.COLUMN_BROKEN, Prop.STATUE, Prop.ALTAR, Prop.OBELISK)))
            }
        }
    }

    // -------------------------------------------------------------- interiors

    /** Stations, ships, libraries and caves: rooms and corridors, not landscape. */
    private fun buildInterior(map: TileMap, rng: Rng, biome: Biome, tech: Int) {
        val s = map.size
        val wallType = when (biome) {
            Biome.CAVERN -> Wall.STONE
            Biome.LIBRARY -> Wall.WOOD
            else -> Wall.BULKHEAD
        }
        val floorType = when (biome) {
            Biome.CAVERN -> Ground.ROCK
            Biome.LIBRARY -> Ground.WOOD_FLOOR
            else -> Ground.METAL_FLOOR
        }
        // Solid to start; we cut rooms out of it.
        for (y in 0 until s) for (x in 0 until s) {
            map.setGround(x, y, floorType)
            map.setWall(x, y, wallType)
            map.setElev(x, y, 0)
            map.tint[map.idx(x, y)] = (Rng.hash01(x, y, 5150L) * 255f).toInt().toByte()
        }

        val rooms = ArrayList<IntArray>()
        var attempts = 0
        val target = rng.range(14, 30)
        while (rooms.size < target && attempts < 500) {
            attempts++
            val rw = rng.range(6, 18)
            val rh = rng.range(6, 16)
            val rx = rng.range(3, s - 4 - rw)
            val ry = rng.range(3, s - 4 - rh)
            var overlaps = false
            for (r in rooms) {
                if (rx < r[0] + r[2] + 3 && rx + rw + 3 > r[0] && ry < r[1] + r[3] + 3 && ry + rh + 3 > r[1]) {
                    overlaps = true; break
                }
            }
            if (overlaps) continue
            for (yy in ry until ry + rh) for (xx in rx until rx + rw) map.setWall(xx, yy, Wall.NONE)
            rooms.add(intArrayOf(rx, ry, rw, rh))
        }

        // Corridors between consecutive rooms, in an L.
        for (i in 1 until rooms.size) {
            val a = rooms[i - 1]
            val b = rooms[i]
            val ax = a[0] + a[2] / 2
            val ay = a[1] + a[3] / 2
            val bx = b[0] + b[2] / 2
            val by = b[1] + b[3] / 2
            val corridorW = if (biome == Biome.CAVERN) rng.range(2, 4) else 3
            carveCorridor(map, ax, ay, bx, ay, corridorW)
            carveCorridor(map, bx, ay, bx, by, corridorW)
        }
        // A couple of loops so it is not a pure tree.
        repeat(3) {
            if (rooms.size < 4) return@repeat
            val a = rng.pick(rooms)
            val b = rng.pick(rooms)
            carveCorridor(map, a[0] + a[2] / 2, a[1] + a[3] / 2, b[0] + b[2] / 2, a[1] + a[3] / 2, 3)
            carveCorridor(map, b[0] + b[2] / 2, a[1] + a[3] / 2, b[0] + b[2] / 2, b[1] + b[3] / 2, 3)
        }

        val furniture = when (biome) {
            Biome.LIBRARY -> arrayOf(Prop.BOOKSHELF, Prop.BOOKSHELF, Prop.DESK, Prop.CHAIR, Prop.LANTERN, Prop.SHELF_JUNK, Prop.ARMCHAIR)
            Biome.CAVERN -> arrayOf(Prop.STALAGMITE, Prop.ROCK_SMALL, Prop.BOULDER, Prop.CRYSTAL_SPIRE, Prop.BONE_PILE, Prop.CAMPFIRE)
            else -> arrayOf(Prop.CONSOLE_BANK, Prop.TERMINAL, Prop.CRATE, Prop.BARREL, Prop.PIPE_RUN, Prop.VENT, Prop.CONTROL_PANEL, Prop.BED, Prop.CABINET)
        }
        for (r in rooms) {
            for (yy in r[1] + 1 until r[1] + r[3] - 1) for (xx in r[0] + 1 until r[0] + r[2] - 1) {
                if (map.wallAt(xx, yy) != Wall.NONE) continue
                if (rng.chance(0.10f)) map.setProp(xx, yy, rng.pick(furniture))
            }
            if (rng.chance(0.4f)) map.setProp(r[0] + r[2] / 2, r[1] + r[3] / 2, Prop.SUPPLY_CACHE)
        }
    }

    private fun carveCorridor(map: TileMap, x0: Int, y0: Int, x1: Int, y1: Int, w: Int) {
        val steps = max(abs(x1 - x0), abs(y1 - y0))
        if (steps == 0) return
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val px = (x0 + (x1 - x0) * t).toInt()
            val py = (y0 + (y1 - y0) * t).toInt()
            for (oy in -(w / 2)..(w / 2)) for (ox in -(w / 2)..(w / 2)) {
                val xx = px + ox
                val yy = py + oy
                if (map.inBounds(xx, yy) && xx > 1 && yy > 1 && xx < map.size - 2 && yy < map.size - 2) {
                    map.setWall(xx, yy, Wall.NONE)
                    map.setProp(xx, yy, Prop.NONE)
                }
            }
        }
    }

    // --------------------------------------------------------------- landing

    private fun findLanding(map: TileMap, rng: Rng): Pair<Int, Int> {
        val c = map.size / 2
        var best = c to c
        var bestScore = -1e9f
        repeat(900) {
            val x = c + rng.range(-34, 34)
            val y = c + rng.range(-34, 34)
            if (!map.inBounds(x, y)) return@repeat
            if (!map.walkable(x, y)) return@repeat
            var score = 100f
            // Prefer flat, open, dry ground, near the centre.
            val e = map.elevAt(x, y)
            var openCount = 0
            for (oy in -2..2) for (ox in -2..2) {
                if (map.walkable(x + ox, y + oy)) openCount++
                score -= abs(map.elevAt(x + ox, y + oy) - e) * 3f
            }
            score += openCount * 4f
            val g = map.groundAt(x, y)
            if (g == Ground.WATER || g == Ground.MUD) score -= 120f
            if (g == Ground.ROAD || g == Ground.PAVING || g == Ground.COBBLE) score += 25f
            score -= (abs(x - c) + abs(y - c)) * 0.6f
            if (score > bestScore) {
                bestScore = score
                best = x to y
            }
        }
        // Whatever we picked, make certain the immediate surroundings are clear.
        val (lx, ly) = best
        for (oy in -1..1) for (ox in -1..1) {
            if (map.inBounds(lx + ox, ly + oy)) {
                map.setProp(lx + ox, ly + oy, Prop.NONE)
                if (map.wallAt(lx + ox, ly + oy) != Wall.NONE) map.setWall(lx + ox, ly + oy, Wall.NONE)
                map.setElev(lx + ox, ly + oy, map.elevAt(lx, ly))
                if (map.groundAt(lx + ox, ly + oy) == Ground.WATER) map.setGround(lx + ox, ly + oy, Ground.GRAVEL)
            }
        }
        return best
    }

    /** Tiles reachable on foot from a starting point. */
    private fun floodFrom(map: TileMap, sx: Int, sy: Int): BooleanArray {
        val seen = BooleanArray(map.size * map.size)
        if (!map.walkable(sx, sy)) return seen
        val stack = IntArray(map.size * map.size)
        var top = 0
        val start = sy * map.size + sx
        seen[start] = true
        stack[top++] = start
        while (top > 0) {
            val i = stack[--top]
            val x = i % map.size
            val y = i / map.size
            for (d in 0 until 4) {
                val nx = x + DX[d]
                val ny = y + DY[d]
                if (!map.inBounds(nx, ny)) continue
                val ni = ny * map.size + nx
                if (seen[ni] || !map.walkable(nx, ny)) continue
                seen[ni] = true
                stack[top++] = ni
            }
        }
        return seen
    }

    /**
     * A landing that opens onto a pocket of thirty tiles is a bug, not a place.
     * Thin the vegetation on the frontier until there is somewhere to go —
     * never touching walls, water or lava, so buildings and coastlines survive.
     */
    private fun openUpLanding(map: TileMap, lx: Int, ly: Int) {
        repeat(14) {
            val seen = floodFrom(map, lx, ly)
            var open = 0
            for (b in seen) if (b) open++
            if (open >= MIN_OPEN_AREA) return
            var cleared = 0
            for (y in 1 until map.size - 1) {
                for (x in 1 until map.size - 1) {
                    if (!seen[y * map.size + x]) continue
                    for (d in 0 until 4) {
                        val nx = x + DX[d]
                        val ny = y + DY[d]
                        if (!map.inBounds(nx, ny) || map.walkable(nx, ny)) continue
                        if (map.wallAt(nx, ny) != Wall.NONE) continue
                        val g = map.groundAt(nx, ny)
                        if (g == Ground.NONE || g == Ground.LAVA) continue
                        if (map.propAt(nx, ny).blocks) {
                            map.setProp(nx, ny, Prop.NONE)
                            cleared++
                        }
                    }
                }
            }
            // Hemmed in by water or the map edge; nothing more to open up.
            if (cleared == 0) return
        }
    }

    private val DX = intArrayOf(1, -1, 0, 0)
    private val DY = intArrayOf(0, 0, 1, -1)

    // ------------------------------------------------------------------ myth

    /**
     * If the locals have seen a blue box before, the place shows it. This is
     * the heart of the whole game: you are the reason the shrine is there.
     */
    private fun placeMythMarks(map: TileMap, rng: Rng, mythLevel: Int, tech: Int, lx: Int, ly: Int) {
        if (mythLevel <= 0) return
        val marks = when {
            mythLevel >= 40 -> 26
            mythLevel >= 20 -> 14
            mythLevel >= 8 -> 7
            mythLevel >= 3 -> 3
            else -> 1
        }
        repeat(marks) {
            val r = rng.range(3, 40).toFloat()
            val ang = rng.nextFloat(0f, 6.283f)
            val x = (lx + r * kotlin.math.cos(ang.toDouble()).toFloat()).toInt()
            val y = (ly + r * kotlin.math.sin(ang.toDouble()).toFloat()).toInt()
            if (!map.inBounds(x, y) || !map.walkable(x, y)) return@repeat
            val p = when {
                mythLevel >= 30 && rng.chance(0.4f) -> Prop.MYTH_STATUE
                mythLevel >= 15 && rng.chance(0.45f) -> Prop.MYTH_SHRINE
                tech >= 6 && rng.chance(0.4f) -> Prop.MYTH_BANNER
                else -> Prop.MYTH_MARK
            }
            map.setProp(x, y, p)
        }
    }

    // ------------------------------------------------------------------ folk

    private fun populate(
        out: MutableList<Actor>, map: TileMap, rng: Rng, dest: Destination,
        era: Era, tech: Int, occupancy: Float, lx: Int, ly: Int
    ) {
        val count = (occupancy * (4 + tech * 3)).toInt().coerceIn(0, 34)
        val factionKnown = dest.faction != "None"
        repeat(count) {
            var x = 0
            var y = 0
            var ok = false
            for (attempt in 0 until 60) {
                x = rng.range(6, map.size - 7)
                y = rng.range(6, map.size - 7)
                if (map.walkable(x, y) && (abs(x - lx) > 3 || abs(y - ly) > 3)) { ok = true; break }
            }
            if (!ok) return@repeat
            val kind = if (tech >= 8 && rng.chance(0.25f)) ActorKind.ROBOT else ActorKind.HUMANOID
            out.add(
                Actor(
                    x = x + 0.5f, y = y + 0.5f,
                    name = Names.person(rng),
                    role = if (factionKnown && rng.chance(0.35f)) dest.faction else Names.role(rng),
                    kind = kind,
                    tint = clothingTint(rng, tech),
                    seed = rng.nextLong()
                )
            )
        }
        // Wildlife, where there is any.
        val beasts = if (dest.biome.indoors) rng.range(0, 3) else rng.range(0, 9)
        repeat(beasts) {
            var x = 0
            var y = 0
            var ok = false
            for (attempt in 0 until 40) {
                x = rng.range(6, map.size - 7)
                y = rng.range(6, map.size - 7)
                if (map.walkable(x, y)) { ok = true; break }
            }
            if (!ok) return@repeat
            out.add(
                Actor(
                    x = x + 0.5f, y = y + 0.5f,
                    name = "Local fauna",
                    role = "Wildlife",
                    kind = if (rng.chance(0.3f)) ActorKind.FLOATER else ActorKind.BEAST,
                    tint = beastTint(rng, dest.biome),
                    seed = rng.nextLong()
                )
            )
        }
    }

    private fun clothingTint(rng: Rng, tech: Int): Int = when {
        tech <= 2 -> rng.pick(intArrayOf(0xFF6E5A3E.toInt(), 0xFF5A4A38.toInt(), 0xFF7A6A4A.toInt(), 0xFF4E4436.toInt(), 0xFF8A7050.toInt()))
        tech <= 5 -> rng.pick(intArrayOf(0xFF3E3A44.toInt(), 0xFF4A3E36.toInt(), 0xFF5A4A50.toInt(), 0xFF36404A.toInt(), 0xFF6A5A48.toInt()))
        tech <= 7 -> rng.pick(intArrayOf(0xFF3A4650.toInt(), 0xFF4A4E44.toInt(), 0xFF54484A.toInt(), 0xFF3E4A5A.toInt(), 0xFF5E5A50.toInt()))
        else -> rng.pick(intArrayOf(0xFF3A5A66.toInt(), 0xFF56506A.toInt(), 0xFF4A6058.toInt(), 0xFF66524A.toInt(), 0xFF44506E.toInt()))
    }

    private fun beastTint(rng: Rng, biome: Biome): Int {
        val base = biome.veg
        val jitter = rng.range(-24, 24)
        val r = (((base shr 16) and 0xFF) + jitter).coerceIn(0, 255)
        val g = (((base shr 8) and 0xFF) + jitter).coerceIn(0, 255)
        val b = ((base and 0xFF) + jitter).coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
