package com.cuppasoup.tardis.tardis

import com.cuppasoup.tardis.core.Rng
import com.cuppasoup.tardis.world.Ground
import com.cuppasoup.tardis.world.Prop
import com.cuppasoup.tardis.world.TileMap
import com.cuppasoup.tardis.world.Wall
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** One room laid into the interior, with the bounds we test the player against. */
class RoomInstance(
    val kind: RoomKind,
    val x: Int, val y: Int, val w: Int, val h: Int,
    val wing: Int
) {
    fun contains(px: Float, py: Float): Boolean =
        px >= x && py >= y && px < x + w && py < y + h

    val cx: Int get() = x + w / 2
    val cy: Int get() = y + h / 2
}

/** A generated wing of the ship: a map, its rooms, and where the player came in. */
class Interior(
    val map: TileMap,
    val rooms: List<RoomInstance>,
    val consoleX: Int,
    val consoleY: Int,
    val doorX: Int,
    val doorY: Int,
    val deeperX: Int,
    val deeperY: Int,
    val wing: Int,
    val theme: DesktopTheme
) {
    fun roomAt(px: Float, py: Float): RoomInstance? = rooms.firstOrNull { it.contains(px, py) }
}

/**
 * The ship.
 *
 * Fuel is artron energy and it is spent by distance in space and, much more
 * expensively, by distance in time. Rooms can be jettisoned for thrust, which
 * is both lore-accurate and the only way out of a genuinely stranded save.
 */
class Tardis {

    var shell: ExteriorShell = ExteriorShell.POLICE_BOX_MK1
    var theme: DesktopTheme = DesktopTheme.CORAL

    /** Shells and themes the ship has been persuaded into so far. */
    val unlockedShells = linkedSetOf(ExteriorShell.POLICE_BOX_MK1.name)
    val unlockedThemes = linkedSetOf(DesktopTheme.CORAL.name)

    var artron: Float = 100f
    var maxArtron: Float = 100f

    /** Console switch states. */
    var handbrakeOn = true
    var randomiserOn = false
    var chameleonEnabled = false
    var doorsLocked = false
    var scannerOn = true
    var helmicRegulator = 0.5f
    var zigzagPlotter = false
    var stabiliserOn = true

    /** The chameleon circuit is broken. It can be repaired, and it will re-break. */
    var chameleonWorking = false

    /** Where the fast return switch will take you. */
    var lastLandingDest: Int = -1
    var lastLandingYear: Long = 0L
    var hasFastReturn = false

    /** Current landing. */
    var currentDest: Int = -1
    var currentYear: Long = 2024L

    /** Set on the console but not yet flown to. */
    var targetDest: Int = -1
    var targetYear: Long = 2024L

    var flightsMade = 0
    var roomsJettisoned = 0
    var wingsExplored = 1

    /** How far off the set coordinates the ship tends to land, 0 = perfect. */
    var drift: Float = 0.35f

    fun unlockShell(s: ExteriorShell) { unlockedShells.add(s.name) }
    fun unlockTheme(t: DesktopTheme) { unlockedThemes.add(t.name) }

    fun shellsAvailable(): List<ExteriorShell> =
        ExteriorShell.entries.filter { unlockedShells.contains(it.name) }

    fun themesAvailable(): List<DesktopTheme> =
        DesktopTheme.entries.filter { unlockedThemes.contains(it.name) }

    /**
     * Artron cost of a jump. Time is expensive; space is cheap by comparison.
     * That asymmetry is the whole economy of the game.
     */
    fun costOf(fromYear: Long, toYear: Long, sameDest: Boolean): Float {
        val dt = abs(toYear - fromYear).toDouble()
        val timeCost = (kotlin.math.ln(1.0 + dt / 4.0) * 2.1).toFloat()
        val spaceCost = if (sameDest) 1.5f else 9f
        var c = timeCost + spaceCost
        if (randomiserOn) c *= 0.7f          // no navigation to pay for
        if (zigzagPlotter) c *= 1.15f        // deliberately untraceable, deliberately wasteful
        if (!stabiliserOn) c *= 1.25f
        return c.coerceIn(2f, 96f)
    }

    fun canAfford(cost: Float): Boolean = artron >= cost

    fun spend(cost: Float) { artron = (artron - cost).coerceAtLeast(0f) }

    fun refuel(amount: Float) { artron = (artron + amount).coerceAtMost(maxArtron) }

    /**
     * Jettisoning a room converts it to thrust. It is gone from this wing for
     * good, which is the point — it should cost you something you liked.
     */
    fun jettison(): Float {
        roomsJettisoned++
        maxArtron = (maxArtron + 1.5f).coerceAtMost(200f)
        return 18f
    }

    /** Landing accuracy improves with practice, and the randomiser ruins it. */
    fun landingDrift(rng: Rng): Float {
        var d = drift * (1f - (flightsMade.coerceAtMost(60) / 60f) * 0.5f)
        if (!stabiliserOn) d *= 2.2f
        if (handbrakeOn) d *= 1.6f     // she does not like being flown with the brake on
        if (randomiserOn) d = 1f
        return (d + rng.gaussian() * 0.08f).coerceIn(0f, 1f)
    }

    companion object {
        const val INTERIOR_SIZE = 120
    }
}

/**
 * Interior generation.
 *
 * Every wing is a fresh maze of corridors hung with roundels, with the console
 * room at the centre of wing zero and a stair down into the next wing at the
 * far end of every one after that. Walk far enough and the ship keeps
 * producing rooms, because that is exactly what it is supposed to do.
 */
object InteriorGen {

    fun generate(theme: DesktopTheme, wing: Int, seed: Long): Interior {
        val size = Tardis.INTERIOR_SIZE
        val rng = Rng(Rng.seedOf(seed, wing.toLong(), 90210L))
        val map = TileMap(size)

        // Solid, then cut.
        for (y in 0 until size) for (x in 0 until size) {
            map.setGround(x, y, Ground.NONE)
            map.setWall(x, y, Wall.ROUNDEL)
            map.tint[map.idx(x, y)] = (Rng.hash01(x, y, seed + wing) * 255f).toInt().toByte()
        }

        val rooms = ArrayList<RoomInstance>()
        val cx = size / 2
        val cy = size / 2

        // Wing zero opens on the console room. Later wings open on a junction.
        val consoleW = 21
        val consoleH = 21
        val consoleX = cx - consoleW / 2
        val consoleY = cy - consoleH / 2
        val hubKind = if (wing == 0) RoomKind.CONSOLE_ROOM else RoomKind.CORRIDOR_JUNCTION
        carveRoom(map, consoleX, consoleY, consoleW, consoleH, Ground.FLOOR)
        rooms.add(RoomInstance(hubKind, consoleX, consoleY, consoleW, consoleH, wing))

        // Rooms scattered around the hub, connected back to it by corridors.
        val roomTarget = rng.range(26, 44)
        val pool = ArrayList(RoomKind.selectable)
        // Every wing is guaranteed a few of the important ones.
        val guaranteed = if (wing == 0) RoomKind.essentials.filter { it != RoomKind.CONSOLE_ROOM } else emptyList()

        var attempts = 0
        var guaranteedIdx = 0
        while (rooms.size < roomTarget && attempts < 900) {
            attempts++
            val rw = rng.range(7, 17)
            val rh = rng.range(7, 15)
            val rx = rng.range(3, size - 4 - rw)
            val ry = rng.range(3, size - 4 - rh)
            var clash = false
            for (r in rooms) {
                if (rx < r.x + r.w + 3 && rx + rw + 3 > r.x && ry < r.y + r.h + 3 && ry + rh + 3 > r.y) {
                    clash = true; break
                }
            }
            if (clash) continue

            val kind = if (guaranteedIdx < guaranteed.size) guaranteed[guaranteedIdx++]
            else rng.weighted(pool) { it.weight }

            carveRoom(map, rx, ry, rw, rh, Ground.FLOOR)
            rooms.add(RoomInstance(kind, rx, ry, rw, rh, wing))
        }

        // Corridors: every room links back toward the hub, in an L.
        for (i in 1 until rooms.size) {
            val r = rooms[i]
            carveCorridor(map, r.cx, r.cy, cx, r.cy)
            carveCorridor(map, cx, r.cy, cx, cy)
        }
        // Some cross-links, so it is a maze and not a starfish.
        repeat(10) {
            if (rooms.size < 4) return@repeat
            val a = rng.pick(rooms)
            val b = rng.pick(rooms)
            carveCorridor(map, a.cx, a.cy, b.cx, a.cy)
            carveCorridor(map, b.cx, a.cy, b.cx, b.cy)
        }

        // Dress each room in its own colours and furniture.
        for (r in rooms) furnish(map, rng, r, theme)

        // The exterior door: on the hub's south wall in wing zero.
        var doorX = consoleX + consoleW / 2
        var doorY = consoleY + consoleH - 1
        if (wing == 0) {
            map.setWall(doorX, doorY, Wall.DOORWAY)
            map.setGround(doorX, doorY, Ground.FLOOR)
        } else {
            doorX = -1; doorY = -1
        }


        // A way deeper into the ship, in the room furthest from the hub.
        val far = rooms.drop(1).maxByOrNull { abs(it.cx - cx) + abs(it.cy - cy) }
        val deeperX = far?.cx ?: cx
        val deeperY = far?.cy ?: (cy + 4)
        if (far != null) {
            for (oy in -1..1) for (ox in -1..1) {
                if (map.inBounds(deeperX + ox, deeperY + oy)) map.setProp(deeperX + ox, deeperY + oy, Prop.NONE)
            }
            map.setGround(deeperX, deeperY, Ground.GRATE)
        }

        // Console furniture in the middle of wing zero.
        if (wing == 0) {
            // Clear the working area first. Furnishing runs over the whole room
            // and would otherwise drop a cabinet on the pilot's feet.
            for (yy in cy - 4..cy + 6) {
                for (xx in cx - 4..cx + 4) {
                    if (map.inBounds(xx, yy)) map.setProp(xx, yy, Prop.NONE)
                }
            }
            // And keep the walk from the column to the outer doors clear.
            for (yy in cy..maxOf(cy, doorY)) {
                for (xx in doorX - 1..doorX + 1) {
                    if (map.inBounds(xx, yy)) map.setProp(xx, yy, Prop.NONE)
                }
            }
            map.setProp(cx, cy, Prop.TIME_ROTOR)
            for (a in 0 until 6) {
                val ang = a * 1.0472
                val px = cx + (3.2 * kotlin.math.cos(ang)).toInt()
                val py = cy + (3.2 * kotlin.math.sin(ang)).toInt()
                if (map.inBounds(px, py) && (px != cx || py != cy)) map.setProp(px, py, Prop.CONSOLE_PLINTH)
            }
            map.setProp(consoleX + 2, consoleY + 2, Prop.HATSTAND)
            map.setProp(consoleX + consoleW - 3, consoleY + 2, Prop.ARMCHAIR)
        }

        map.bakeShade()
        return Interior(map, rooms, cx, cy, doorX, doorY, deeperX, deeperY, wing, theme)
    }

    private fun carveRoom(map: TileMap, x: Int, y: Int, w: Int, h: Int, g: Ground) {
        for (yy in y until y + h) for (xx in x until x + w) {
            if (!map.inBounds(xx, yy)) continue
            map.setWall(xx, yy, Wall.NONE)
            map.setGround(xx, yy, g)
        }
    }

    private fun carveCorridor(map: TileMap, x0: Int, y0: Int, x1: Int, y1: Int) {
        val steps = max(abs(x1 - x0), abs(y1 - y0))
        if (steps == 0) return
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val px = (x0 + (x1 - x0) * t).toInt()
            val py = (y0 + (y1 - y0) * t).toInt()
            for (oy in -1..1) for (ox in -1..1) {
                val xx = px + ox
                val yy = py + oy
                if (xx > 1 && yy > 1 && xx < map.size - 2 && yy < map.size - 2) {
                    map.setWall(xx, yy, Wall.NONE)
                    if (map.groundAt(xx, yy) == Ground.NONE) map.setGround(xx, yy, Ground.FLOOR)
                }
            }
        }
    }

    private fun furnish(map: TileMap, rng: Rng, r: RoomInstance, theme: DesktopTheme) {
        val k = r.kind
        val floor = when (k) {
            RoomKind.SWIMMING_POOL, RoomKind.BOATING_LAKE, RoomKind.POOL_OF_SOUP -> Ground.WATER
            RoomKind.BOTANICAL_GARDEN, RoomKind.GREENHOUSE, RoomKind.HYDROPONICS,
            RoomKind.GARDEN_OF_REMEMBRANCE, RoomKind.CELERY_GARDEN -> Ground.GRASS
            RoomKind.BEACH -> Ground.SAND
            RoomKind.SNOW_ROOM -> Ground.SNOW
            RoomKind.CLOISTER_ROOM, RoomKind.CRYPT, RoomKind.STABLES -> Ground.PAVING
            RoomKind.LIBRARY, RoomKind.STUDY, RoomKind.DRAWING_ROOM, RoomKind.BILLIARD_ROOM,
            RoomKind.SMOKING_ROOM, RoomKind.MUSIC_ROOM -> Ground.WOOD_FLOOR
            RoomKind.ENGINE_BAY, RoomKind.GENERATOR_HALL, RoomKind.COOLANT_GALLERY,
            RoomKind.POWER_ROOM, RoomKind.JETTISON_BAY -> Ground.GRATE
            RoomKind.SICK_BAY, RoomKind.MEDLAB, RoomKind.ISOLATION_WARD, RoomKind.LABORATORY -> Ground.TILE_FLOOR
            RoomKind.ZERO_ROOM, RoomKind.TEMPORAL_GRACE, RoomKind.QUIET_ROOM -> Ground.PLATED
            else -> Ground.FLOOR
        }
        for (yy in r.y until r.y + r.h) for (xx in r.x until r.x + r.w) {
            if (map.inBounds(xx, yy)) map.setGround(xx, yy, floor)
        }
        // Pools want an edge you can walk on.
        if (floor == Ground.WATER) {
            for (yy in r.y until r.y + r.h) for (xx in r.x until r.x + r.w) {
                if (xx == r.x || yy == r.y || xx == r.x + r.w - 1 || yy == r.y + r.h - 1) {
                    map.setGround(xx, yy, Ground.TILE_FLOOR)
                }
            }
        }

        val furniture: Array<Prop> = when (k) {
            RoomKind.LIBRARY, RoomKind.ARCHIVE, RoomKind.QUANTUM_ARCHIVE, RoomKind.DESKTOP_ARCHIVE ->
                arrayOf(Prop.BOOKSHELF, Prop.BOOKSHELF, Prop.BOOKSHELF, Prop.DESK, Prop.CHAIR, Prop.LANTERN, Prop.ARMCHAIR)
            RoomKind.WARDROBE, RoomKind.HAT_STAND_ROOM, RoomKind.SCARF_GALLERY, RoomKind.LOST_PROPERTY,
            RoomKind.UMBRELLA_STORE, RoomKind.LINEN_STORE ->
                arrayOf(Prop.HATSTAND, Prop.CABINET, Prop.SHELF_JUNK, Prop.CRATE_OPEN, Prop.RUG)
            RoomKind.BOTANICAL_GARDEN, RoomKind.GREENHOUSE, RoomKind.HYDROPONICS, RoomKind.CELERY_GARDEN ->
                arrayOf(Prop.BUSH, Prop.PLANT_POT, Prop.TREE, Prop.HEDGE_BALL, Prop.PLANT_POT)
            RoomKind.GARDEN_OF_REMEMBRANCE -> arrayOf(Prop.GRAVE, Prop.TREE, Prop.BENCH, Prop.BUSH)
            RoomKind.CLOISTER_ROOM, RoomKind.CHAPEL, RoomKind.BELL_TOWER ->
                arrayOf(Prop.PILLAR, Prop.ALTAR, Prop.BRAZIER, Prop.BUSH, Prop.PILLAR)
            RoomKind.CRYPT, RoomKind.FOSSIL_HALL -> arrayOf(Prop.TOMB, Prop.GRAVE, Prop.SKULL_LARGE, Prop.RIBCAGE)
            RoomKind.EYE_OF_HARMONY, RoomKind.ARTRON_RESERVOIR, RoomKind.POWER_ROOM ->
                arrayOf(Prop.CONTROL_PANEL, Prop.PIPE_RUN, Prop.CONDUIT, Prop.TERMINAL)
            RoomKind.ENGINE_BAY, RoomKind.GENERATOR_HALL, RoomKind.COOLANT_GALLERY, RoomKind.SPARE_PARTS,
            RoomKind.WORKSHOP, RoomKind.ZEUS_PLUG_STORE ->
                arrayOf(Prop.PIPE_RUN, Prop.CRATE, Prop.BARREL, Prop.CONTROL_PANEL, Prop.VENT, Prop.WRECKAGE)
            RoomKind.SICK_BAY, RoomKind.MEDLAB, RoomKind.ISOLATION_WARD ->
                arrayOf(Prop.BED, Prop.CABINET, Prop.TERMINAL, Prop.DESK)
            RoomKind.LABORATORY -> arrayOf(Prop.DESK, Prop.TERMINAL, Prop.CABINET, Prop.CONTROL_PANEL)
            RoomKind.KITCHEN, RoomKind.BAKERY, RoomKind.TEA_ROOM, RoomKind.SOUP_KITCHEN, RoomKind.DINING_ROOM,
            RoomKind.CREW_MESS, RoomKind.FOOD_MACHINE ->
                arrayOf(Prop.TABLE, Prop.CHAIR, Prop.CABINET, Prop.BARREL, Prop.SHELF_JUNK)
            RoomKind.DRAWING_ROOM, RoomKind.STUDY, RoomKind.SMOKING_ROOM, RoomKind.COMPANION_QUARTERS ->
                arrayOf(Prop.ARMCHAIR, Prop.TABLE, Prop.BOOKSHELF, Prop.GRANDFATHER_CLOCK, Prop.RUG, Prop.BED)
            RoomKind.ART_GALLERY, RoomKind.GALLERY_OF_FACES, RoomKind.TROPHY_ROOM, RoomKind.MEMORY_ROOM ->
                arrayOf(Prop.STATUE, Prop.PILLAR, Prop.BANNER, Prop.TABLE)
            RoomKind.OBSERVATORY, RoomKind.ORRERY, RoomKind.SCANNER_ROOM, RoomKind.CHART_ROOM,
            RoomKind.MAP_ROOM, RoomKind.FAULT_LOCATOR, RoomKind.COMMS_ROOM ->
                arrayOf(Prop.TERMINAL, Prop.CONSOLE_BANK, Prop.DESK, Prop.CONTROL_PANEL)
            RoomKind.SNOW_ROOM, RoomKind.RAIN_ROOM -> arrayOf(Prop.BENCH, Prop.PINE, Prop.ROCK_SMALL)
            RoomKind.BEACH -> arrayOf(Prop.PALM, Prop.ROCK_SMALL, Prop.BENCH)
            RoomKind.JUNK_ROOM, RoomKind.ATTIC, RoomKind.STORE_ROOM, RoomKind.CELLAR, RoomKind.MINERAL_STORE,
            RoomKind.ROUNDEL_STORE, RoomKind.SEED_VAULT ->
                arrayOf(Prop.CRATE, Prop.CRATE_STACK, Prop.BARREL, Prop.SHELF_JUNK, Prop.DEBRIS)
            RoomKind.ZERO_ROOM, RoomKind.TEMPORAL_GRACE, RoomKind.QUIET_ROOM, RoomKind.THE_DEEP_DARK ->
                arrayOf(Prop.ARMCHAIR)
            RoomKind.OLD_CONSOLE_ROOM, RoomKind.SECONDARY_CONTROL ->
                arrayOf(Prop.CONSOLE_PLINTH, Prop.CONSOLE_BANK, Prop.HATSTAND, Prop.ARMCHAIR)
            RoomKind.SWIMMING_POOL, RoomKind.BOATING_LAKE, RoomKind.POOL_OF_SOUP ->
                arrayOf(Prop.BENCH, Prop.POOL_EDGE, Prop.PLANT_POT)
            RoomKind.CONSOLE_ROOM, RoomKind.CORRIDOR_JUNCTION ->
                arrayOf(Prop.ROUNDEL_PANEL, Prop.RUG)
            RoomKind.BALLROOM, RoomKind.THEATRE, RoomKind.CINEMA, RoomKind.TRIAL_ROOM ->
                arrayOf(Prop.CHAIR, Prop.CHAIR, Prop.PILLAR, Prop.BANNER, Prop.RUG)
            else -> arrayOf(Prop.CRATE, Prop.TABLE, Prop.CHAIR, Prop.CABINET, Prop.SHELF_JUNK, Prop.PLANT_POT)
        }

        val density = if (k == RoomKind.ZERO_ROOM || k == RoomKind.QUIET_ROOM) 0.01f else 0.11f
        for (yy in r.y + 1 until r.y + r.h - 1) for (xx in r.x + 1 until r.x + r.w - 1) {
            if (map.groundAt(xx, yy) == Ground.WATER) continue
            if (rng.chance(density)) map.setProp(xx, yy, rng.pick(furniture))
        }
        // Something worth finding in about a third of rooms.
        if (rng.chance(0.32f)) {
            val px = r.x + rng.range(1, r.w - 2)
            val py = r.y + rng.range(1, r.h - 2)
            if (map.groundAt(px, py) != Ground.WATER) {
                map.setProp(px, py, if (rng.bool()) Prop.ARTEFACT else Prop.LORE_SLATE)
            }
        }
    }
}
