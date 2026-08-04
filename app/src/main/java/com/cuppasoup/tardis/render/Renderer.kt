package com.cuppasoup.tardis.render

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import com.cuppasoup.tardis.core.Rng
import com.cuppasoup.tardis.tardis.DesktopTheme
import com.cuppasoup.tardis.tardis.ExteriorShell
import com.cuppasoup.tardis.world.Actor
import com.cuppasoup.tardis.world.Biome
import com.cuppasoup.tardis.world.Ground
import com.cuppasoup.tardis.world.Prop
import com.cuppasoup.tardis.world.TileMap
import com.cuppasoup.tardis.world.Wall
import com.cuppasoup.tardis.world.Weather
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Turns a material plus a biome into an actual colour. */
object Materials {

    fun ground(biome: Biome, g: Ground, tint: Int, themeFloor: Int = 0): Int {
        val t = ((tint and 0xFF) shr 6) / 3f
        val base = when (g) {
            Ground.GRASS -> Sprites.mix(biome.groundA, biome.veg, 0.35f)
            Ground.TALL_GRASS -> Sprites.mix(biome.veg, biome.groundB, 0.25f)
            Ground.SOIL -> biome.groundA
            Ground.MOSS -> Sprites.mix(biome.veg, biome.groundB, 0.5f)
            Ground.ROCK -> biome.rock
            Ground.GRAVEL -> Sprites.mix(biome.rock, biome.groundB, 0.45f)
            Ground.SAND -> Sprites.mix(biome.groundB, biome.accent, 0.45f)
            Ground.MUD -> Sprites.shade(biome.groundA, 0.78f)
            Ground.SNOW -> 0xFFD6E2EA.toInt()
            Ground.ICE -> 0xFFAECAD8.toInt()
            Ground.ASH -> Sprites.shade(biome.groundA, 0.86f)
            Ground.LAVA -> 0xFFC85226.toInt()
            Ground.WATER -> biome.liquid
            Ground.ROAD -> Sprites.shade(biome.rock, 0.86f)
            Ground.PAVING -> Sprites.mix(biome.rock, biome.groundB, 0.3f)
            Ground.COBBLE -> Sprites.shade(biome.rock, 0.92f)
            Ground.TRACK -> Sprites.shade(biome.groundA, 0.88f)
            Ground.FLOOR -> if (themeFloor != 0) themeFloor else Sprites.mix(biome.rock, biome.groundB, 0.5f)
            Ground.GRATE -> Sprites.shade(if (themeFloor != 0) themeFloor else biome.rock, 0.72f)
            Ground.CARPET -> Sprites.mix(biome.accent, biome.groundA, 0.5f)
            Ground.WOOD_FLOOR -> 0xFF6A5238.toInt()
            Ground.METAL_FLOOR -> Sprites.mix(biome.rock, 0xFF6E7278.toInt(), 0.5f)
            Ground.TILE_FLOOR -> Sprites.mix(biome.groundB, 0xFFB0B4B0.toInt(), 0.45f)
            Ground.CRYSTAL -> biome.accent
            Ground.FUNGUS -> Sprites.mix(biome.veg, biome.accent, 0.4f)
            Ground.BONE -> 0xFFBCB4A0.toInt()
            Ground.GLASSED -> Sprites.mix(biome.groundB, 0xFF8CA0AE.toInt(), 0.4f)
            Ground.SALT -> 0xFFC8C6B8.toInt()
            Ground.PLATED -> Sprites.mix(biome.rock, biome.groundB, 0.6f)
            Ground.RUBBLE -> Sprites.shade(biome.rock, 0.8f)
            Ground.FIELD -> Sprites.mix(biome.groundB, biome.accent, 0.35f)
            else -> biome.groundA
        }
        // Per-tile jitter, so a field of grass is not one flat colour.
        return Sprites.shade(base, 0.90f + t * 0.20f)
    }

    fun wall(biome: Biome, w: Wall, themeWall: Int = 0, themeAccent: Int = 0): Int = when (w) {
        Wall.STONE -> biome.rock
        Wall.BRICK -> 0xFF6E4A3C.toInt()
        Wall.WOOD -> 0xFF5E4630.toInt()
        Wall.METAL, Wall.BULKHEAD -> Sprites.mix(biome.rock, 0xFF6A7076.toInt(), 0.55f)
        Wall.GLASS, Wall.WINDOW_WALL -> Sprites.mix(biome.rock, 0xFF8AA8B8.toInt(), 0.5f)
        Wall.HEDGE -> biome.veg
        Wall.ICE_WALL -> 0xFFA8C4D4.toInt()
        Wall.CONCRETE -> Sprites.shade(biome.rock, 1.05f)
        Wall.ROUNDEL -> if (themeWall != 0) themeWall else biome.rock
        Wall.CRYSTAL_WALL -> biome.accent
        Wall.FENCE -> 0xFF5A4A38.toInt()
        Wall.RUBBLE_WALL -> Sprites.shade(biome.rock, 0.82f)
        Wall.BONE_WALL -> 0xFFB4AC98.toInt()
        Wall.PLASTER -> 0xFFAFA79A.toInt()
        else -> biome.rock
    }

    fun propColour(biome: Biome, p: Prop, themeAccent: Int = 0): Int = when (p) {
        Prop.TREE, Prop.PINE, Prop.PALM, Prop.ALIEN_TREE, Prop.DEAD_TREE -> 0xFF5A4630.toInt()
        Prop.BUSH, Prop.REEDS, Prop.HEDGE_BALL -> biome.veg
        Prop.CRYSTAL_SPIRE, Prop.ICE_SPUR -> biome.accent
        Prop.MYTH_MARK, Prop.MYTH_SHRINE, Prop.MYTH_STATUE, Prop.MYTH_BANNER -> biome.rock
        Prop.TIME_ROTOR, Prop.CONSOLE_PLINTH -> if (themeAccent != 0) themeAccent else biome.rock
        Prop.LORE_SLATE -> Sprites.shade(biome.rock, 0.9f)
        Prop.ARTEFACT -> biome.accent
        else -> Sprites.mix(biome.rock, biome.groundA, 0.4f)
    }

    fun propAccent(biome: Biome, p: Prop, themeGlow: Int = 0): Int = when (p) {
        Prop.TREE, Prop.PINE, Prop.PALM, Prop.ALIEN_TREE -> biome.veg
        Prop.FUNGUS_CAP, Prop.SPORE_POD -> biome.accent
        Prop.TIME_ROTOR, Prop.CONSOLE_PLINTH -> if (themeGlow != 0) themeGlow else biome.accent
        Prop.NEON_SIGN, Prop.HOLO_SIGN, Prop.LAMP_POST -> biome.accent
        Prop.ARTEFACT, Prop.MYTH_MARK, Prop.MYTH_SHRINE, Prop.MYTH_STATUE -> 0xFF9AD8E8.toInt()
        else -> biome.accent
    }
}

/**
 * Draws the world.
 *
 * A back-to-front pass over view-space tiles, which is what makes the angled
 * camera work: everything drawn later overlaps everything drawn earlier, so
 * walls hide what is behind them and a figure walking north disappears behind
 * a hedge exactly when they should.
 */
class Renderer {

    var camX = 0f
    var camY = 0f
    var zoom = 1.0f
    var rotation = 0

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val solid = Paint(Paint.ANTI_ALIAS_FLAG)
    private val skirt = Path()
    private val buckets = HashMap<Int, MutableList<Drawable>>(128)

    /** Something standing on a tile that needs to be sorted with the terrain. */
    class Drawable(val kind: Int, val fx: Float, val fy: Float, val payload: Any?, val tint: Int, val facing: Int)

    fun centreOn(wx: Float, wy: Float, elev: Float, n: Int, screenW: Int, screenH: Int) {
        val vx = Iso.viewXf(wx, wy, n, rotation)
        val vy = Iso.viewYf(wx, wy, n, rotation)
        camX = screenW / 2f - Iso.screenX(vx, vy, zoom)
        camY = screenH / 2f - Iso.screenY(vx, vy, elev, zoom)
    }

    fun screenOf(wx: Float, wy: Float, elev: Float, n: Int): FloatArray {
        val vx = Iso.viewXf(wx, wy, n, rotation)
        val vy = Iso.viewYf(wx, wy, n, rotation)
        return floatArrayOf(camX + Iso.screenX(vx, vy, zoom), camY + Iso.screenY(vx, vy, elev, zoom))
    }

    /** Screen point -> world tile, for tap-to-walk. */
    fun worldOf(sx: Float, sy: Float, n: Int, elev: Float): FloatArray {
        val px = (sx - camX) / zoom
        val py = (sy - camY + elev * Iso.ELEV * zoom) / zoom
        val vx = (py / Iso.TILE_HH + px / Iso.TILE_HW) * 0.5f
        val vy = (py / Iso.TILE_HH - px / Iso.TILE_HW) * 0.5f
        return when (rotation and 3) {
            0 -> floatArrayOf(vx, vy)
            1 -> floatArrayOf(n - vy, vx)
            2 -> floatArrayOf(n - vx, n - vy)
            else -> floatArrayOf(vy, n - vx)
        }
    }

    // ------------------------------------------------------------------ sky

    fun drawSky(c: Canvas, w: Int, h: Int, biome: Biome, timeOfDay: Float, indoors: Boolean) {
        if (indoors) {
            solid.shader = null
            solid.color = Sprites.shade(biome.skyTop, 0.6f)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), solid)
            return
        }
        val night = nightAmount(timeOfDay)
        val top = Sprites.mix(biome.skyTop, 0xFF07080F.toInt(), night)
        val low = Sprites.mix(biome.skyLow, 0xFF12141F.toInt(), night)
        // Two bands is enough at this scale, and avoids allocating a shader.
        solid.shader = null
        solid.color = top
        c.drawRect(0f, 0f, w.toFloat(), h * 0.55f, solid)
        solid.color = low
        c.drawRect(0f, h * 0.55f, w.toFloat(), h.toFloat(), solid)
        solid.color = Sprites.mix(top, low, 0.5f)
        c.drawRect(0f, h * 0.5f, w.toFloat(), h * 0.6f, solid)

        if (night > 0.45f) {
            solid.color = (((night - 0.45f) * 380).toInt().coerceIn(0, 200) shl 24) or 0x00E8ECF4
            val rng = Rng(1234L)
            repeat(90) {
                c.drawCircle(rng.nextFloat(0f, w.toFloat()), rng.nextFloat(0f, h * 0.55f), rng.nextFloat(0.6f, 1.7f), solid)
            }
        }
    }

    fun nightAmount(timeOfDay: Float): Float {
        // 0 = midnight, 0.5 = midday.
        val d = abs(timeOfDay - 0.5f) * 2f
        return (d * d).coerceIn(0f, 1f)
    }

    // ---------------------------------------------------------------- world

    fun drawWorld(
        c: Canvas, map: TileMap, biome: Biome, screenW: Int, screenH: Int,
        extras: List<Drawable>, theme: DesktopTheme?, timeOfDay: Float, indoors: Boolean
    ) {
        val n = map.size
        val themeFloor = theme?.floor ?: 0
        val themeWall = theme?.roundel ?: 0
        val themeAccent = theme?.rotor ?: 0
        val themeGlow = theme?.glow ?: 0

        buckets.clear()
        for (d in extras) {
            val tx = d.fx.toInt().coerceIn(0, n - 1)
            val ty = d.fy.toInt().coerceIn(0, n - 1)
            buckets.getOrPut(ty * n + tx) { ArrayList(2) }.add(d)
        }

        val tw = Iso.TILE_HW * 2f * zoom
        val th = Iso.TILE_HH * 2f * zoom
        val scale = zoom / Sprites.BASE
        val margin = 220f * zoom

        for (vy in 0 until n) {
            for (vx in 0 until n) {
                val wx = Iso.worldX(vx, vy, n, rotation)
                val wy = Iso.worldY(vx, vy, n, rotation)
                val i = wy * n + wx
                val elev = map.elev[i].toInt() and 0xFF

                val sx = camX + Iso.screenX(vx.toFloat(), vy.toFloat(), zoom)
                val sy = camY + Iso.screenY(vx.toFloat(), vy.toFloat(), elev.toFloat(), zoom)
                if (sx < -tw - margin || sx > screenW + tw + margin) continue
                if (sy < -th - margin || sy > screenH + th + margin) continue

                val g = TileMap.GROUNDS[map.ground[i].toInt() and 0xFF]
                if (g != Ground.NONE) {
                    val sh = Sprites.quantiseShade((map.shade[i].toInt() and 0xFF) / 200f)
                    var col = Materials.ground(biome, g, map.tint[i].toInt() and 0xFF, themeFloor)
                    col = Sprites.shade(col, sh)

                    // A skirt below the tile wherever the ground drops away in front.
                    val fe = min(neighbourElev(map, vx + 1, vy, n), neighbourElev(map, vx, vy + 1, n))
                    if (elev > fe) drawSkirt(c, sx, sy, tw, th, (elev - fe) * Iso.ELEV * zoom, col)

                    val bmp = Sprites.ground(col)
                    c.save()
                    c.translate(sx - tw * 0.5f, sy)
                    c.scale(scale, scale)
                    c.drawBitmap(bmp, 0f, 0f, paint)
                    c.restore()
                }

                val w = TileMap.WALLS[map.wall[i].toInt() and 0xFF]
                if (w != Wall.NONE && w != Wall.DOORWAY) {
                    val sh = Sprites.quantiseShade((map.shade[i].toInt() and 0xFF) / 210f)
                    val col = Sprites.shade(Materials.wall(biome, w, themeWall, themeAccent), sh)
                    val storeys = if (w == Wall.FENCE) 0.5f else 1f
                    val bmp = Sprites.wall(w, col, storeys)
                    c.save()
                    c.translate(sx - tw * 0.5f, sy - (bmp.height - Iso.TILE_HH * 2f * Sprites.BASE) * scale)
                    c.scale(scale, scale)
                    c.drawBitmap(bmp, 0f, 0f, paint)
                    c.restore()
                }

                val p = TileMap.PROPS[map.prop[i].toInt()]
                if (p != Prop.NONE) {
                    val col = Materials.propColour(biome, p, themeAccent)
                    val acc = Materials.propAccent(biome, p, themeGlow)
                    val variant = (map.tint[i].toInt() and 0x03)
                    val bmp = Sprites.prop(p, col, acc, variant)
                    c.save()
                    c.translate(sx - tw * 0.5f, sy - (bmp.height - Iso.TILE_HH * 2f * Sprites.BASE) * scale)
                    c.scale(scale, scale)
                    c.drawBitmap(bmp, 0f, 0f, paint)
                    c.restore()
                }

                buckets[i]?.let { list ->
                    for (d in list) drawExtra(c, d, n, map, screenW, screenH)
                }
            }
        }
    }

    private fun neighbourElev(map: TileMap, vx: Int, vy: Int, n: Int): Int {
        if (vx < 0 || vy < 0 || vx >= n || vy >= n) return 0
        val wx = Iso.worldX(vx, vy, n, rotation)
        val wy = Iso.worldY(vx, vy, n, rotation)
        if (wx < 0 || wy < 0 || wx >= n || wy >= n) return 0
        return map.elev[wy * n + wx].toInt() and 0xFF
    }

    private fun drawSkirt(c: Canvas, sx: Float, sy: Float, tw: Float, th: Float, drop: Float, col: Int) {
        val hw = tw * 0.5f
        val hh = th * 0.5f
        skirt.reset()
        skirt.moveTo(sx - hw, sy + hh)
        skirt.lineTo(sx, sy + th)
        skirt.lineTo(sx, sy + th + drop)
        skirt.lineTo(sx - hw, sy + hh + drop)
        skirt.close()
        solid.shader = null
        solid.color = Sprites.shade(col, 0.66f)
        c.drawPath(skirt, solid)
        skirt.reset()
        skirt.moveTo(sx + hw, sy + hh)
        skirt.lineTo(sx, sy + th)
        skirt.lineTo(sx, sy + th + drop)
        skirt.lineTo(sx + hw, sy + hh + drop)
        skirt.close()
        solid.color = Sprites.shade(col, 0.5f)
        c.drawPath(skirt, solid)
    }

    private fun drawExtra(c: Canvas, d: Drawable, n: Int, map: TileMap, screenW: Int, screenH: Int) {
        val tx = d.fx.toInt().coerceIn(0, n - 1)
        val ty = d.fy.toInt().coerceIn(0, n - 1)
        val elev = map.elev[ty * n + tx].toInt() and 0xFF
        val vx = Iso.viewXf(d.fx, d.fy, n, rotation)
        val vy = Iso.viewYf(d.fx, d.fy, n, rotation)
        val sx = camX + Iso.screenX(vx, vy, zoom)
        val sy = camY + Iso.screenY(vx, vy, elev.toFloat(), zoom)
        if (sx < -300f || sx > screenW + 300f || sy < -400f || sy > screenH + 400f) return
        val scale = zoom / Sprites.BASE

        when (d.kind) {
            KIND_ACTOR -> {
                val a = d.payload as Actor
                val bmp = Sprites.actor(d.tint, skinFor(a), d.facing, actorKindIndex(a), actorHeight(a))
                c.save()
                c.translate(sx - bmp.width * scale * 0.5f, sy - bmp.height * scale + Iso.TILE_HH * zoom)
                c.scale(scale, scale)
                c.drawBitmap(bmp, 0f, 0f, paint)
                c.restore()
            }
            KIND_PLAYER -> {
                val bmp = Sprites.actor(d.tint, 0xFFD8B48A.toInt(), d.facing, 0, 1.05f)
                c.save()
                c.translate(sx - bmp.width * scale * 0.5f, sy - bmp.height * scale + Iso.TILE_HH * zoom)
                c.scale(scale, scale)
                c.drawBitmap(bmp, 0f, 0f, paint)
                c.restore()
            }
            KIND_TARDIS -> {
                val shell = d.payload as ExteriorShell
                val bmp = Sprites.tardis(shell, true, d.facing)
                c.save()
                c.translate(sx - bmp.width * scale * 0.5f, sy - bmp.height * scale + Iso.TILE_HH * zoom * 1.4f)
                c.scale(scale, scale)
                c.drawBitmap(bmp, 0f, 0f, paint)
                c.restore()
            }
            KIND_MARKER -> {
                solid.shader = null
                val pulse = 0.6f + 0.4f * sin((d.tint / 40f).toDouble()).toFloat()
                solid.color = (((110 * pulse).toInt()) shl 24) or 0x00F0D28A
                c.drawCircle(sx, sy + Iso.TILE_HH * zoom, 26f * zoom * pulse, solid)
                solid.color = 0xC0F4E0A8.toInt()
                c.drawCircle(sx, sy - 30f * zoom, 4.5f * zoom, solid)
            }
        }
    }

    private fun actorKindIndex(a: Actor): Int = when (a.kind) {
        com.cuppasoup.tardis.world.ActorKind.ROBOT -> 1
        com.cuppasoup.tardis.world.ActorKind.BEAST -> 2
        com.cuppasoup.tardis.world.ActorKind.FLOATER -> 3
        else -> 0
    }

    private fun actorHeight(a: Actor): Float = when (a.kind) {
        com.cuppasoup.tardis.world.ActorKind.TALL -> 1.3f
        com.cuppasoup.tardis.world.ActorKind.SMALL, com.cuppasoup.tardis.world.ActorKind.BEAST -> 0.7f
        else -> 1f
    }

    private fun skinFor(a: Actor): Int {
        val r = Rng(a.seed)
        return r.pick(intArrayOf(0xFFD8B48A.toInt(), 0xFFB08A5E.toInt(), 0xFF8A6242.toInt(), 0xFF5E4432.toInt(), 0xFFE0C4A0.toInt()))
    }

    // ------------------------------------------------------------ atmosphere

    /** Time of day tint and weather, over the top of everything. */
    fun drawAtmosphere(c: Canvas, w: Int, h: Int, weather: Weather, timeOfDay: Float, t: Float, indoors: Boolean) {
        val night = if (indoors) 0f else nightAmount(timeOfDay)
        if (night > 0.02f) {
            solid.shader = null
            solid.color = ((night * 150).toInt().coerceIn(0, 190) shl 24) or 0x00121A2E
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), solid)
        }
        // A warm cast at dawn and dusk.
        val golden = (1f - abs(abs(timeOfDay - 0.5f) * 2f - 0.62f) * 4f).coerceIn(0f, 1f)
        if (!indoors && golden > 0.02f) {
            solid.color = ((golden * 46).toInt() shl 24) or 0x00E09A46
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), solid)
        }

        when (weather) {
            Weather.RAIN, Weather.STORM -> drawRain(c, w, h, t, weather == Weather.STORM)
            Weather.SNOW -> drawFalling(c, w, h, t, 0xC8E8F0F8.toInt(), 160, 26f, 2.4f)
            Weather.ASHFALL -> drawFalling(c, w, h, t, 0x9AC0B4A8.toInt(), 130, 18f, 2.0f)
            Weather.SPORES -> drawFalling(c, w, h, t, 0x88D8A8E0.toInt(), 90, 12f, 2.8f)
            Weather.DUST -> {
                solid.shader = null
                solid.color = 0x44C8A468
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), solid)
                drawFalling(c, w, h, t, 0x66D8B888.toInt(), 120, 60f, 1.8f)
            }
            Weather.FOG -> {
                solid.shader = null
                solid.color = 0x3AB0BCC4
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), solid)
                solid.color = 0x28C0CCD4
                c.drawRect(0f, h * 0.55f, w.toFloat(), h.toFloat(), solid)
            }
            Weather.OVERCAST -> {
                solid.shader = null
                solid.color = 0x2A20262E
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), solid)
            }
            else -> {}
        }
    }

    private fun drawRain(c: Canvas, w: Int, h: Int, t: Float, heavy: Boolean) {
        solid.shader = null
        solid.color = if (heavy) 0x88AEC4D8.toInt() else 0x66A8C0D4.toInt()
        solid.strokeWidth = if (heavy) 2f else 1.4f
        val count = if (heavy) 240 else 130
        val rng = Rng(77L)
        for (i in 0 until count) {
            val bx = rng.nextFloat(-100f, w + 100f)
            val by = rng.nextFloat(0f, h.toFloat())
            val speed = rng.nextFloat(700f, 1400f)
            val y = (by + t * speed) % (h + 60f)
            val x = bx + y * 0.22f
            c.drawLine(x, y, x - 5f, y + 16f, solid)
        }
        if (heavy && ((t * 3f).toInt() % 17) == 0) {
            solid.color = 0x30FFFFFF
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), solid)
        }
    }

    private fun drawFalling(c: Canvas, w: Int, h: Int, t: Float, colour: Int, count: Int, speed: Float, size: Float) {
        solid.shader = null
        solid.color = colour
        val rng = Rng(991L)
        for (i in 0 until count) {
            val bx = rng.nextFloat(-40f, w + 40f)
            val by = rng.nextFloat(0f, h.toFloat())
            val s = speed * rng.nextFloat(0.5f, 1.6f)
            val y = (by + t * s) % (h + 40f)
            val x = bx + sin((y * 0.02f + i).toDouble()).toFloat() * 14f
            c.drawCircle(x, y, size * rng.nextFloat(0.5f, 1.2f), solid)
        }
    }

    /**
     * The time vortex. Drawn for the flight sequence — a tunnel of rotating
     * cloud that the ship falls down.
     */
    fun drawVortex(c: Canvas, w: Int, h: Int, t: Float, turbulence: Float, offX: Float, offY: Float) {
        solid.shader = null
        solid.color = 0xFF0A0716.toInt()
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), solid)

        val cx = w / 2f + offX
        val cy = h / 2f + offY
        val maxR = max(w, h) * 0.95f

        val rings = 26
        for (i in rings downTo 1) {
            val phase = (t * 0.55f + i * 0.11f) % 1f
            val r = maxR * (0.06f + phase * 1.05f)
            if (r < 6f) continue
            val alpha = ((1f - phase) * 150f).toInt().coerceIn(0, 255)
            val hue = i % 3
            solid.color = (alpha shl 24) or when (hue) {
                0 -> 0x00483AA0
                1 -> 0x00206A96
                else -> 0x006A3A9E
            }
            solid.style = Paint.Style.STROKE
            solid.strokeWidth = (14f - phase * 10f).coerceAtLeast(1.5f)
            val wob = sin((t * 2.2f + i).toDouble()).toFloat() * turbulence * 26f
            c.drawCircle(cx + wob, cy + wob * 0.6f, r, solid)
        }
        // Streaks along the tunnel.
        solid.style = Paint.Style.STROKE
        val rng = Rng(31337L)
        for (i in 0 until 60) {
            val a = rng.nextFloat(0f, 6.283f) + t * 0.3f
            val phase = (t * 0.8f + rng.nextFloat(0f, 1f)) % 1f
            val r0 = maxR * phase * 0.4f
            val r1 = maxR * phase * 1.05f
            solid.color = (((1f - phase) * 120).toInt().coerceIn(0, 255) shl 24) or 0x00A8C4F0
            solid.strokeWidth = 2f
            c.drawLine(
                cx + cos(a.toDouble()).toFloat() * r0, cy + sin(a.toDouble()).toFloat() * r0 * 0.72f,
                cx + cos(a.toDouble()).toFloat() * r1, cy + sin(a.toDouble()).toFloat() * r1 * 0.72f, solid
            )
        }
        solid.style = Paint.Style.FILL
        // The eye of it.
        solid.color = 0xFFE8E0FF.toInt()
        c.drawCircle(cx, cy, 8f + sin((t * 4f).toDouble()).toFloat() * 2f, solid)
        solid.color = 0x66FFFFFF
        c.drawCircle(cx, cy, 22f, solid)
    }

    companion object {
        const val KIND_ACTOR = 0
        const val KIND_PLAYER = 1
        const val KIND_TARDIS = 2
        const val KIND_MARKER = 3
    }
}
