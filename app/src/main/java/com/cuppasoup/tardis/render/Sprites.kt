package com.cuppasoup.tardis.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.cuppasoup.tardis.core.Rng
import com.cuppasoup.tardis.tardis.ExteriorShell
import com.cuppasoup.tardis.tardis.ShellForm
import com.cuppasoup.tardis.world.Prop
import com.cuppasoup.tardis.world.Wall
import kotlin.math.max
import kotlin.math.min

/**
 * Every graphic in the game is drawn here, in code, and cached as a bitmap.
 *
 * There are no image assets — a world of a thousand planets across a hundred
 * thousand eras cannot be hand-painted, and shipping it as art would be
 * gigabytes of files that all still look the same. Instead the palette comes
 * from the biome, the shape comes from the prop, and the two are combined at
 * runtime. It also means the whole game is a few megabytes.
 */
object Sprites {

    /** Sprites are rendered at this scale and drawn down to the camera zoom. */
    const val BASE = 1.6f

    private const val MAX_CACHE = 900

    private val cache = LinkedHashMap<Long, Bitmap>(256, 0.75f, true)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Ground tiles repeat heavily, so a one-entry cache in front of the map pays. */
    private var lastGroundKey = 0L
    private var lastGroundBmp: Bitmap? = null

    /**
     * Cache keys are a 64-bit mix rather than bit-packing. Packing was silently
     * overlapping the colour field with the type tag and handing back the wrong
     * sprite for some combinations.
     */
    private fun keyOf(tag: Int, vararg parts: Int): Long {
        var h = -3750763034362895579L xor (tag.toLong() * 1099511628211L)
        for (p in parts) {
            h = (h xor p.toLong()) * 1099511628211L
            h = h xor (h ushr 29)
        }
        return h
    }

    fun clear() {
        lastGroundKey = 0L
        lastGroundBmp = null
        for (b in cache.values) b.recycle()
        cache.clear()
    }

    private fun put(key: Long, b: Bitmap): Bitmap {
        cache[key] = b
        while (cache.size > MAX_CACHE) {
            val it = cache.entries.iterator()
            if (!it.hasNext()) break
            val e = it.next()
            it.remove()
            if (e.value === lastGroundBmp) {
                lastGroundBmp = null
                lastGroundKey = 0L
            }
            e.value.recycle()
        }
        return b
    }

    // ------------------------------------------------------------ colour help

    fun shade(c: Int, f: Float): Int {
        val a = (c ushr 24) and 0xFF
        val r = (((c shr 16) and 0xFF) * f).toInt().coerceIn(0, 255)
        val g = (((c shr 8) and 0xFF) * f).toInt().coerceIn(0, 255)
        val b = ((c and 0xFF) * f).toInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun mix(a: Int, b: Int, t: Float): Int {
        val ia = 1f - t
        val al = (((a ushr 24) and 0xFF) * ia + ((b ushr 24) and 0xFF) * t).toInt().coerceIn(0, 255)
        val r = (((a shr 16) and 0xFF) * ia + ((b shr 16) and 0xFF) * t).toInt().coerceIn(0, 255)
        val g = (((a shr 8) and 0xFF) * ia + ((b shr 8) and 0xFF) * t).toInt().coerceIn(0, 255)
        val bl = ((a and 0xFF) * ia + (b and 0xFF) * t).toInt().coerceIn(0, 255)
        return (al shl 24) or (r shl 16) or (g shl 8) or bl
    }

    /**
     * Shading is continuous per tile, which would mint a fresh bitmap for
     * almost every tile on screen. Snapping it to six steps is invisible at
     * this scale and keeps the cache to a few hundred entries.
     */
    fun quantiseShade(f: Float): Float = (Math.round(f * 6f) / 6f).coerceIn(0.35f, 1.3f)

    /** Drops colour resolution so the sprite cache does not explode. */
    fun quantise(c: Int): Int {
        val r = ((c shr 16) and 0xFF) and 0xF8
        val g = ((c shr 8) and 0xFF) and 0xF8
        val b = (c and 0xFF) and 0xF8
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    // ------------------------------------------------------------ ground tile

    private fun tileW(): Int = (Iso.TILE_HW * 2f * BASE).toInt() + 2
    private fun tileH(): Int = (Iso.TILE_HH * 2f * BASE).toInt() + 2

    /** A single flat diamond, lit and edged. */
    fun ground(colour: Int): Bitmap {
        val q = quantise(colour)
        val key = keyOf(1, q)
        val cached = lastGroundBmp
        if (key == lastGroundKey && cached != null && !cached.isRecycled) return cached
        cache[key]?.let {
            if (!it.isRecycled) {
                lastGroundKey = key
                lastGroundBmp = it
                return it
            }
        }

        val w = tileW()
        val h = tileH()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val hw = w / 2f
        val hh = h / 2f

        val p = Path()
        p.moveTo(hw, 0.5f)
        p.lineTo(w - 0.5f, hh)
        p.lineTo(hw, h - 0.5f)
        p.lineTo(0.5f, hh)
        p.close()

        paint.style = Paint.Style.FILL
        paint.color = q
        c.drawPath(p, paint)

        // A faint highlight along the two upper edges reads as a lit surface.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.2f
        paint.color = shade(q, 1.14f)
        c.drawLine(0.5f, hh, hw, 0.5f, paint)
        c.drawLine(hw, 0.5f, w - 0.5f, hh, paint)
        paint.color = shade(q, 0.86f)
        c.drawLine(0.5f, hh, hw, h - 0.5f, paint)
        c.drawLine(hw, h - 0.5f, w - 0.5f, hh, paint)
        paint.style = Paint.Style.FILL

        lastGroundKey = key
        lastGroundBmp = bmp
        return put(key, bmp)
    }

    // ------------------------------------------------------------------ walls

    /** A wall slab: top face plus two visible sides. */
    fun wall(type: Wall, colour: Int, storeys: Float): Bitmap {
        val q = quantise(colour)
        val sh = (storeys * 4).toInt().coerceIn(1, 16)
        val key = keyOf(2, type.ordinal, sh, q)
        cache[key]?.let { if (!it.isRecycled) return it }

        val tw = tileW()
        val th = tileH()
        val hgt = (Iso.WALL_H * BASE * (sh / 4f)).toInt()
        val bmp = Bitmap.createBitmap(tw, th + hgt, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val hw = tw / 2f
        val hh = th / 2f

        val left = shade(q, 0.72f)
        val right = shade(q, 0.55f)
        val top = shade(q, 1.05f)

        // Left face.
        val lf = Path()
        lf.moveTo(0.5f, hh)
        lf.lineTo(hw, th - 0.5f)
        lf.lineTo(hw, th - 0.5f + hgt)
        lf.lineTo(0.5f, hh + hgt)
        lf.close()
        paint.color = left
        c.drawPath(lf, paint)

        // Right face.
        val rf = Path()
        rf.moveTo(tw - 0.5f, hh)
        rf.lineTo(hw, th - 0.5f)
        rf.lineTo(hw, th - 0.5f + hgt)
        rf.lineTo(tw - 0.5f, hh + hgt)
        rf.close()
        paint.color = right
        c.drawPath(rf, paint)

        // Top face.
        val tf = Path()
        tf.moveTo(hw, 0.5f)
        tf.lineTo(tw - 0.5f, hh)
        tf.lineTo(hw, th - 0.5f)
        tf.lineTo(0.5f, hh)
        tf.close()
        paint.color = top
        c.drawPath(tf, paint)

        decorateWall(c, type, q, tw, th, hgt, hw, hh)

        return put(key, bmp)
    }

    private fun decorateWall(c: Canvas, type: Wall, q: Int, tw: Int, th: Int, hgt: Int, hw: Float, hh: Float) {
        paint.style = Paint.Style.FILL
        when (type) {
            Wall.BRICK -> {
                paint.color = shade(q, 0.62f)
                var yy = hh + 6f
                var row = 0
                while (yy < hh + hgt) {
                    val off = if (row % 2 == 0) 0f else 7f
                    var xx = 2f + off
                    while (xx < hw - 2) {
                        c.drawRect(xx, yy, xx + 5f, yy + 1.2f, paint)
                        xx += 12f
                    }
                    xx = hw + 2f + off
                    while (xx < tw - 2) {
                        c.drawRect(xx, yy - 3f, xx + 5f, yy - 1.8f, paint)
                        xx += 12f
                    }
                    yy += 7f
                    row++
                }
            }
            Wall.ROUNDEL -> {
                // The famous circles. Two columns per visible face.
                paint.color = shade(q, 1.22f)
                val r = 6.5f
                var yy = hh + 14f
                while (yy < hh + hgt - 8) {
                    c.drawCircle(hw * 0.5f, yy, r, paint)
                    c.drawCircle(hw * 1.5f, yy - 8f, r, paint)
                    yy += 22f
                }
                paint.color = shade(q, 0.9f)
                yy = hh + 14f
                while (yy < hh + hgt - 8) {
                    c.drawCircle(hw * 0.5f, yy, r * 0.55f, paint)
                    c.drawCircle(hw * 1.5f, yy - 8f, r * 0.55f, paint)
                    yy += 22f
                }
            }
            Wall.WINDOW_WALL -> {
                paint.color = mix(q, 0xFF9EC8DC.toInt(), 0.72f)
                c.drawRect(6f, hh + 12f, hw - 5f, hh + hgt - 12f, paint)
                paint.color = mix(q, 0xFF7EA8C0.toInt(), 0.6f)
                c.drawRect(hw + 5f, hh + 8f, tw - 6f, hh + hgt - 16f, paint)
            }
            Wall.WOOD -> {
                paint.color = shade(q, 0.66f)
                var xx = 4f
                while (xx < hw - 2) {
                    c.drawRect(xx, hh + 4f, xx + 1.1f, hh + hgt - 2f, paint)
                    xx += 8f
                }
                xx = hw + 4f
                while (xx < tw - 3) {
                    c.drawRect(xx, hh + 1f, xx + 1.1f, hh + hgt - 6f, paint)
                    xx += 8f
                }
            }
            Wall.BULKHEAD, Wall.METAL -> {
                paint.color = shade(q, 0.78f)
                c.drawRect(3f, hh + hgt * 0.35f, hw - 3f, hh + hgt * 0.35f + 2.2f, paint)
                c.drawRect(hw + 3f, hh + hgt * 0.35f - 4f, tw - 3f, hh + hgt * 0.35f - 1.8f, paint)
                paint.color = shade(q, 1.16f)
                c.drawCircle(hw * 0.45f, hh + hgt * 0.7f, 2.2f, paint)
                c.drawCircle(hw * 1.55f, hh + hgt * 0.7f - 6f, 2.2f, paint)
            }
            Wall.HEDGE -> {
                paint.color = shade(q, 1.2f)
                val rng = Rng(4242L)
                repeat(26) {
                    val x = rng.nextFloat(2f, tw - 2f)
                    val y = rng.nextFloat(hh, hh + hgt)
                    c.drawCircle(x, y, rng.nextFloat(1.5f, 3.5f), paint)
                }
            }
            Wall.GLASS -> {
                paint.color = mix(q, 0xFFBEE0F0.toInt(), 0.55f)
                c.drawRect(4f, hh + 6f, hw - 4f, hh + hgt - 6f, paint)
                c.drawRect(hw + 4f, hh + 2f, tw - 4f, hh + hgt - 10f, paint)
            }
            Wall.RUBBLE_WALL, Wall.BONE_WALL -> {
                paint.color = shade(q, 0.6f)
                val rng = Rng(917L)
                repeat(18) {
                    val x = rng.nextFloat(2f, tw - 6f)
                    val y = rng.nextFloat(hh + 2f, hh + hgt - 4f)
                    c.drawRect(x, y, x + rng.nextFloat(3f, 7f), y + rng.nextFloat(2f, 5f), paint)
                }
            }
            Wall.STONE, Wall.CONCRETE, Wall.PLASTER -> {
                paint.color = shade(q, 0.66f)
                val rng = Rng(551L)
                repeat(12) {
                    val x = rng.nextFloat(2f, tw - 8f)
                    val y = rng.nextFloat(hh + 4f, hh + hgt - 6f)
                    c.drawRect(x, y, x + rng.nextFloat(5f, 10f), y + 1.1f, paint)
                }
            }
            else -> {}
        }
    }

    // ------------------------------------------------------------------ props

    fun prop(type: Prop, colour: Int, accent: Int, variant: Int): Bitmap {
        val q = quantise(colour)
        val qa = quantise(accent)
        val key = keyOf(3, type.ordinal, variant and 3, q, qa)
        cache[key]?.let { if (!it.isRecycled) return it }

        val tw = tileW()
        val th = tileH()
        val hgt = (Iso.WALL_H * BASE * max(0.4f, type.tall)).toInt().coerceAtLeast(8)
        val bmp = Bitmap.createBitmap(tw, th + hgt, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = tw / 2f
        // The base of the prop sits on the centre of the tile diamond.
        val baseY = th * 0.5f + hgt
        val rng = Rng(Rng.seedOf(type.ordinal.toLong(), variant.toLong(), 77L))

        paint.style = Paint.Style.FILL
        val widen = widthScale(type)
        if (widen != 1f) {
            c.save()
            c.scale(widen, 1f, cx, baseY)
        }
        when (type) {
            Prop.TREE, Prop.ALIEN_TREE, Prop.PALM -> drawTree(c, cx, baseY, hgt, q, qa, type, rng)
            Prop.PINE -> drawPine(c, cx, baseY, hgt, q, qa)
            Prop.DEAD_TREE -> drawDeadTree(c, cx, baseY, hgt, q, rng)
            Prop.FUNGUS_CAP -> drawMushroom(c, cx, baseY, hgt, q, qa)
            Prop.BUSH, Prop.HEDGE_BALL -> drawBlob(c, cx, baseY, hgt, qa, rng, 7)
            Prop.REEDS -> drawReeds(c, cx, baseY, hgt, qa, rng)
            Prop.SPORE_POD -> drawBlob(c, cx, baseY, hgt, qa, rng, 4)
            Prop.ROCK_SMALL -> drawRock(c, cx, baseY, hgt * 0.9f, q, rng)
            Prop.BOULDER, Prop.STALAGMITE -> drawRock(c, cx, baseY, hgt.toFloat(), q, rng)
            Prop.CRYSTAL_SPIRE, Prop.ICE_SPUR -> drawCrystal(c, cx, baseY, hgt, qa, rng)
            Prop.CRATE, Prop.CRATE_STACK, Prop.SUPPLY_CACHE, Prop.CRATE_OPEN ->
                drawBox(c, cx, baseY, hgt, q, qa, type == Prop.CRATE_OPEN)
            Prop.BARREL -> drawBarrel(c, cx, baseY, hgt, q, qa)
            Prop.LAMP_POST, Prop.TORCH, Prop.LANTERN, Prop.BRAZIER, Prop.ANTENNA ->
                drawPost(c, cx, baseY, hgt, q, qa, type)
            Prop.STREET_SIGN, Prop.SIGNPOST, Prop.HOLO_SIGN, Prop.NEON_SIGN ->
                drawSign(c, cx, baseY, hgt, q, qa, type)
            Prop.BENCH, Prop.TABLE, Prop.DESK, Prop.BED, Prop.ALTAR, Prop.ANVIL, Prop.TOMB ->
                drawSlab(c, cx, baseY, hgt, q, qa)
            Prop.CHAIR, Prop.ARMCHAIR -> drawChair(c, cx, baseY, hgt, q, qa)
            Prop.BOOKSHELF, Prop.CABINET, Prop.SHELF_JUNK, Prop.GRANDFATHER_CLOCK, Prop.LOOM ->
                drawCabinet(c, cx, baseY, hgt, q, qa, type)
            Prop.TERMINAL, Prop.CONTROL_PANEL, Prop.CONSOLE_BANK, Prop.SOLAR_PANEL ->
                drawPanel(c, cx, baseY, hgt, q, qa)
            Prop.PILLAR, Prop.COLUMN_BROKEN, Prop.OBELISK, Prop.BOLLARD, Prop.FENCE_POST ->
                drawPillar(c, cx, baseY, hgt, q, type)
            Prop.STATUE, Prop.MYTH_STATUE -> drawStatue(c, cx, baseY, hgt, q, qa, type == Prop.MYTH_STATUE)
            Prop.GRAVE -> drawGrave(c, cx, baseY, hgt, q)
            Prop.CAMPFIRE -> drawFire(c, cx, baseY, hgt, q, qa)
            Prop.WELL, Prop.FOUNTAIN -> drawWell(c, cx, baseY, hgt, q, qa)
            Prop.CART, Prop.MARKET_STALL, Prop.WRECKAGE -> drawCart(c, cx, baseY, hgt, q, qa, type)
            Prop.PIPE_RUN, Prop.CONDUIT -> drawPipe(c, cx, baseY, hgt, q, qa)
            Prop.VENT, Prop.DEBRIS, Prop.BONE_PILE, Prop.RUG, Prop.EGG_CLUSTER, Prop.POOL_EDGE,
            Prop.GEYSER, Prop.LAVA_VENT, Prop.RIFT_VENT -> drawGroundClutter(c, cx, baseY, q, qa, type, rng)
            Prop.PLANT_POT -> drawPot(c, cx, baseY, hgt, q, qa)
            Prop.RIBCAGE, Prop.SKULL_LARGE -> drawBones(c, cx, baseY, hgt, q, rng)
            Prop.BANNER, Prop.MYTH_BANNER -> drawBanner(c, cx, baseY, hgt, q, qa, type == Prop.MYTH_BANNER)
            Prop.TIME_ROTOR -> drawRotor(c, cx, baseY, hgt, q, qa)
            Prop.CONSOLE_PLINTH -> drawPlinth(c, cx, baseY, hgt, q, qa)
            Prop.HATSTAND -> drawHatstand(c, cx, baseY, hgt, q, qa)
            Prop.ARTEFACT -> drawArtefact(c, cx, baseY, hgt, qa)
            Prop.LORE_SLATE -> drawSlate(c, cx, baseY, hgt, q, qa)
            Prop.MYTH_MARK -> drawMythMark(c, cx, baseY, hgt, qa)
            Prop.MYTH_SHRINE -> drawShrine(c, cx, baseY, hgt, q, qa)
            Prop.ROUNDEL_PANEL -> drawGroundClutter(c, cx, baseY, q, qa, type, rng)
            else -> drawBox(c, cx, baseY, hgt, q, qa, false)
        }
        if (widen != 1f) c.restore()
        return put(key, bmp)
    }

    /** Foliage and rock painters size themselves from their height; the rest do not. */
    private fun widthScale(type: Prop): Float = when (type) {
        Prop.TREE, Prop.ALIEN_TREE, Prop.PALM, Prop.PINE, Prop.DEAD_TREE, Prop.FUNGUS_CAP,
        Prop.BUSH, Prop.HEDGE_BALL, Prop.SPORE_POD, Prop.ROCK_SMALL, Prop.BOULDER,
        Prop.STALAGMITE, Prop.CRYSTAL_SPIRE, Prop.ICE_SPUR, Prop.REEDS, Prop.RIBCAGE,
        Prop.SKULL_LARGE, Prop.RUG -> 1f
        else -> 1.95f
    }

    // -------- individual prop painters

    private fun drawTree(c: Canvas, cx: Float, by: Float, h: Int, trunk: Int, leaf: Int, t: Prop, rng: Rng) {
        val th = h * 0.42f
        paint.color = shade(trunk, 0.8f)
        c.drawRect(cx - 3f, by - th, cx + 3f, by, paint)
        if (t == Prop.PALM) {
            paint.color = leaf
            repeat(6) { i ->
                val a = i * 1.047f
                val ex = cx + kotlin.math.cos(a.toDouble()).toFloat() * 20f
                val ey = by - th - 6f + kotlin.math.sin(a.toDouble()).toFloat() * 7f
                paint.strokeWidth = 4f
                paint.style = Paint.Style.STROKE
                c.drawLine(cx, by - th, ex, ey, paint)
            }
            paint.style = Paint.Style.FILL
            return
        }
        val r = h * 0.30f
        paint.color = shade(leaf, 0.86f)
        c.drawCircle(cx, by - h * 0.62f, r, paint)
        paint.color = leaf
        c.drawCircle(cx - r * 0.3f, by - h * 0.70f, r * 0.78f, paint)
        paint.color = shade(leaf, 1.16f)
        c.drawCircle(cx - r * 0.45f, by - h * 0.78f, r * 0.42f, paint)
        if (t == Prop.ALIEN_TREE) {
            paint.color = shade(leaf, 1.3f)
            repeat(4) {
                c.drawCircle(cx + rng.nextFloat(-r, r), by - h * 0.6f + rng.nextFloat(-r * 0.6f, r * 0.4f), 2.4f, paint)
            }
        }
    }

    private fun drawPine(c: Canvas, cx: Float, by: Float, h: Int, trunk: Int, leaf: Int) {
        paint.color = shade(trunk, 0.75f)
        c.drawRect(cx - 2.5f, by - h * 0.22f, cx + 2.5f, by, paint)
        var w = h * 0.30f
        var y = by - h * 0.18f
        var i = 0
        while (i < 4) {
            val p = Path()
            p.moveTo(cx, y - h * 0.30f)
            p.lineTo(cx + w, y)
            p.lineTo(cx - w, y)
            p.close()
            paint.color = shade(leaf, 0.82f + i * 0.09f)
            c.drawPath(p, paint)
            y -= h * 0.19f
            w *= 0.78f
            i++
        }
    }

    private fun drawDeadTree(c: Canvas, cx: Float, by: Float, h: Int, trunk: Int, rng: Rng) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = shade(trunk, 0.72f)
        c.drawLine(cx, by, cx, by - h * 0.62f, paint)
        paint.strokeWidth = 2.4f
        repeat(5) {
            val y = by - h * rng.nextFloat(0.32f, 0.6f)
            val dir = if (rng.bool()) 1f else -1f
            c.drawLine(cx, y, cx + dir * rng.nextFloat(8f, 18f), y - rng.nextFloat(6f, 16f), paint)
        }
        paint.style = Paint.Style.FILL
    }

    private fun drawMushroom(c: Canvas, cx: Float, by: Float, h: Int, stem: Int, cap: Int) {
        paint.color = shade(stem, 1.05f)
        c.drawRect(cx - 3.5f, by - h * 0.5f, cx + 3.5f, by, paint)
        paint.color = cap
        val r = RectF(cx - h * 0.32f, by - h * 0.78f, cx + h * 0.32f, by - h * 0.36f)
        c.drawArc(r, 180f, 180f, true, paint)
        paint.color = shade(cap, 1.25f)
        c.drawCircle(cx - 5f, by - h * 0.58f, 2.6f, paint)
        c.drawCircle(cx + 6f, by - h * 0.62f, 2.0f, paint)
    }

    private fun drawBlob(c: Canvas, cx: Float, by: Float, h: Int, col: Int, rng: Rng, n: Int) {
        repeat(n) {
            paint.color = shade(col, rng.nextFloat(0.82f, 1.18f))
            c.drawCircle(cx + rng.nextFloat(-9f, 9f), by - rng.nextFloat(2f, h * 0.8f), rng.nextFloat(4f, 8f), paint)
        }
    }

    private fun drawReeds(c: Canvas, cx: Float, by: Float, h: Int, col: Int, rng: Rng) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.8f
        repeat(9) {
            paint.color = shade(col, rng.nextFloat(0.8f, 1.2f))
            val x = cx + rng.nextFloat(-10f, 10f)
            c.drawLine(x, by, x + rng.nextFloat(-4f, 4f), by - rng.nextFloat(h * 0.4f, h * 0.95f), paint)
        }
        paint.style = Paint.Style.FILL
    }

    private fun drawRock(c: Canvas, cx: Float, by: Float, h: Float, col: Int, rng: Rng) {
        val p = Path()
        val n = 7
        for (i in 0 until n) {
            val a = (i.toFloat() / n) * 6.283f
            val r = h * rng.nextFloat(0.28f, 0.46f)
            val x = cx + kotlin.math.cos(a.toDouble()).toFloat() * r
            val y = by - h * 0.3f + kotlin.math.sin(a.toDouble()).toFloat() * r * 0.62f
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        paint.color = col
        c.drawPath(p, paint)
        paint.color = shade(col, 1.18f)
        c.drawCircle(cx - h * 0.12f, by - h * 0.42f, h * 0.12f, paint)
    }

    private fun drawCrystal(c: Canvas, cx: Float, by: Float, h: Int, col: Int, rng: Rng) {
        repeat(3) { i ->
            val ox = cx + (i - 1) * 7f
            val hh = h * rng.nextFloat(0.55f, 1f)
            val p = Path()
            p.moveTo(ox, by - hh)
            p.lineTo(ox + 6f, by - hh * 0.35f)
            p.lineTo(ox + 3.5f, by)
            p.lineTo(ox - 3.5f, by)
            p.lineTo(ox - 6f, by - hh * 0.35f)
            p.close()
            paint.color = shade(col, 0.8f + i * 0.16f)
            c.drawPath(p, paint)
        }
    }

    private fun drawBox(c: Canvas, cx: Float, by: Float, h: Int, col: Int, edge: Int, open: Boolean) {
        val w = 13f
        val top = by - h
        paint.color = shade(col, 0.72f)
        c.drawRect(cx - w, top + h * 0.28f, cx, by, paint)
        paint.color = shade(col, 0.56f)
        c.drawRect(cx, top + h * 0.28f, cx + w, by - 4f, paint)
        val p = Path()
        p.moveTo(cx, top)
        p.lineTo(cx + w, top + h * 0.28f)
        p.lineTo(cx, top + h * 0.56f)
        p.lineTo(cx - w, top + h * 0.28f)
        p.close()
        paint.color = if (open) shade(col, 0.4f) else shade(col, 1.02f)
        c.drawPath(p, paint)
        paint.color = shade(edge, 0.9f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.4f
        c.drawPath(p, paint)
        paint.style = Paint.Style.FILL
    }

    private fun drawBarrel(c: Canvas, cx: Float, by: Float, h: Int, col: Int, band: Int) {
        paint.color = shade(col, 0.72f)
        c.drawRect(cx - 9f, by - h * 0.9f, cx + 9f, by, paint)
        paint.color = shade(col, 1.05f)
        c.drawOval(RectF(cx - 9f, by - h * 1.02f, cx + 9f, by - h * 0.78f), paint)
        paint.color = shade(band, 0.8f)
        c.drawRect(cx - 9f, by - h * 0.72f, cx + 9f, by - h * 0.66f, paint)
        c.drawRect(cx - 9f, by - h * 0.34f, cx + 9f, by - h * 0.28f, paint)
    }

    private fun drawPost(c: Canvas, cx: Float, by: Float, h: Int, col: Int, glow: Int, t: Prop) {
        paint.color = shade(col, 0.7f)
        c.drawRect(cx - 2f, by - h, cx + 2f, by, paint)
        when (t) {
            Prop.LAMP_POST -> {
                paint.color = glow
                c.drawCircle(cx, by - h + 4f, 5.5f, paint)
                paint.color = mix(glow, 0xFFFFFFFF.toInt(), 0.5f)
                c.drawCircle(cx, by - h + 4f, 2.6f, paint)
            }
            Prop.TORCH, Prop.BRAZIER -> {
                paint.color = 0xFFE07A28.toInt()
                c.drawCircle(cx, by - h + 3f, 5f, paint)
                paint.color = 0xFFF6C44A.toInt()
                c.drawCircle(cx, by - h + 1f, 2.6f, paint)
            }
            Prop.ANTENNA -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.6f
                paint.color = shade(col, 0.9f)
                c.drawLine(cx - 8f, by - h * 0.7f, cx + 8f, by - h * 0.7f, paint)
                c.drawLine(cx - 6f, by - h * 0.52f, cx + 6f, by - h * 0.52f, paint)
                paint.style = Paint.Style.FILL
            }
            else -> {
                paint.color = glow
                c.drawCircle(cx, by - h + 5f, 4f, paint)
            }
        }
    }

    private fun drawSign(c: Canvas, cx: Float, by: Float, h: Int, col: Int, face: Int, t: Prop) {
        paint.color = shade(col, 0.7f)
        c.drawRect(cx - 1.6f, by - h, cx + 1.6f, by, paint)
        paint.color = if (t == Prop.NEON_SIGN || t == Prop.HOLO_SIGN) face else shade(face, 0.9f)
        c.drawRect(cx - 11f, by - h, cx + 11f, by - h * 0.62f, paint)
        paint.color = shade(face, 0.62f)
        c.drawRect(cx - 8f, by - h * 0.92f, cx + 8f, by - h * 0.86f, paint)
        c.drawRect(cx - 8f, by - h * 0.80f, cx + 4f, by - h * 0.74f, paint)
    }

    private fun drawSlab(c: Canvas, cx: Float, by: Float, h: Int, col: Int, top: Int) {
        val w = 15f
        paint.color = shade(col, 0.66f)
        c.drawRect(cx - w, by - h * 0.5f, cx + w, by, paint)
        val p = Path()
        p.moveTo(cx, by - h)
        p.lineTo(cx + w, by - h * 0.62f)
        p.lineTo(cx, by - h * 0.28f)
        p.lineTo(cx - w, by - h * 0.62f)
        p.close()
        paint.color = shade(top, 1f)
        c.drawPath(p, paint)
    }

    private fun drawChair(c: Canvas, cx: Float, by: Float, h: Int, col: Int, seat: Int) {
        paint.color = shade(col, 0.66f)
        c.drawRect(cx - 8f, by - h * 0.5f, cx + 8f, by - h * 0.3f, paint)
        paint.color = shade(seat, 0.95f)
        c.drawRect(cx - 8f, by - h, cx - 4f, by - h * 0.4f, paint)
        paint.color = shade(col, 0.8f)
        c.drawRect(cx - 7f, by - h * 0.3f, cx - 5f, by, paint)
        c.drawRect(cx + 5f, by - h * 0.3f, cx + 7f, by, paint)
    }

    private fun drawCabinet(c: Canvas, cx: Float, by: Float, h: Int, col: Int, accent: Int, t: Prop) {
        paint.color = shade(col, 0.7f)
        c.drawRect(cx - 12f, by - h, cx + 12f, by, paint)
        paint.color = shade(col, 0.52f)
        c.drawRect(cx + 3f, by - h, cx + 12f, by, paint)
        if (t == Prop.BOOKSHELF || t == Prop.SHELF_JUNK) {
            var y = by - h + 6f
            while (y < by - 3f) {
                paint.color = shade(accent, 0.9f)
                c.drawRect(cx - 11f, y, cx + 2f, y + 1.6f, paint)
                // Spines.
                var x = cx - 10f
                val rng = Rng((y * 13f).toLong())
                while (x < cx + 1f) {
                    paint.color = shade(accent, rng.nextFloat(0.55f, 1.25f))
                    val bw = rng.nextFloat(1.6f, 3.2f)
                    c.drawRect(x, y - 6f, x + bw, y, paint)
                    x += bw + 0.6f
                }
                y += 9f
            }
        } else if (t == Prop.GRANDFATHER_CLOCK) {
            paint.color = accent
            c.drawCircle(cx - 3f, by - h + 9f, 6f, paint)
            paint.color = shade(col, 0.4f)
            c.drawRect(cx - 4f, by - h + 8f, cx - 3f, by - h + 4f, paint)
        } else {
            paint.color = shade(accent, 0.85f)
            c.drawRect(cx - 10f, by - h * 0.72f, cx + 1f, by - h * 0.66f, paint)
            c.drawRect(cx - 10f, by - h * 0.42f, cx + 1f, by - h * 0.36f, paint)
        }
    }

    private fun drawPanel(c: Canvas, cx: Float, by: Float, h: Int, col: Int, lights: Int) {
        paint.color = shade(col, 0.66f)
        c.drawRect(cx - 14f, by - h * 0.55f, cx + 14f, by, paint)
        val p = Path()
        p.moveTo(cx - 14f, by - h * 0.55f)
        p.lineTo(cx + 14f, by - h * 0.55f)
        p.lineTo(cx + 11f, by - h)
        p.lineTo(cx - 11f, by - h)
        p.close()
        paint.color = shade(col, 0.9f)
        c.drawPath(p, paint)
        val rng = Rng(313L)
        repeat(9) {
            paint.color = shade(lights, rng.nextFloat(0.6f, 1.3f))
            c.drawCircle(cx + rng.nextFloat(-9f, 9f), by - h * rng.nextFloat(0.6f, 0.95f), 1.7f, paint)
        }
    }

    private fun drawPillar(c: Canvas, cx: Float, by: Float, h: Int, col: Int, t: Prop) {
        val w = if (t == Prop.BOLLARD || t == Prop.FENCE_POST) 3.5f else 8f
        val hh = if (t == Prop.COLUMN_BROKEN) h * 0.5f else h.toFloat()
        paint.color = shade(col, 0.74f)
        c.drawRect(cx - w, by - hh, cx, by, paint)
        paint.color = shade(col, 0.56f)
        c.drawRect(cx, by - hh, cx + w, by, paint)
        paint.color = shade(col, 1.05f)
        c.drawOval(RectF(cx - w, by - hh - w * 0.5f, cx + w, by - hh + w * 0.5f), paint)
        if (t == Prop.PILLAR) {
            paint.color = shade(col, 0.92f)
            c.drawRect(cx - w - 2f, by - 4f, cx + w + 2f, by, paint)
        }
    }

    private fun drawStatue(c: Canvas, cx: Float, by: Float, h: Int, col: Int, accent: Int, myth: Boolean) {
        paint.color = shade(col, 0.7f)
        c.drawRect(cx - 9f, by - h * 0.2f, cx + 9f, by, paint)
        if (myth) {
            // A carving of the ship itself. This is what you left behind.
            val bw = 8f
            val bh = h * 0.62f
            paint.color = shade(0xFF2A4468.toInt(), 0.9f)
            c.drawRect(cx - bw, by - h * 0.2f - bh, cx + bw, by - h * 0.2f, paint)
            paint.color = shade(0xFF1C3049.toInt(), 1f)
            c.drawRect(cx, by - h * 0.2f - bh, cx + bw, by - h * 0.2f, paint)
            paint.color = 0xFF7A6A4A.toInt()
            c.drawRect(cx - bw - 1.5f, by - h * 0.2f - bh - 3f, cx + bw + 1.5f, by - h * 0.2f - bh, paint)
            paint.color = accent
            c.drawCircle(cx, by - h * 0.2f - bh - 6f, 2.6f, paint)
        } else {
            paint.color = shade(col, 1.02f)
            c.drawRect(cx - 4f, by - h * 0.88f, cx + 4f, by - h * 0.2f, paint)
            c.drawCircle(cx, by - h * 0.94f, 5f, paint)
        }
    }

    private fun drawGrave(c: Canvas, cx: Float, by: Float, h: Int, col: Int) {
        paint.color = shade(col, 0.8f)
        val r = RectF(cx - 7f, by - h, cx + 7f, by)
        c.drawRoundRect(r, 6f, 6f, paint)
        paint.color = shade(col, 0.6f)
        c.drawRect(cx - 4f, by - h * 0.6f, cx + 4f, by - h * 0.55f, paint)
    }

    private fun drawFire(c: Canvas, cx: Float, by: Float, h: Int, col: Int, accent: Int) {
        paint.color = shade(col, 0.6f)
        repeat(5) { i ->
            val a = i * 1.256f
            c.drawRect(cx + kotlin.math.cos(a.toDouble()).toFloat() * 8f - 2f, by - 3f,
                cx + kotlin.math.cos(a.toDouble()).toFloat() * 8f + 2f, by, paint)
        }
        paint.color = 0xFFD86828.toInt()
        c.drawCircle(cx, by - h * 0.5f, 6f, paint)
        paint.color = 0xFFF6C44A.toInt()
        c.drawCircle(cx, by - h * 0.62f, 3.2f, paint)
    }

    private fun drawWell(c: Canvas, cx: Float, by: Float, h: Int, col: Int, water: Int) {
        paint.color = shade(col, 0.72f)
        c.drawRect(cx - 12f, by - h * 0.55f, cx + 12f, by, paint)
        paint.color = shade(water, 0.7f)
        c.drawOval(RectF(cx - 10f, by - h * 0.68f, cx + 10f, by - h * 0.44f), paint)
        paint.color = shade(col, 0.9f)
        c.drawRect(cx - 12f, by - h * 0.6f, cx + 12f, by - h * 0.52f, paint)
    }

    private fun drawCart(c: Canvas, cx: Float, by: Float, h: Int, col: Int, accent: Int, t: Prop) {
        paint.color = shade(col, 0.7f)
        c.drawRect(cx - 14f, by - h * 0.55f, cx + 14f, by - h * 0.15f, paint)
        if (t == Prop.MARKET_STALL) {
            paint.color = shade(accent, 1f)
            c.drawRect(cx - 16f, by - h, cx + 16f, by - h * 0.78f, paint)
            paint.color = shade(col, 0.6f)
            c.drawRect(cx - 15f, by - h * 0.78f, cx - 13f, by - h * 0.15f, paint)
            c.drawRect(cx + 13f, by - h * 0.78f, cx + 15f, by - h * 0.15f, paint)
        } else {
            paint.color = shade(col, 0.5f)
            c.drawCircle(cx - 9f, by - h * 0.12f, 5f, paint)
            c.drawCircle(cx + 9f, by - h * 0.12f, 5f, paint)
        }
    }

    private fun drawPipe(c: Canvas, cx: Float, by: Float, h: Int, col: Int, accent: Int) {
        paint.color = shade(col, 0.78f)
        c.drawRect(cx - 16f, by - h * 0.7f, cx + 16f, by - h * 0.45f, paint)
        paint.color = shade(col, 0.58f)
        c.drawRect(cx - 16f, by - h * 0.45f, cx + 16f, by - h * 0.4f, paint)
        paint.color = shade(accent, 0.9f)
        c.drawRect(cx - 4f, by - h * 0.72f, cx + 4f, by - h * 0.38f, paint)
    }

    private fun drawGroundClutter(c: Canvas, cx: Float, by: Float, col: Int, accent: Int, t: Prop, rng: Rng) {
        when (t) {
            Prop.RUG -> {
                paint.color = shade(accent, 0.9f)
                val p = Path()
                p.moveTo(cx, by - 14f); p.lineTo(cx + 26f, by); p.lineTo(cx, by + 14f); p.lineTo(cx - 26f, by)
                p.close()
                c.drawPath(p, paint)
            }
            Prop.LAVA_VENT, Prop.RIFT_VENT, Prop.GEYSER -> {
                paint.color = if (t == Prop.RIFT_VENT) 0xFF9A7ADC.toInt() else 0xFFD8641E.toInt()
                c.drawOval(RectF(cx - 11f, by - 7f, cx + 11f, by + 5f), paint)
                paint.color = mix(paint.color, 0xFFFFFFFF.toInt(), 0.4f)
                c.drawOval(RectF(cx - 5f, by - 4f, cx + 5f, by + 2f), paint)
            }
            else -> {
                repeat(6) {
                    paint.color = shade(col, rng.nextFloat(0.6f, 1.15f))
                    c.drawRect(
                        cx + rng.nextFloat(-13f, 10f), by - rng.nextFloat(0f, 6f),
                        cx + rng.nextFloat(-8f, 15f), by + rng.nextFloat(0f, 4f), paint
                    )
                }
            }
        }
    }

    private fun drawPot(c: Canvas, cx: Float, by: Float, h: Int, col: Int, leaf: Int) {
        paint.color = shade(col, 0.8f)
        c.drawRect(cx - 6f, by - h * 0.35f, cx + 6f, by, paint)
        paint.color = shade(leaf, 1f)
        c.drawCircle(cx, by - h * 0.6f, 7f, paint)
    }

    private fun drawBones(c: Canvas, cx: Float, by: Float, h: Int, col: Int, rng: Rng) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = shade(col, 1.1f)
        repeat(6) { i ->
            val x = cx - 14f + i * 5.5f
            c.drawLine(x, by, x + rng.nextFloat(-2f, 2f), by - h * rng.nextFloat(0.4f, 0.95f), paint)
        }
        paint.style = Paint.Style.FILL
    }

    private fun drawBanner(c: Canvas, cx: Float, by: Float, h: Int, col: Int, accent: Int, myth: Boolean) {
        paint.color = shade(col, 0.7f)
        c.drawRect(cx - 1.5f, by - h, cx + 1.5f, by, paint)
        paint.color = if (myth) 0xFF2A4468.toInt() else shade(accent, 0.95f)
        c.drawRect(cx, by - h + 2f, cx + 14f, by - h * 0.35f, paint)
        if (myth) {
            paint.color = 0xFFEDE4C8.toInt()
            c.drawRect(cx + 4f, by - h * 0.82f, cx + 10f, by - h * 0.72f, paint)
        }
    }

    private fun drawRotor(c: Canvas, cx: Float, by: Float, h: Int, col: Int, glow: Int) {
        paint.color = shade(col, 0.7f)
        c.drawRect(cx - 13f, by - 8f, cx + 13f, by, paint)
        paint.color = mix(glow, 0xFF000000.toInt(), 0.35f)
        c.drawRect(cx - 9f, by - h, cx + 9f, by - 6f, paint)
        paint.color = glow
        c.drawRect(cx - 5f, by - h * 0.92f, cx + 5f, by - 10f, paint)
        paint.color = mix(glow, 0xFFFFFFFF.toInt(), 0.55f)
        c.drawRect(cx - 2.4f, by - h * 0.88f, cx + 2.4f, by - 12f, paint)
    }

    private fun drawPlinth(c: Canvas, cx: Float, by: Float, h: Int, col: Int, lights: Int) {
        val p = Path()
        p.moveTo(cx - 16f, by)
        p.lineTo(cx + 16f, by)
        p.lineTo(cx + 12f, by - h)
        p.lineTo(cx - 12f, by - h)
        p.close()
        paint.color = shade(col, 0.72f)
        c.drawPath(p, paint)
        paint.color = shade(col, 0.98f)
        c.drawRect(cx - 12f, by - h - 3f, cx + 12f, by - h, paint)
        val rng = Rng(8080L)
        repeat(10) {
            paint.color = shade(lights, rng.nextFloat(0.55f, 1.35f))
            c.drawCircle(cx + rng.nextFloat(-10f, 10f), by - h - 1f + rng.nextFloat(-1.5f, 1.5f), 1.8f, paint)
        }
    }

    private fun drawHatstand(c: Canvas, cx: Float, by: Float, h: Int, col: Int, accent: Int) {
        paint.color = shade(col, 0.7f)
        c.drawRect(cx - 1.8f, by - h, cx + 1.8f, by, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        c.drawLine(cx, by - h + 6f, cx - 8f, by - h + 12f, paint)
        c.drawLine(cx, by - h + 6f, cx + 8f, by - h + 12f, paint)
        paint.style = Paint.Style.FILL
        paint.color = accent
        c.drawOval(RectF(cx - 12f, by - h + 6f, cx - 2f, by - h + 13f), paint)
    }

    private fun drawArtefact(c: Canvas, cx: Float, by: Float, h: Int, accent: Int) {
        paint.color = shade(accent, 1.1f)
        val p = Path()
        p.moveTo(cx, by - h)
        p.lineTo(cx + 7f, by - h * 0.45f)
        p.lineTo(cx, by)
        p.lineTo(cx - 7f, by - h * 0.45f)
        p.close()
        c.drawPath(p, paint)
        paint.color = mix(accent, 0xFFFFFFFF.toInt(), 0.55f)
        c.drawCircle(cx, by - h * 0.5f, 2.4f, paint)
    }

    private fun drawSlate(c: Canvas, cx: Float, by: Float, h: Int, col: Int, accent: Int) {
        paint.color = shade(col, 0.85f)
        c.drawRect(cx - 8f, by - h, cx + 8f, by, paint)
        paint.color = shade(accent, 1f)
        var y = by - h + 4f
        while (y < by - 3f) {
            c.drawRect(cx - 6f, y, cx + 6f, y + 1.2f, paint)
            y += 4.5f
        }
    }

    private fun drawMythMark(c: Canvas, cx: Float, by: Float, h: Int, accent: Int) {
        // A blue box daubed on the ground, by somebody who saw it once.
        paint.color = 0xFF2A4468.toInt()
        c.drawRect(cx - 6f, by - h * 0.8f, cx + 6f, by - h * 0.1f, paint)
        paint.color = 0xFFEDE4C8.toInt()
        c.drawRect(cx - 6f, by - h * 0.66f, cx + 6f, by - h * 0.58f, paint)
        paint.color = accent
        c.drawCircle(cx, by - h * 0.86f, 2f, paint)
    }

    private fun drawShrine(c: Canvas, cx: Float, by: Float, h: Int, col: Int, accent: Int) {
        paint.color = shade(col, 0.7f)
        c.drawRect(cx - 14f, by - h * 0.24f, cx + 14f, by, paint)
        paint.color = 0xFF23456E.toInt()
        c.drawRect(cx - 8f, by - h * 0.9f, cx + 8f, by - h * 0.24f, paint)
        paint.color = 0xFF16283F.toInt()
        c.drawRect(cx + 1f, by - h * 0.9f, cx + 8f, by - h * 0.24f, paint)
        paint.color = 0xFFEDE4C8.toInt()
        c.drawRect(cx - 8f, by - h * 0.78f, cx + 8f, by - h * 0.70f, paint)
        paint.color = accent
        c.drawCircle(cx, by - h * 0.96f, 3f, paint)
        paint.color = 0xFFD8A050.toInt()
        c.drawCircle(cx - 11f, by - h * 0.3f, 2.4f, paint)
        c.drawCircle(cx + 11f, by - h * 0.3f, 2.4f, paint)
    }

    // ------------------------------------------------------------------ folk

    /** A small figure. Four facings, and enough shape to read at this scale. */
    fun actor(tint: Int, skin: Int, facing: Int, kind: Int, height: Float): Bitmap {
        val q = quantise(tint)
        val key = keyOf(4, facing and 3, kind and 7, (height * 8).toInt(), q)
        cache[key]?.let { if (!it.isRecycled) return it }

        val w = (34 * BASE).toInt()
        val h = (54 * BASE * height).toInt().coerceAtLeast(12)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = w / 2f
        val by = h - 1f

        paint.style = Paint.Style.FILL
        // A soft contact shadow keeps figures from floating.
        paint.color = 0x50000000
        c.drawOval(RectF(cx - 8f, by - 5f, cx + 8f, by + 1f), paint)

        // Widen: the body was drawn at about a tenth of a tile across.
        c.save()
        c.scale(2.4f, 1f, cx, by)

        when (kind) {
            1 -> { // robot: boxy, with a lamp for a face
                paint.color = shade(q, 0.75f)
                c.drawRect(cx - 8f, by - h * 0.62f, cx + 8f, by - 3f, paint)
                paint.color = shade(q, 0.95f)
                c.drawRect(cx - 6f, by - h * 0.88f, cx + 6f, by - h * 0.6f, paint)
                paint.color = 0xFFE0A040.toInt()
                c.drawCircle(cx + facingOffset(facing) * 3f, by - h * 0.76f, 2.6f, paint)
            }
            2 -> { // beast: low, four-legged
                paint.color = shade(q, 0.9f)
                c.drawOval(RectF(cx - 12f, by - h * 0.55f, cx + 12f, by - h * 0.12f), paint)
                paint.color = shade(q, 1.08f)
                c.drawCircle(cx + facingOffset(facing) * 10f, by - h * 0.55f, 5.5f, paint)
                paint.color = shade(q, 0.7f)
                c.drawRect(cx - 9f, by - h * 0.2f, cx - 6f, by - 2f, paint)
                c.drawRect(cx + 6f, by - h * 0.2f, cx + 9f, by - 2f, paint)
            }
            3 -> { // floater: hovering, no legs
                paint.color = shade(q, 0.9f)
                c.drawOval(RectF(cx - 10f, by - h * 0.8f, cx + 10f, by - h * 0.35f), paint)
                paint.color = mix(q, 0xFFFFFFFF.toInt(), 0.35f)
                c.drawOval(RectF(cx - 5f, by - h * 0.72f, cx + 5f, by - h * 0.5f), paint)
            }
            else -> { // humanoid
                paint.color = shade(q, 0.82f)
                c.drawRect(cx - 5f, by - h * 0.44f, cx - 1f, by - 2f, paint)
                c.drawRect(cx + 1f, by - h * 0.44f, cx + 5f, by - 2f, paint)
                paint.color = q
                c.drawRect(cx - 6.5f, by - h * 0.80f, cx + 6.5f, by - h * 0.40f, paint)
                paint.color = shade(q, 1.12f)
                c.drawRect(cx - 6.5f, by - h * 0.80f, cx - 2f, by - h * 0.40f, paint)
                paint.color = skin
                c.drawCircle(cx, by - h * 0.88f, 5f, paint)
                // A hint of which way they are looking.
                paint.color = shade(skin, 0.7f)
                c.drawCircle(cx + facingOffset(facing) * 2.4f, by - h * 0.89f, 1.6f, paint)
            }
        }
        c.restore()
        return put(key, bmp)
    }

    private fun facingOffset(f: Int): Float = when (f and 3) {
        0 -> 1f
        1 -> 0.4f
        2 -> -1f
        else -> -0.4f
    }

    // --------------------------------------------------------------- the ship

    /** The exterior, drawn in the correct shape for whatever the circuit is stuck on. */
    fun tardis(shell: ExteriorShell, lampLit: Boolean, phase: Int): Bitmap {
        val key = keyOf(5, shell.ordinal, if (lampLit) 1 else 0, phase and 15)
        cache[key]?.let { if (!it.isRecycled) return it }

        val w = (74 * BASE).toInt()
        val h = (112 * BASE).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = w / 2f
        val by = h - 4f

        paint.style = Paint.Style.FILL
        paint.color = 0x66000000
        c.drawOval(RectF(cx - 24f, by - 8f, cx + 24f, by + 4f), paint)

        // Materialising: the shell fades in and out in eight steps.
        val alpha = if (phase >= 8) 255 else (phase * 30 + 20).coerceIn(0, 255)

        // Every shell painter works in the same coordinate space, so one scale
        // here sizes the ship correctly against the tile grid.
        c.save()
        c.scale(SHELL_SCALE, SHELL_SCALE, cx, by)

        when (shell.form) {
            ShellForm.BOX, ShellForm.CUBE -> drawBoxShell(c, cx, by, shell, lampLit, alpha, shell.form == ShellForm.CUBE)
            ShellForm.COLUMN -> drawColumnShell(c, cx, by, shell, alpha)
            ShellForm.PYRAMID -> drawPyramidShell(c, cx, by, shell, alpha)
            ShellForm.HUT, ShellForm.TENT -> drawHutShell(c, cx, by, shell, alpha, shell.form == ShellForm.TENT)
            ShellForm.TREE -> drawTreeShell(c, cx, by, shell, alpha)
            ShellForm.GATE, ShellForm.ARCH -> drawGateShell(c, cx, by, shell, alpha, shell.form == ShellForm.ARCH)
            ShellForm.STONE -> drawStoneShell(c, cx, by, shell, alpha)
            ShellForm.CABINET -> drawCabinetShell(c, cx, by, shell, alpha)
            ShellForm.ORGAN -> drawOrganShell(c, cx, by, shell, alpha)
            ShellForm.SEDAN -> drawSedanShell(c, cx, by, shell, alpha)
            ShellForm.WALL -> drawWallShell(c, cx, by, shell, alpha)
            ShellForm.STATUE -> drawStatueShell(c, cx, by, shell, alpha)
            ShellForm.KIOSK -> drawKioskShell(c, cx, by, shell, lampLit, alpha)
        }
        c.restore()
        return put(key, bmp)
    }

    private const val SHELL_SCALE = 1.9f

    private fun a(colour: Int, alpha: Int): Int = (colour and 0x00FFFFFF) or (alpha shl 24)

    private fun drawBoxShell(c: Canvas, cx: Float, by: Float, s: ExteriorShell, lit: Boolean, al: Int, plain: Boolean) {
        val w = 21f
        val hh = 74f
        val top = by - hh

        // Left face, right face, then the roof slab on top.
        paint.color = a(shade(s.shellA, 0.95f), al)
        c.drawRect(cx - w, top + 10f, cx, by, paint)
        paint.color = a(shade(s.shellB, 0.72f), al)
        c.drawRect(cx, top + 10f, cx + w, by - 4f, paint)

        // Roof.
        paint.color = a(shade(s.trim, 1.0f), al)
        c.drawRect(cx - w - 3f, top + 4f, cx + w + 3f, top + 12f, paint)
        paint.color = a(shade(s.trim, 0.8f), al)
        c.drawRect(cx - w - 2f, top + 12f, cx + w + 2f, top + 16f, paint)

        if (!plain) {
            // Sign band.
            paint.color = a(0xFF16181C.toInt(), al)
            c.drawRect(cx - w + 1f, top + 17f, cx + w - 1f, top + 26f, paint)
            paint.color = a(0xFFDCD4B8.toInt(), al)
            c.drawRect(cx - w + 2f, top + 19f, cx + w - 2f, top + 24f, paint)

            // Windows.
            paint.color = a(mix(s.shellA, 0xFF9EC0D8.toInt(), 0.62f), al)
            c.drawRect(cx - w + 3f, top + 30f, cx - 3f, top + 48f, paint)
            paint.color = a(mix(s.shellB, 0xFF7EA0BC.toInt(), 0.55f), al)
            c.drawRect(cx + 3f, top + 27f, cx + w - 3f, top + 45f, paint)
            // Mullions.
            paint.color = a(shade(s.shellB, 0.5f), al)
            c.drawRect(cx - 12.5f, top + 30f, cx - 11.5f, top + 48f, paint)
            c.drawRect(cx + 11.5f, top + 27f, cx + 12.5f, top + 45f, paint)
            c.drawRect(cx - w + 3f, top + 38.5f, cx - 3f, top + 39.5f, paint)
            c.drawRect(cx + 3f, top + 35.5f, cx + w - 3f, top + 36.5f, paint)

            // Door panels.
            paint.color = a(shade(s.shellA, 0.86f), al)
            c.drawRect(cx - w + 3f, top + 52f, cx - 3f, by - 5f, paint)
            paint.color = a(shade(s.shellB, 0.62f), al)
            c.drawRect(cx + 3f, top + 49f, cx + w - 3f, by - 9f, paint)

            // The phone panel, which is the detail everybody checks for.
            paint.color = a(0xFF2A2C30.toInt(), al)
            c.drawRect(cx - w + 4f, top + 53f, cx - 12f, top + 62f, paint)
        }

        // The lamp.
        paint.color = a(if (lit) s.lamp else shade(s.lamp, 0.45f), al)
        c.drawRect(cx - 4f, top - 8f, cx + 4f, top + 4f, paint)
        if (lit) {
            paint.color = a(mix(s.lamp, 0xFFFFFFFF.toInt(), 0.6f), (al * 0.8f).toInt())
            c.drawCircle(cx, top - 3f, 3.4f, paint)
        }
    }

    private fun drawColumnShell(c: Canvas, cx: Float, by: Float, s: ExteriorShell, al: Int) {
        val w = 13f
        val hh = 76f
        paint.color = a(shade(s.shellA, 0.98f), al)
        c.drawRect(cx - w, by - hh, cx, by, paint)
        paint.color = a(shade(s.shellB, 0.72f), al)
        c.drawRect(cx, by - hh, cx + w, by, paint)
        paint.color = a(shade(s.trim, 1f), al)
        c.drawRect(cx - w - 4f, by - hh - 8f, cx + w + 4f, by - hh + 2f, paint)
        c.drawRect(cx - w - 4f, by - 6f, cx + w + 4f, by, paint)
        paint.color = a(shade(s.shellB, 0.6f), al)
        var x = cx - w + 3f
        while (x < cx + w - 2f) {
            c.drawRect(x, by - hh + 4f, x + 1.4f, by - 8f, paint)
            x += 6f
        }
    }

    private fun drawPyramidShell(c: Canvas, cx: Float, by: Float, s: ExteriorShell, al: Int) {
        val w = 30f
        val hh = 58f
        val p = Path()
        p.moveTo(cx, by - hh); p.lineTo(cx + w, by); p.lineTo(cx - w, by); p.close()
        paint.color = a(shade(s.shellA, 0.95f), al)
        c.drawPath(p, paint)
        val r = Path()
        r.moveTo(cx, by - hh); r.lineTo(cx + w, by); r.lineTo(cx, by - 4f); r.close()
        paint.color = a(shade(s.shellB, 0.68f), al)
        c.drawPath(r, paint)
        paint.color = a(shade(s.trim, 1.15f), al)
        c.drawRect(cx - 5f, by - hh - 3f, cx + 5f, by - hh + 5f, paint)
        paint.color = a(0xFF1C1E22.toInt(), al)
        c.drawRect(cx - 7f, by - 22f, cx + 7f, by, paint)
    }

    private fun drawHutShell(c: Canvas, cx: Float, by: Float, s: ExteriorShell, al: Int, tent: Boolean) {
        val w = 26f
        val hh = 50f
        paint.color = a(shade(s.shellA, 0.95f), al)
        c.drawRect(cx - w, by - hh * 0.6f, cx, by, paint)
        paint.color = a(shade(s.shellB, 0.7f), al)
        c.drawRect(cx, by - hh * 0.6f, cx + w, by, paint)
        val roof = Path()
        roof.moveTo(cx, by - hh)
        roof.lineTo(cx + w + 4f, by - hh * 0.55f)
        roof.lineTo(cx - w - 4f, by - hh * 0.55f)
        roof.close()
        paint.color = a(shade(s.trim, if (tent) 1.05f else 0.9f), al)
        c.drawPath(roof, paint)
        paint.color = a(0xFF1A1C1F.toInt(), al)
        c.drawRect(cx - 8f, by - 26f, cx + 8f, by, paint)
    }

    private fun drawTreeShell(c: Canvas, cx: Float, by: Float, s: ExteriorShell, al: Int) {
        paint.color = a(shade(s.shellA, 0.95f), al)
        c.drawRect(cx - 11f, by - 46f, cx + 11f, by, paint)
        paint.color = a(shade(s.shellB, 0.7f), al)
        c.drawRect(cx + 2f, by - 46f, cx + 11f, by, paint)
        paint.color = a(shade(s.trim, 0.9f), al)
        c.drawCircle(cx, by - 66f, 30f, paint)
        paint.color = a(shade(s.trim, 1.14f), al)
        c.drawCircle(cx - 12f, by - 76f, 17f, paint)
        paint.color = a(0xFF12140F.toInt(), al)
        c.drawRect(cx - 6f, by - 24f, cx + 6f, by, paint)
    }

    private fun drawGateShell(c: Canvas, cx: Float, by: Float, s: ExteriorShell, al: Int, arch: Boolean) {
        paint.color = a(shade(s.shellA, 0.95f), al)
        c.drawRect(cx - 26f, by - 56f, cx - 16f, by, paint)
        c.drawRect(cx + 16f, by - 56f, cx + 26f, by, paint)
        if (arch) {
            paint.color = a(shade(s.trim, 1f), al)
            c.drawArc(RectF(cx - 26f, by - 78f, cx + 26f, by - 34f), 180f, 180f, false, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 10f
            c.drawArc(RectF(cx - 21f, by - 74f, cx + 21f, by - 38f), 180f, 180f, false, paint)
            paint.style = Paint.Style.FILL
        } else {
            paint.color = a(shade(s.trim, 1f), al)
            c.drawRect(cx - 26f, by - 60f, cx + 26f, by - 52f, paint)
            paint.color = a(shade(s.shellB, 0.8f), al)
            var x = cx - 14f
            while (x < cx + 14f) {
                c.drawRect(x, by - 50f, x + 3f, by - 6f, paint)
                x += 7f
            }
        }
    }

    private fun drawStoneShell(c: Canvas, cx: Float, by: Float, s: ExteriorShell, al: Int) {
        val p = Path()
        p.moveTo(cx - 15f, by)
        p.lineTo(cx - 12f, by - 62f)
        p.lineTo(cx + 4f, by - 70f)
        p.lineTo(cx + 15f, by - 54f)
        p.lineTo(cx + 13f, by)
        p.close()
        paint.color = a(shade(s.shellA, 0.96f), al)
        c.drawPath(p, paint)
        val r = Path()
        r.moveTo(cx + 2f, by); r.lineTo(cx + 4f, by - 68f); r.lineTo(cx + 15f, by - 54f); r.lineTo(cx + 13f, by)
        r.close()
        paint.color = a(shade(s.shellB, 0.7f), al)
        c.drawPath(r, paint)
        paint.color = a(shade(s.trim, 1.1f), al)
        c.drawCircle(cx - 5f, by - 40f, 3.5f, paint)
    }

    private fun drawCabinetShell(c: Canvas, cx: Float, by: Float, s: ExteriorShell, al: Int) {
        val w = 20f
        val hh = 66f
        paint.color = a(shade(s.shellA, 0.95f), al)
        c.drawRect(cx - w, by - hh, cx, by, paint)
        paint.color = a(shade(s.shellB, 0.7f), al)
        c.drawRect(cx, by - hh, cx + w, by, paint)
        paint.color = a(shade(s.trim, 1.05f), al)
        c.drawRect(cx - w - 2f, by - hh - 5f, cx + w + 2f, by - hh + 2f, paint)
        paint.color = a(mix(s.shellA, 0xFFBEC8D0.toInt(), 0.5f), al)
        c.drawRect(cx - w + 4f, by - hh + 8f, cx - 3f, by - 12f, paint)
        paint.color = a(s.lamp, al)
        c.drawCircle(cx + 2f, by - 34f, 2.2f, paint)
    }

    private fun drawOrganShell(c: Canvas, cx: Float, by: Float, s: ExteriorShell, al: Int) {
        paint.color = a(shade(s.shellA, 0.92f), al)
        c.drawRect(cx - 26f, by - 34f, cx + 26f, by, paint)
        paint.color = a(shade(s.trim, 1.05f), al)
        var x = cx - 24f
        var i = 0
        while (x < cx + 24f) {
            val ph = 34f + ((i % 4) * 11f)
            c.drawRect(x, by - 34f - ph, x + 5f, by - 34f, paint)
            x += 7f
            i++
        }
        paint.color = a(0xFFE8E4D8.toInt(), al)
        c.drawRect(cx - 18f, by - 22f, cx + 18f, by - 16f, paint)
    }

    private fun drawSedanShell(c: Canvas, cx: Float, by: Float, s: ExteriorShell, al: Int) {
        paint.color = a(shade(s.shellA, 0.95f), al)
        c.drawRect(cx - 17f, by - 52f, cx + 17f, by - 8f, paint)
        paint.color = a(shade(s.shellB, 0.7f), al)
        c.drawRect(cx + 2f, by - 52f, cx + 17f, by - 8f, paint)
        val roof = Path()
        roof.moveTo(cx, by - 66f); roof.lineTo(cx + 20f, by - 50f); roof.lineTo(cx - 20f, by - 50f); roof.close()
        paint.color = a(shade(s.trim, 1f), al)
        c.drawPath(roof, paint)
        paint.color = a(shade(s.trim, 0.85f), al)
        c.drawRect(cx - 30f, by - 26f, cx + 30f, by - 22f, paint)
    }

    private fun drawWallShell(c: Canvas, cx: Float, by: Float, s: ExteriorShell, al: Int) {
        paint.color = a(shade(s.shellA, 0.95f), al)
        c.drawRect(cx - 30f, by - 54f, cx + 30f, by, paint)
        paint.color = a(shade(s.trim, 1.05f), al)
        c.drawRect(cx - 32f, by - 58f, cx + 32f, by - 52f, paint)
        paint.color = a(shade(s.shellB, 0.72f), al)
        var y = by - 48f
        var row = 0
        while (y < by - 2f) {
            var x = cx - 28f + (if (row % 2 == 0) 0f else 6f)
            while (x < cx + 26f) {
                c.drawRect(x, y, x + 10f, y + 1.4f, paint)
                x += 13f
            }
            y += 7f
            row++
        }
    }

    private fun drawStatueShell(c: Canvas, cx: Float, by: Float, s: ExteriorShell, al: Int) {
        paint.color = a(shade(s.trim, 0.9f), al)
        c.drawRect(cx - 17f, by - 12f, cx + 17f, by, paint)
        paint.color = a(shade(s.shellA, 1f), al)
        c.drawRect(cx - 9f, by - 58f, cx + 9f, by - 12f, paint)
        c.drawCircle(cx, by - 64f, 9f, paint)
        paint.color = a(shade(s.shellB, 0.75f), al)
        c.drawRect(cx + 1f, by - 58f, cx + 9f, by - 12f, paint)
        paint.color = a(shade(s.shellA, 1.05f), al)
        c.drawRect(cx + 6f, by - 78f, cx + 12f, by - 52f, paint)
    }

    private fun drawKioskShell(c: Canvas, cx: Float, by: Float, s: ExteriorShell, lit: Boolean, al: Int) {
        val w = 18f
        val hh = 70f
        paint.color = a(shade(s.shellA, 0.96f), al)
        c.drawRect(cx - w, by - hh, cx, by, paint)
        paint.color = a(shade(s.shellB, 0.72f), al)
        c.drawRect(cx, by - hh, cx + w, by, paint)
        paint.color = a(shade(s.shellA, 1.1f), al)
        c.drawRect(cx - w - 2f, by - hh - 8f, cx + w + 2f, by - hh + 3f, paint)
        paint.color = a(mix(s.shellA, 0xFFC0D8E8.toInt(), 0.7f), al)
        var y = by - hh + 8f
        while (y < by - 16f) {
            c.drawRect(cx - w + 3f, y, cx - 3f, y + 9f, paint)
            c.drawRect(cx + 3f, y - 3f, cx + w - 3f, y + 6f, paint)
            y += 13f
        }
        paint.color = a(if (lit) s.lamp else shade(s.lamp, 0.5f), al)
        c.drawRect(cx - 8f, by - hh - 6f, cx + 8f, by - hh - 2f, paint)
    }

    // ------------------------------------------------------- misc scene bits

    /** Soft round glow used for lamps, fires and the rotor. */
    fun glow(colour: Int, radius: Int): Bitmap {
        val q = quantise(colour)
        val key = keyOf(6, radius, q)
        cache[key]?.let { if (!it.isRecycled) return it }
        val d = radius * 2
        val bmp = Bitmap.createBitmap(d, d, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in radius downTo 1) {
            val t = i.toFloat() / radius
            p.color = (((1f - t) * 90).toInt().coerceIn(0, 255) shl 24) or (q and 0x00FFFFFF)
            c.drawCircle(radius.toFloat(), radius.toFloat(), i.toFloat(), p)
        }
        return put(key, bmp)
    }
}
