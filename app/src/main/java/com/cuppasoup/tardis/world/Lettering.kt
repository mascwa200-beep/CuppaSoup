package com.cuppasoup.tardis.world

import com.cuppasoup.tardis.math.Vec3
import com.cuppasoup.tardis.mesh.PartSink
import com.cuppasoup.tardis.render.Material

/**
 * Lettering, as geometry.
 *
 * There are no textures anywhere in this project, and a police box without
 * "POLICE PUBLIC CALL BOX" across it is a blue cupboard — so the words have to
 * be built like everything else. What changed is where the letters come from.
 * They used to be improvised out of rectangles, which gave a C that was a
 * bracket and an O that was a box. They are now the real outlines of two open
 * typefaces, flattened and triangulated ahead of time into [GlyphTables]: a
 * bold humanist sans for the signs, and a serif for the telephone notice.
 *
 * Lettering lies flat on the surface it is laid on, as paint or print does.
 */
object Lettering {

    /** Which typeface. */
    enum class Face {
        /** The sign above the doors: heavy, round, sans-serif capitals. */
        SANS_BOLD,

        /** The telephone notice: a book serif. */
        SERIF
    }

    private class Glyph(
        /** Advance, in capital heights. */
        val advance: Float,
        /** Vertex x, y pairs, in capital heights. */
        val xy: FloatArray,
        val triangles: IntArray,
        /** Horizontal extent of the ink. */
        val minX: Float,
        val maxX: Float
    )

    private val parsed = HashMap<Face, HashMap<Char, Glyph>>()

    private fun table(face: Face): HashMap<Char, Glyph> = synchronized(parsed) {
        parsed.getOrPut(face) {
            val source = when (face) {
                Face.SANS_BOLD -> GlyphTables.SANS_BOLD
                Face.SERIF -> GlyphTables.SERIF
            }
            val out = HashMap<Char, Glyph>(source.size * 2)
            for ((c, text) in source) out[c] = parse(text)
            out
        }
    }

    /** Decodes one [GlyphTables] entry: advance, vertex count, vertices, indices. */
    private fun parse(text: String): Glyph {
        val f = text.split(' ')
        val unit = 1f / GlyphTables.UNITS_PER_CAP
        val advance = f[0].toInt(36) * unit
        val n = f[1].toInt(36)
        val xy = FloatArray(n * 2) { f[2 + it].toInt(36) * unit }
        val tris = IntArray(f.size - 2 - n * 2) { f[2 + n * 2 + it].toInt(36) }
        var lo = 0f
        var hi = advance
        if (n > 0) {
            lo = Float.MAX_VALUE; hi = -Float.MAX_VALUE
            for (i in 0 until n) {
                lo = minOf(lo, xy[i * 2]); hi = maxOf(hi, xy[i * 2])
            }
        }
        return Glyph(advance, xy, tris, lo, hi)
    }

    private fun glyph(c: Char, face: Face): Glyph? = table(face)[c.uppercaseChar()]

    /** Characters this can draw. Anything else leaves a gap rather than throwing. */
    fun supports(c: Char, face: Face = Face.SANS_BOLD): Boolean = glyph(c, face) != null

    /** What an unknown character advances by: a narrow space. */
    private const val UNKNOWN_ADVANCE = 0.30f

    /**
     * Width of the ink of [text] at capital height [height].
     *
     * Measured from the left edge of the first letter to the right edge of the
     * last, not between the typeface's side bearings, so that a word can be
     * fitted exactly to a width measured off a photograph. [tracking] scales
     * the whole run horizontally; [spacing] opens the letters apart by that
     * many capital heights.
     */
    fun width(
        text: String, height: Float, face: Face = Face.SANS_BOLD,
        tracking: Float = 1f, spacing: Float = 0f
    ): Float {
        if (text.isEmpty()) return 0f
        var pen = 0f
        var first = true
        var left = 0f
        var right = 0f
        for ((i, ch) in text.withIndex()) {
            val g = glyph(ch, face)
            val adv = g?.advance ?: UNKNOWN_ADVANCE
            val lo = g?.minX ?: 0f
            val hi = g?.maxX ?: adv
            if (first) { left = pen + lo; first = false }
            right = pen + hi
            pen += adv + if (i < text.length - 1) spacing else 0f
        }
        return (right - left) * height * tracking
    }

    /**
     * Lays [text] into [sink] at capital height [height].
     *
     * The ink is centred on the sink's origin in x, with its baseline on y = 0,
     * and lies in the plane z = [thickness] facing +z. Returns the width laid
     * down, which is [width] for the same arguments.
     */
    fun text(
        sink: PartSink,
        text: String,
        height: Float,
        thickness: Float,
        material: Material,
        tracking: Float = 1f,
        face: Face = Face.SANS_BOLD,
        spacing: Float = 0f
    ): Float {
        val total = width(text, height, face, tracking, spacing)
        if (text.isEmpty()) return 0f

        val sx = height * tracking
        val firstInk = glyph(text[0], face)?.minX ?: 0f
        var pen = -total * 0.5f - firstInk * sx
        val b = sink.m(material)
        val pa = Vec3(); val pb = Vec3(); val pc = Vec3()

        for ((i, ch) in text.withIndex()) {
            val g = glyph(ch, face)
            if (g != null) {
                val t = g.triangles
                var k = 0
                while (k + 2 < t.size) {
                    val a = t[k]; val bI = t[k + 1]; val c = t[k + 2]
                    pa.set(pen + g.xy[a * 2] * sx, g.xy[a * 2 + 1] * height, thickness)
                    pb.set(pen + g.xy[bI * 2] * sx, g.xy[bI * 2 + 1] * height, thickness)
                    pc.set(pen + g.xy[c * 2] * sx, g.xy[c * 2 + 1] * height, thickness)
                    b.triUv(pa, pb, pc, pa.x, pa.y, pb.x, pb.y, pc.x, pc.y)
                    k += 3
                }
            }
            val adv = g?.advance ?: UNKNOWN_ADVANCE
            pen += (adv + if (i < text.length - 1) spacing else 0f) * sx
        }
        return total
    }
}
