package com.cuppasoup.tardis.world

import com.cuppasoup.tardis.mesh.PartSink
import com.cuppasoup.tardis.render.Material

/**
 * Extruded capitals, built from rectangles.
 *
 * There are no textures anywhere in this project, and a police box without
 * "POLICE PUBLIC CALL BOX" written on it is just a blue cupboard — so the
 * lettering has to be geometry like everything else.
 *
 * Each glyph is a handful of axis-aligned bars on a normalised 0..1 box, which
 * is a fair description of the plain grotesque the signs actually use. Bars are
 * cheap (12 triangles each), they extrude crisply, and at sign size the eye is
 * reading word shapes rather than letterforms.
 *
 * The whole alphabet is here rather than only the glyphs the signs need today,
 * because it is a table and the console's control labels will want it next.
 */
object Lettering {

    /** Stroke thickness as a fraction of cap height. */
    private const val STROKE = 0.17f

    /** Glyph advance, as a fraction of cap height, including the side bearing. */
    const val ADVANCE = 0.62f

    /** Glyph box width, as a fraction of cap height. */
    private const val GLYPH_W = 0.50f

    /** A bar within the glyph box: x, y, w, h, all in 0..1 of the glyph box. */
    private class Bar(val x: Float, val y: Float, val w: Float, val h: Float)

    private val S = STROKE

    /** Full-height vertical stem at [x]. */
    private fun stem(x: Float) = Bar(x, 0f, S, 1f)

    /** Horizontal bar at [y] spanning the glyph. */
    private fun bar(y: Float) = Bar(0f, y, 1f, S)

    private fun glyph(vararg b: Bar) = b.toList()

    /**
     * The alphabet.
     *
     * Coordinates are fractions of the glyph box, origin bottom-left. Diagonals
     * are approximated by stacked steps — at the size these are read that is
     * indistinguishable from a true diagonal, and it keeps every glyph to plain
     * boxes.
     */
    private val GLYPHS: Map<Char, List<Bar>> = buildMap {
        val top = 1f - S
        val mid = 0.5f - S * 0.5f
        val right = 1f - S

        put('A', glyph(stem(0f), stem(right), bar(top), bar(mid)))
        put('B', glyph(stem(0f), bar(top), bar(mid), bar(0f), Bar(right, mid, S, top - mid), Bar(right, 0f, S, mid)))
        put('C', glyph(stem(0f), bar(top), bar(0f)))
        put('D', glyph(stem(0f), bar(top), bar(0f), Bar(right, S, S, 1f - S * 2f)))
        put('E', glyph(stem(0f), bar(top), bar(mid), bar(0f)))
        put('F', glyph(stem(0f), bar(top), bar(mid)))
        put('G', glyph(stem(0f), bar(top), bar(0f), Bar(right, 0f, S, mid + S), Bar(0.5f, mid, 0.5f, S)))
        put('H', glyph(stem(0f), stem(right), bar(mid)))
        put('I', glyph(stem(0.5f - S * 0.5f), bar(top), bar(0f)))
        put('J', glyph(Bar(right, S, S, 1f - S), bar(0f), Bar(0f, 0f, S, mid * 0.6f)))
        put('K', glyph(stem(0f), bar(mid), Bar(right, mid, S, top - mid), Bar(right, 0f, S, mid)))
        put('L', glyph(stem(0f), bar(0f)))
        put('M', glyph(stem(0f), stem(right), Bar(0.5f - S * 0.5f, 0.45f, S, 1f - 0.45f)))
        put('N', glyph(stem(0f), stem(right), Bar(0.5f - S * 0.5f, 0.25f, S, 0.55f)))
        put('O', glyph(stem(0f), stem(right), bar(top), bar(0f)))
        put('P', glyph(stem(0f), bar(top), bar(mid), Bar(right, mid, S, top - mid)))
        put('Q', glyph(stem(0f), stem(right), bar(top), bar(0f), Bar(0.55f, 0f, S, 0.3f)))
        put('R', glyph(stem(0f), bar(top), bar(mid), Bar(right, mid, S, top - mid), Bar(right, 0f, S, mid)))
        put('S', glyph(bar(top), bar(mid), bar(0f), Bar(0f, mid, S, top - mid), Bar(right, 0f, S, mid)))
        put('T', glyph(bar(top), stem(0.5f - S * 0.5f)))
        put('U', glyph(stem(0f), stem(right), bar(0f)))
        put('V', glyph(Bar(0f, 0.25f, S, 0.75f), Bar(right, 0.25f, S, 0.75f), Bar(0.25f, 0f, 0.5f, S)))
        put('W', glyph(stem(0f), stem(right), Bar(0.5f - S * 0.5f, 0f, S, 0.55f)))
        put('X', glyph(Bar(0f, 0f, S, 0.38f), Bar(0f, 0.62f, S, 0.38f), bar(mid), Bar(right, 0f, S, 0.38f), Bar(right, 0.62f, S, 0.38f)))
        put('Y', glyph(Bar(0f, mid, S, 1f - mid), Bar(right, mid, S, 1f - mid), Bar(0.5f - S * 0.5f, 0f, S, mid + S)))
        put('Z', glyph(bar(top), bar(0f), Bar(0.5f - S * 0.5f, S, S, 1f - S * 2f)))

        put('0', glyph(stem(0f), stem(right), bar(top), bar(0f)))
        put('1', glyph(stem(0.5f - S * 0.5f), bar(0f)))
        put('2', glyph(bar(top), bar(mid), bar(0f), Bar(right, mid, S, top - mid), Bar(0f, 0f, S, mid)))
        put('3', glyph(bar(top), bar(mid), bar(0f), stem(right)))
        put('4', glyph(Bar(0f, mid, S, 1f - mid), bar(mid), stem(right)))
        put('5', glyph(bar(top), bar(mid), bar(0f), Bar(0f, mid, S, top - mid), Bar(right, 0f, S, mid)))
        put('6', glyph(stem(0f), bar(top), bar(mid), bar(0f), Bar(right, 0f, S, mid)))
        put('7', glyph(bar(top), stem(right)))
        put('8', glyph(stem(0f), stem(right), bar(top), bar(mid), bar(0f)))
        put('9', glyph(stem(0f), stem(right), bar(top), bar(mid), Bar(right, 0f, S, mid)))

        put('.', glyph(Bar(0.5f - S * 0.5f, 0f, S, S)))
        put(',', glyph(Bar(0.5f - S * 0.5f, 0f, S, S * 1.6f)))
        put('-', glyph(Bar(0.15f, mid, 0.7f, S)))
        put('&', glyph(stem(0f), bar(top), bar(mid), bar(0f), Bar(right, 0f, S, mid)))
        put('\'', glyph(Bar(0.5f - S * 0.5f, 1f - S * 2f, S, S * 2f)))
    }

    /** Characters this can render. Anything else is drawn as a blank space. */
    fun supports(c: Char): Boolean = c == ' ' || GLYPHS.containsKey(c.uppercaseChar())

    /** Width of [text] when set at cap height [height]. */
    fun width(text: String, height: Float): Float =
        if (text.isEmpty()) 0f else (text.length * ADVANCE - (ADVANCE - GLYPH_W)) * height

    /**
     * Lays [text] into [sink] at cap height [height], extruded by [thickness].
     *
     * The string is centred on the sink's current origin in x and sits with its
     * baseline on y = 0, extruding along +z. Returns the width laid down.
     *
     * Unsupported characters advance without drawing rather than throwing: a
     * sign with a gap in it is a visible bug, where a crash mid-build is a
     * black screen. [supports] and a test cover the cases that matter.
     */
    fun text(
        sink: PartSink,
        text: String,
        height: Float,
        thickness: Float,
        material: Material,
        tracking: Float = 1f
    ): Float {
        val adv = ADVANCE * height * tracking
        val total = if (text.isEmpty()) 0f else text.length * adv - (adv - GLYPH_W * height)
        var x = -total * 0.5f
        for (ch in text) {
            val g = GLYPHS[ch.uppercaseChar()]
            if (g != null) {
                for (b in g) {
                    // Bars are in fractions of the glyph box; the box is
                    // GLYPH_W wide and one cap height tall.
                    val bw = b.w * GLYPH_W * height
                    val bh = b.h * height
                    sink.push()
                    sink.translate(
                        x + (b.x * GLYPH_W + b.w * GLYPH_W * 0.5f) * height,
                        (b.y + b.h * 0.5f) * height,
                        thickness * 0.5f
                    )
                    sink.m(material).box(bw, bh, thickness)
                    sink.pop()
                }
            }
            x += adv
        }
        return total
    }
}
