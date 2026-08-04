package com.cuppasoup.tardis.core

import kotlin.math.abs
import kotlin.math.floor

/**
 * SplitMix64. Deterministic, fast, and — crucially — identical on every device.
 *
 * The whole game is procedural: a destination, an era, a TARDIS interior and a
 * street full of people are all just seeds. Two players who punch the same
 * coordinates into the console land in the same place, and a player who comes
 * back four hundred years later finds the same city, aged.
 */
class Rng(seed: Long) {

    private var state: Long = seed * -7046029254386353131L + -4658895280553007687L

    fun nextLong(): Long {
        state += -7046029254386353131L
        var z = state
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        return z xor (z ushr 31)
    }

    fun nextInt(): Int = (nextLong() ushr 16).toInt()

    /** Uniform in [0, bound). */
    fun nextInt(bound: Int): Int {
        if (bound <= 1) return 0
        return ((nextLong() ushr 1) % bound).toInt()
    }

    /** Uniform in [min, max]. */
    fun range(min: Int, max: Int): Int {
        if (max <= min) return min
        return min + nextInt(max - min + 1)
    }

    /** Uniform in [0, 1). */
    fun nextFloat(): Float = ((nextLong() ushr 24).toDouble() / (1L shl 40).toDouble()).toFloat()

    fun nextFloat(min: Float, max: Float): Float = min + nextFloat() * (max - min)

    fun chance(p: Float): Boolean = nextFloat() < p

    fun bool(): Boolean = (nextLong() and 1L) == 1L

    /** Roughly gaussian, via the cheap sum-of-uniforms trick. */
    fun gaussian(): Float = (nextFloat() + nextFloat() + nextFloat() + nextFloat() - 2f) * 0.86f

    fun <T> pick(list: List<T>): T = list[nextInt(list.size)]

    fun <T> pick(array: Array<T>): T = array[nextInt(array.size)]

    fun pick(array: IntArray): Int = array[nextInt(array.size)]

    /** Picks [count] distinct entries (or as many as exist), order shuffled. */
    fun <T> sample(list: List<T>, count: Int): List<T> {
        if (count >= list.size) return shuffled(list)
        val copy = ArrayList(list)
        val out = ArrayList<T>(count)
        repeat(count) {
            val i = nextInt(copy.size)
            out.add(copy[i])
            copy[i] = copy[copy.size - 1]
            copy.removeAt(copy.size - 1)
        }
        return out
    }

    fun <T> shuffled(list: List<T>): List<T> {
        val copy = ArrayList(list)
        for (i in copy.size - 1 downTo 1) {
            val j = nextInt(i + 1)
            val t = copy[i]; copy[i] = copy[j]; copy[j] = t
        }
        return copy
    }

    /** Weighted pick. Weights need not be normalised. */
    fun <T> weighted(items: List<T>, weight: (T) -> Float): T {
        var total = 0f
        for (i in items) total += weight(i)
        if (total <= 0f) return pick(items)
        var r = nextFloat() * total
        for (i in items) {
            r -= weight(i)
            if (r <= 0f) return i
        }
        return items[items.size - 1]
    }

    companion object {
        /** Mixes any number of values into one stable seed. */
        fun seedOf(vararg parts: Long): Long {
            var h = -3750763034362895579L
            for (p in parts) {
                h = h xor p
                h *= 1099511628211L
                h = h xor (h ushr 29)
            }
            return h
        }

        fun seedOf(text: String): Long {
            var h = -3750763034362895579L
            for (c in text) {
                h = h xor c.code.toLong()
                h *= 1099511628211L
            }
            return h
        }

        /** Stable hash-noise in [0,1) for a lattice point. No allocation. */
        fun hash01(x: Int, y: Int, salt: Long): Float {
            var h = x * 374761393L + y * -1028477387L + salt * 1099511628411L
            h = (h xor (h ushr 31)) * -7723592293110705685L
            h = h xor (h ushr 27)
            return ((h ushr 24) and 0xFFFFL).toFloat() / 65536f
        }
    }
}

/** Value noise with cosine-ish smoothing — cheap, and it tiles deterministically. */
object Noise {

    private fun smooth(t: Float): Float = t * t * (3f - 2f * t)

    fun value2d(x: Float, y: Float, salt: Long): Float {
        val xi = floor(x.toDouble()).toInt()
        val yi = floor(y.toDouble()).toInt()
        val xf = x - xi
        val yf = y - yi
        val u = smooth(xf)
        val v = smooth(yf)
        val a = Rng.hash01(xi, yi, salt)
        val b = Rng.hash01(xi + 1, yi, salt)
        val c = Rng.hash01(xi, yi + 1, salt)
        val d = Rng.hash01(xi + 1, yi + 1, salt)
        val top = a + (b - a) * u
        val bot = c + (d - c) * u
        return top + (bot - top) * v
    }

    /** Fractal brownian motion. Returns roughly [0,1]. */
    fun fbm(x: Float, y: Float, salt: Long, octaves: Int = 4, lacunarity: Float = 2f, gain: Float = 0.5f): Float {
        var amp = 1f
        var freq = 1f
        var sum = 0f
        var norm = 0f
        for (i in 0 until octaves) {
            sum += amp * value2d(x * freq, y * freq, salt + i * 7919L)
            norm += amp
            amp *= gain
            freq *= lacunarity
        }
        return if (norm > 0f) sum / norm else 0f
    }

    /** Ridged noise — good for mountain spines and canyon walls. */
    fun ridged(x: Float, y: Float, salt: Long, octaves: Int = 4): Float {
        var amp = 1f
        var freq = 1f
        var sum = 0f
        var norm = 0f
        for (i in 0 until octaves) {
            val n = 1f - abs(value2d(x * freq, y * freq, salt + i * 6151L) * 2f - 1f)
            sum += amp * n * n
            norm += amp
            amp *= 0.5f
            freq *= 2f
        }
        return if (norm > 0f) sum / norm else 0f
    }

    /** Cellular / Worley-ish distance field. Used for craters, cells, cobbles. */
    fun cell(x: Float, y: Float, salt: Long): Float {
        val xi = floor(x.toDouble()).toInt()
        val yi = floor(y.toDouble()).toInt()
        var best = 8f
        for (oy in -1..1) for (ox in -1..1) {
            val cx = xi + ox
            val cy = yi + oy
            val px = cx + Rng.hash01(cx, cy, salt)
            val py = cy + Rng.hash01(cx, cy, salt + 104729L)
            val dx = px - x
            val dy = py - y
            val d = dx * dx + dy * dy
            if (d < best) best = d
        }
        return kotlin.math.sqrt(best.toDouble()).toFloat().coerceIn(0f, 1f)
    }
}
