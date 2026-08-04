package com.cuppasoup.tardis.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Pointer state for one frame, filled in by the view and consumed by the UI. */
class Input {
    var x = 0f
    var y = 0f
    var downX = 0f
    var downY = 0f
    var down = false
    var pressed = false      // went down this frame
    var released = false     // came up this frame
    var dragY = 0f           // movement since last frame
    var dragX = 0f
    var moved = false        // travelled far enough to count as a drag, not a tap

    /** Secondary pointer, used for the right-hand action cluster. */
    var x2 = 0f
    var y2 = 0f
    var down2 = false

    fun endFrame() {
        pressed = false
        released = false
        dragY = 0f
        dragX = 0f
    }
}

/**
 * A tiny immediate-mode UI drawn straight onto the game canvas.
 *
 * No Android views anywhere: the whole game is one SurfaceView, which keeps
 * the interface consistent with the world it sits over and avoids a second
 * layout pass every frame.
 */
class Ui(var density: Float) {

    val input = Input()

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)

    var scale = 1f

    // Palette: dark instrument panel, warm amber lettering.
    val bg = 0xFF12141C.toInt()
    val panel = 0xE81A1E2A.toInt()
    val panelSolid = 0xFF1A1E2A.toInt()
    val panelLight = 0xFF242A38.toInt()
    val edge = 0xFF3A4356.toInt()
    val amber = 0xFFE8C070.toInt()
    val amberDim = 0xFF9A8250.toInt()
    val ink = 0xFFD8DCE4.toInt()
    val inkDim = 0xFF8A90A0.toInt()
    val blue = 0xFF6EA8D8.toInt()
    val good = 0xFF7EC08A.toInt()
    val bad = 0xFFD07A6A.toInt()

    init {
        text.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
    }

    fun dp(v: Float): Float = v * density * scale

    fun sp(v: Float): Float = v * density * scale

    // ------------------------------------------------------------ primitives

    fun fill(c: Canvas, x: Float, y: Float, w: Float, h: Float, colour: Int, radius: Float = 0f) {
        p.style = Paint.Style.FILL
        p.color = colour
        if (radius > 0f) c.drawRoundRect(RectF(x, y, x + w, y + h), radius, radius, p)
        else c.drawRect(x, y, x + w, y + h, p)
    }

    fun stroke(c: Canvas, x: Float, y: Float, w: Float, h: Float, colour: Int, width: Float, radius: Float = 0f) {
        p.style = Paint.Style.STROKE
        p.strokeWidth = width
        p.color = colour
        if (radius > 0f) c.drawRoundRect(RectF(x, y, x + w, y + h), radius, radius, p)
        else c.drawRect(x, y, x + w, y + h, p)
        p.style = Paint.Style.FILL
    }

    fun label(c: Canvas, s: String, x: Float, y: Float, size: Float, colour: Int, align: Paint.Align = Paint.Align.LEFT, bold: Boolean = false) {
        text.textSize = size
        text.color = colour
        text.textAlign = align
        text.typeface = Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)
        c.drawText(s, x, y, text)
    }

    fun measure(s: String, size: Float): Float {
        text.textSize = size
        return text.measureText(s)
    }

    /** Wraps to a pixel width, honouring existing newlines. Returns lines drawn. */
    fun paragraph(c: Canvas?, s: String, x: Float, y: Float, maxW: Float, size: Float, colour: Int, lineGap: Float = 1.35f): Float {
        text.textSize = size
        text.color = colour
        text.textAlign = Paint.Align.LEFT
        text.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        var cy = y
        val step = size * lineGap
        for (rawLine in s.split('\n')) {
            if (rawLine.isEmpty()) { cy += step * 0.6f; continue }
            var line = StringBuilder()
            for (word in rawLine.split(' ')) {
                val test = if (line.isEmpty()) word else "$line $word"
                if (text.measureText(test) > maxW && line.isNotEmpty()) {
                    c?.drawText(line.toString(), x, cy, text)
                    cy += step
                    line = StringBuilder(word)
                } else {
                    line = StringBuilder(test)
                }
            }
            if (line.isNotEmpty()) {
                c?.drawText(line.toString(), x, cy, text)
                cy += step
            }
        }
        return cy - y
    }

    // --------------------------------------------------------------- widgets

    private fun hit(x: Float, y: Float, w: Float, h: Float, px: Float, py: Float): Boolean =
        px >= x && px <= x + w && py >= y && py <= y + h

    /** Hit testing with no drawing, for widgets that paint themselves. */
    fun tapped(x: Float, y: Float, w: Float, h: Float, enabled: Boolean = true): Boolean =
        enabled && !input.moved && input.released &&
            hit(x, y, w, h, input.downX, input.downY) && hit(x, y, w, h, input.x, input.y)

    fun heldOn(x: Float, y: Float, w: Float, h: Float): Boolean =
        input.down && hit(x, y, w, h, input.x, input.y)

    fun button(
        c: Canvas, x: Float, y: Float, w: Float, h: Float, labelText: String,
        enabled: Boolean = true, accent: Int = 0, small: Boolean = false
    ): Boolean {
        val hovered = input.down && hit(x, y, w, h, input.x, input.y)
        val clicked = enabled && !input.moved && input.released && hit(x, y, w, h, input.downX, input.downY) &&
            hit(x, y, w, h, input.x, input.y)
        val face = when {
            !enabled -> 0xFF20242E.toInt()
            hovered -> panelLight
            else -> panelSolid
        }
        fill(c, x, y, w, h, face, dp(4f))
        stroke(c, x, y, w, h, if (enabled) (if (accent != 0) accent else edge) else 0xFF2A2E38.toInt(), dp(1.4f), dp(4f))
        val col = when {
            !enabled -> 0xFF565C68.toInt()
            accent != 0 -> accent
            else -> ink
        }
        var size = sp(if (small) 13f else 16f)
        size = minOf(size, h * 0.42f)
        // Long captions on a narrow button get stepped down rather than clipped.
        while (size > sp(8f) && measure(labelText, size) > w - dp(10f)) size *= 0.92f
        label(c, labelText, x + w / 2f, y + h / 2f + size * 0.36f, size, col, Paint.Align.CENTER, true)
        return clicked
    }

    fun toggle(c: Canvas, x: Float, y: Float, w: Float, h: Float, labelText: String, on: Boolean): Boolean {
        val clicked = !input.moved && input.released && hit(x, y, w, h, input.downX, input.downY) &&
            hit(x, y, w, h, input.x, input.y)
        fill(c, x, y, w, h, if (on) 0xFF23303A.toInt() else panelSolid, dp(4f))
        stroke(c, x, y, w, h, if (on) good else edge, dp(1.4f), dp(4f))
        val tsize = minOf(sp(15f), h * 0.40f)
        label(c, labelText, x + dp(12f), y + h / 2f + tsize * 0.36f, tsize, if (on) ink else inkDim)
        val kx = x + w - dp(52f)
        val ky = y + h / 2f - dp(10f)
        fill(c, kx, ky, dp(40f), dp(20f), if (on) 0xFF2E5A44.toInt() else 0xFF2A2E38.toInt(), dp(10f))
        fill(c, if (on) kx + dp(21f) else kx + dp(2f), ky + dp(2f), dp(17f), dp(16f), if (on) good else 0xFF6A7080.toInt(), dp(8f))
        label(c, if (on) "ON" else "OFF", x + w - dp(60f), y + h / 2f + sp(5f), sp(11f), if (on) good else inkDim, Paint.Align.RIGHT)
        return clicked
    }

    /** Horizontal slider. Returns the new value. */
    fun slider(c: Canvas, x: Float, y: Float, w: Float, h: Float, labelText: String, value: Float): Float {
        label(c, labelText, x, y + sp(13f), sp(13f), inkDim)
        val ty = y + h - dp(14f)
        fill(c, x, ty - dp(3f), w, dp(6f), 0xFF2A2E38.toInt(), dp(3f))
        fill(c, x, ty - dp(3f), w * value, dp(6f), amberDim, dp(3f))
        val kx = x + w * value
        var v = value
        if (input.down && hit(x - dp(20f), y, w + dp(40f), h + dp(10f), input.downX, input.downY)) {
            v = ((input.x - x) / w).coerceIn(0f, 1f)
        }
        fill(c, kx - dp(10f), ty - dp(11f), dp(20f), dp(22f), amber, dp(5f))
        return v
    }

    /** A large panel with a title bar. Returns the content top y. */
    fun window(c: Canvas, x: Float, y: Float, w: Float, h: Float, title: String): Float {
        fill(c, x, y, w, h, panel, dp(8f))
        stroke(c, x, y, w, h, edge, dp(1.6f), dp(8f))
        fill(c, x + dp(1f), y + dp(1f), w - dp(2f), dp(44f), 0xFF222736.toInt(), dp(8f))
        label(c, title, x + dp(18f), y + dp(30f), sp(19f), amber, bold = true)
        fill(c, x + dp(12f), y + dp(44f), w - dp(24f), dp(1.4f), edge)
        return y + dp(56f)
    }

    // ---------------------------------------------------------------- scroll

    class ScrollState {
        var offset = 0f
        var velocity = 0f
        var maxOffset = 0f
        var dragging = false
    }

    fun beginScroll(c: Canvas, s: ScrollState, x: Float, y: Float, w: Float, h: Float, contentH: Float, dt: Float) {
        s.maxOffset = max(0f, contentH - h)
        val inside = hit(x, y, w, h, input.x, input.y)
        if (input.pressed && inside) s.dragging = true
        if (!input.down) s.dragging = false
        if (s.dragging && input.down) {
            s.offset -= input.dragY
            s.velocity = -input.dragY / max(dt, 0.001f)
        } else {
            s.offset += s.velocity * dt
            s.velocity *= 0.90f
            if (abs(s.velocity) < 4f) s.velocity = 0f
        }
        if (s.offset < 0f) { s.offset = 0f; s.velocity = 0f }
        if (s.offset > s.maxOffset) { s.offset = s.maxOffset; s.velocity = 0f }
        c.save()
        c.clipRect(x, y, x + w, y + h)
        c.translate(0f, -s.offset)
    }

    fun endScroll(c: Canvas, s: ScrollState, x: Float, y: Float, w: Float, h: Float) {
        c.restore()
        if (s.maxOffset > 1f) {
            val trackH = h - dp(8f)
            val thumbH = max(dp(30f), trackH * (h / (h + s.maxOffset)))
            val t = s.offset / s.maxOffset
            fill(c, x + w - dp(6f), y + dp(4f), dp(3f), trackH, 0x40FFFFFF)
            fill(c, x + w - dp(6f), y + dp(4f) + (trackH - thumbH) * t, dp(3f), thumbH, amberDim, dp(2f))
        }
    }

    /** True when a tap landed on this row and it was not part of a drag. */
    fun rowTapped(x: Float, y: Float, w: Float, h: Float, scrollOffset: Float): Boolean {
        if (input.moved || !input.released) return false
        val ay = y - scrollOffset
        return hit(x, ay, w, h, input.downX, input.downY) && hit(x, ay, w, h, input.x, input.y)
    }

    // --------------------------------------------------------------- tabs

    fun tabs(c: Canvas, x: Float, y: Float, w: Float, h: Float, items: List<String>, selected: Int): Int {
        var sel = selected
        val tw = w / items.size
        for ((i, s) in items.withIndex()) {
            val tx = x + i * tw
            val active = i == selected
            fill(c, tx + dp(2f), y, tw - dp(4f), h, if (active) panelLight else 0xFF171B24.toInt(), dp(5f))
            if (active) fill(c, tx + dp(2f), y + h - dp(3f), tw - dp(4f), dp(3f), amber)
            val size = if (measure(s, sp(14f)) > tw - dp(12f)) sp(11f) else sp(14f)
            label(c, s, tx + tw / 2f, y + h / 2f + sp(5f), size, if (active) amber else inkDim, Paint.Align.CENTER, active)
            if (!input.moved && input.released && hit(tx, y, tw, h, input.downX, input.downY) && hit(tx, y, tw, h, input.x, input.y)) {
                sel = i
            }
        }
        return sel
    }

    // ------------------------------------------------------------- keyboard

    private val ROWS_ALPHA = arrayOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")
    private val ROWS_NUM = arrayOf("1234567890")

    /**
     * On-screen keyboard. The game never shows the system IME — it would fight
     * the fullscreen surface, and a fixed keyboard is easier to hit one-handed.
     *
     * Returns the edited string.
     */
    fun keyboard(c: Canvas, x: Float, y: Float, w: Float, h: Float, value: String, numeric: Boolean): String {
        var v = value
        val rows = if (numeric) ROWS_NUM else ROWS_ALPHA
        // Height is divided by the rows actually present plus the action row,
        // so the numeric pad does not leave two empty bands.
        val rowH = h / (rows.size + 1)
        for ((ri, row) in rows.withIndex()) {
            if (row.isEmpty()) continue
            val keyW = w / max(row.length, 1)
            for ((ci, ch) in row.withIndex()) {
                val kx = x + ci * keyW
                val ky = y + ri * rowH
                if (button(c, kx + dp(2f), ky + dp(2f), keyW - dp(4f), rowH - dp(4f), ch.toString(), true, 0, true)) {
                    v += ch
                }
            }
        }
        // Bottom row: space, backspace, clear.
        val by = y + rows.size * rowH
        val third = w / 3f
        if (button(c, x + dp(2f), by + dp(2f), third - dp(4f), rowH - dp(4f), if (numeric) "MINUS" else "SPACE", true, 0, true)) {
            v += if (numeric) "-" else " "
        }
        if (button(c, x + third + dp(2f), by + dp(2f), third - dp(4f), rowH - dp(4f), "DELETE", v.isNotEmpty(), 0, true)) {
            if (v.isNotEmpty()) v = v.substring(0, v.length - 1)
        }
        if (button(c, x + third * 2 + dp(2f), by + dp(2f), third - dp(4f), rowH - dp(4f), "CLEAR", v.isNotEmpty(), bad, true)) {
            v = ""
        }
        return v
    }

    fun field(c: Canvas, x: Float, y: Float, w: Float, h: Float, value: String, placeholder: String, blink: Boolean) {
        fill(c, x, y, w, h, 0xFF0E1118.toInt(), dp(4f))
        stroke(c, x, y, w, h, amberDim, dp(1.4f), dp(4f))
        val shown = if (value.isEmpty()) placeholder else value
        val col = if (value.isEmpty()) inkDim else amber
        label(c, shown, x + dp(12f), y + h / 2f + sp(6f), sp(16f), col)
        if (blink && value.isNotEmpty()) {
            val cw = measure(value, sp(16f))
            fill(c, x + dp(14f) + cw, y + h * 0.22f, dp(2f), h * 0.56f, amber)
        }
    }

    /** A labelled readout, the sort of thing bolted to a console. */
    fun readout(c: Canvas, x: Float, y: Float, w: Float, h: Float, caption: String, value: String, colour: Int = amber) {
        fill(c, x, y, w, h, 0xFF0E1118.toInt(), dp(4f))
        stroke(c, x, y, w, h, edge, dp(1.2f), dp(4f))
        val cap = minOf(sp(11f), h * 0.30f)
        label(c, caption, x + dp(10f), y + cap * 1.35f, cap, inkDim)
        var size = minOf(sp(17f), h * 0.42f)
        while (size > sp(8f) && measure(value, size) > w - dp(20f)) size *= 0.92f
        label(c, value, x + dp(10f), y + h - h * 0.18f, size, colour, bold = true)
    }

    fun bar(c: Canvas, x: Float, y: Float, w: Float, h: Float, value: Float, colour: Int, caption: String) {
        fill(c, x, y, w, h, 0xFF0E1118.toInt(), dp(3f))
        fill(c, x + dp(1.5f), y + dp(1.5f), (w - dp(3f)) * value.coerceIn(0f, 1f), h - dp(3f), colour, dp(3f))
        label(c, caption, x + dp(8f), y + h / 2f + sp(4.5f), sp(11f), 0xFF0E1118.toInt(), bold = true)
    }
}
