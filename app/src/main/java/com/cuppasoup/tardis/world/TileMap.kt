package com.cuppasoup.tardis.world

/** Ground surface. The colour comes from the biome; this only says what kind of thing it is. */
enum class Ground {
    NONE, SOIL, GRASS, TALL_GRASS, ROCK, GRAVEL, SAND, MUD, SNOW, ICE, ASH, LAVA, WATER,
    ROAD, PAVING, COBBLE, FLOOR, GRATE, CARPET, WOOD_FLOOR, METAL_FLOOR, TILE_FLOOR,
    MOSS, CRYSTAL, FUNGUS, BONE, GLASSED, SALT, PLATED, RUBBLE, FIELD, TRACK
}

/** Blocking geometry. Walls are drawn as slabs standing on their tile. */
enum class Wall {
    NONE, STONE, BRICK, WOOD, METAL, GLASS, HEDGE, ICE_WALL, CONCRETE, ROUNDEL,
    CRYSTAL_WALL, FENCE, RUBBLE_WALL, BONE_WALL, PLASTER, DOORWAY, WINDOW_WALL, BULKHEAD
}

/** Everything else standing on a tile. */
enum class Prop(val blocks: Boolean, val tall: Float) {
    NONE(false, 0f),
    TREE(true, 2.4f), PINE(true, 2.8f), DEAD_TREE(true, 2.0f), PALM(true, 2.6f),
    ALIEN_TREE(true, 2.6f), FUNGUS_CAP(true, 1.8f), BUSH(false, 0.8f), REEDS(false, 0.7f),
    ROCK_SMALL(false, 0.4f), BOULDER(true, 1.2f), CRYSTAL_SPIRE(true, 2.0f), STALAGMITE(true, 1.6f),
    CRATE(true, 0.9f), BARREL(true, 0.9f), CRATE_STACK(true, 1.6f),
    LAMP_POST(true, 2.6f), STREET_SIGN(false, 1.6f), BENCH(true, 0.6f), BOLLARD(true, 0.7f),
    TABLE(true, 0.7f), CHAIR(false, 0.8f), BED(true, 0.6f), BOOKSHELF(true, 1.8f),
    CABINET(true, 1.4f), DESK(true, 0.8f), TERMINAL(true, 1.2f), CONSOLE_BANK(true, 1.1f),
    PILLAR(true, 2.6f), COLUMN_BROKEN(true, 1.4f), STATUE(true, 2.0f), OBELISK(true, 2.8f),
    GRAVE(false, 0.8f), TOMB(true, 1.0f), CAMPFIRE(false, 0.5f), BRAZIER(true, 1.2f),
    WELL(true, 1.0f), CART(true, 1.0f), ANTENNA(true, 3.0f), PIPE_RUN(true, 1.0f),
    VENT(false, 0.3f), CONTROL_PANEL(true, 1.0f), PLANT_POT(false, 0.7f), RUG(false, 0.02f),
    DEBRIS(false, 0.4f), WRECKAGE(true, 1.4f), FENCE_POST(false, 1.0f), SIGNPOST(false, 1.4f),
    MARKET_STALL(true, 1.8f), CRATE_OPEN(false, 0.6f), ANVIL(true, 0.7f), LOOM(true, 1.2f),
    ALTAR(true, 1.0f), BANNER(false, 2.2f), TORCH(false, 1.6f), LANTERN(false, 1.4f),
    HOLO_SIGN(false, 2.2f), NEON_SIGN(false, 2.0f), CONDUIT(false, 0.4f), SOLAR_PANEL(true, 1.0f),
    ICE_SPUR(true, 1.4f), GEYSER(false, 0.5f), LAVA_VENT(false, 0.4f), SPORE_POD(false, 0.9f),
    EGG_CLUSTER(false, 0.6f), BONE_PILE(false, 0.8f), RIBCAGE(true, 2.4f), SKULL_LARGE(true, 1.6f),
    ROUNDEL_PANEL(false, 0.05f), TIME_ROTOR(true, 3.2f), CONSOLE_PLINTH(true, 1.2f),
    HATSTAND(false, 1.8f), ARMCHAIR(true, 0.8f), GRANDFATHER_CLOCK(true, 2.0f),
    SHELF_JUNK(true, 1.6f), POOL_EDGE(false, 0.2f), FOUNTAIN(true, 1.2f), HEDGE_BALL(true, 1.2f),
    SUPPLY_CACHE(false, 0.6f), ARTEFACT(false, 0.5f), LORE_SLATE(false, 0.9f), RIFT_VENT(false, 0.6f),
    MYTH_MARK(false, 0.6f), MYTH_SHRINE(true, 1.6f), MYTH_STATUE(true, 2.4f), MYTH_BANNER(false, 2.0f)
}

/**
 * A square patch of somewhere. Square on purpose — it makes the four camera
 * rotations a straight index flip rather than a special case.
 */
class TileMap(val size: Int) {
    val ground = ByteArray(size * size)
    val elev = ByteArray(size * size)
    val wall = ByteArray(size * size)
    val prop = ShortArray(size * size)
    /** Baked shade, 0..255, applied on top of the material colour. */
    val shade = ByteArray(size * size)
    /** Per-tile colour jitter so identical materials do not look tiled. */
    val tint = ByteArray(size * size)

    fun idx(x: Int, y: Int): Int = y * size + x

    fun inBounds(x: Int, y: Int): Boolean = x >= 0 && y >= 0 && x < size && y < size

    fun groundAt(x: Int, y: Int): Ground =
        if (!inBounds(x, y)) Ground.NONE else GROUNDS[ground[idx(x, y)].toInt() and 0xFF]

    fun setGround(x: Int, y: Int, g: Ground) {
        if (inBounds(x, y)) ground[idx(x, y)] = g.ordinal.toByte()
    }

    fun wallAt(x: Int, y: Int): Wall =
        if (!inBounds(x, y)) Wall.NONE else WALLS[wall[idx(x, y)].toInt() and 0xFF]

    fun setWall(x: Int, y: Int, w: Wall) {
        if (inBounds(x, y)) wall[idx(x, y)] = w.ordinal.toByte()
    }

    fun propAt(x: Int, y: Int): Prop =
        if (!inBounds(x, y)) Prop.NONE else PROPS[prop[idx(x, y)].toInt()]

    fun setProp(x: Int, y: Int, p: Prop) {
        if (inBounds(x, y)) prop[idx(x, y)] = p.ordinal.toShort()
    }

    fun elevAt(x: Int, y: Int): Int = if (!inBounds(x, y)) 0 else elev[idx(x, y)].toInt() and 0xFF

    fun setElev(x: Int, y: Int, e: Int) {
        if (inBounds(x, y)) elev[idx(x, y)] = e.coerceIn(0, 60).toByte()
    }

    /** Can a person stand here? */
    fun walkable(x: Int, y: Int): Boolean {
        if (!inBounds(x, y)) return false
        val i = idx(x, y)
        if (WALLS[wall[i].toInt() and 0xFF] != Wall.NONE && WALLS[wall[i].toInt() and 0xFF] != Wall.DOORWAY) return false
        if (PROPS[prop[i].toInt()].blocks) return false
        val g = GROUNDS[ground[i].toInt() and 0xFF]
        if (g == Ground.NONE || g == Ground.LAVA) return false
        return true
    }

    /** Water is walkable but slow — you wade. */
    fun slow(x: Int, y: Int): Boolean {
        val g = groundAt(x, y)
        return g == Ground.WATER || g == Ground.MUD || g == Ground.TALL_GRASS || g == Ground.RUBBLE
    }

    /** Bakes a cheap ambient shade so walls and elevation read as solid. */
    fun bakeShade() {
        for (y in 0 until size) {
            for (x in 0 until size) {
                val i = idx(x, y)
                var s = 200
                val e = elevAt(x, y)
                // Slope lighting: the sun is off to the north-west.
                val dn = e - elevAt(x, y - 1)
                val dw = e - elevAt(x - 1, y)
                s += (dn * 6) + (dw * 4)
                // Walls cast onto the tiles in front of them.
                if (wallAt(x, y - 1) != Wall.NONE) s -= 26
                if (wallAt(x - 1, y) != Wall.NONE) s -= 20
                if (wallAt(x - 1, y - 1) != Wall.NONE) s -= 12
                if (propAt(x, y - 1).tall > 1.4f) s -= 14
                shade[i] = s.coerceIn(70, 255).toByte()
            }
        }
    }

    companion object {
        val GROUNDS = Ground.entries.toTypedArray()
        val WALLS = Wall.entries.toTypedArray()
        val PROPS = Prop.entries.toTypedArray()
    }
}
