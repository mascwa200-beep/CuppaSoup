package com.cuppasoup.tardis.render

/**
 * Isometric projection, 2:1, with four camera rotations.
 *
 * Tiles are stored in world space and drawn in view space. Rotating the camera
 * is a coordinate flip rather than a matrix, which keeps the painter's
 * algorithm a plain nested loop: iterate view rows back to front and everything
 * overlaps correctly, elevation included.
 */
object Iso {

    /** Half the width of a tile diamond at zoom 1. */
    const val TILE_HW = 32f
    /** Half the height of a tile diamond at zoom 1. */
    const val TILE_HH = 16f
    /** Screen pixels per unit of elevation at zoom 1. */
    const val ELEV = 8f
    /** Height of one storey of wall at zoom 1. */
    const val WALL_H = 44f

    /** World tile -> view tile, for integer tiles on a square map of side n. */
    fun viewX(x: Int, y: Int, n: Int, rot: Int): Int = when (rot and 3) {
        0 -> x
        1 -> y
        2 -> n - 1 - x
        else -> n - 1 - y
    }

    fun viewY(x: Int, y: Int, n: Int, rot: Int): Int = when (rot and 3) {
        0 -> y
        1 -> n - 1 - x
        2 -> n - 1 - y
        else -> x
    }

    /** View tile -> world tile. The inverse of the pair above. */
    fun worldX(vx: Int, vy: Int, n: Int, rot: Int): Int = when (rot and 3) {
        0 -> vx
        1 -> n - 1 - vy
        2 -> n - 1 - vx
        else -> vy
    }

    fun worldY(vx: Int, vy: Int, n: Int, rot: Int): Int = when (rot and 3) {
        0 -> vy
        1 -> vx
        2 -> n - 1 - vy
        else -> n - 1 - vx
    }

    /** Same rotation, for continuous positions such as actors. */
    fun viewXf(x: Float, y: Float, n: Int, rot: Int): Float = when (rot and 3) {
        0 -> x
        1 -> y
        2 -> n - x
        else -> n - y
    }

    fun viewYf(x: Float, y: Float, n: Int, rot: Int): Float = when (rot and 3) {
        0 -> y
        1 -> n - x
        2 -> n - y
        else -> x
    }

    /** Screen position of the top corner of a view-space tile. */
    fun screenX(vx: Float, vy: Float, zoom: Float): Float = (vx - vy) * TILE_HW * zoom

    fun screenY(vx: Float, vy: Float, elev: Float, zoom: Float): Float =
        (vx + vy) * TILE_HH * zoom - elev * ELEV * zoom

    /**
     * Rotates a screen-space input direction into world space, so pushing the
     * stick "up" always walks away from the camera whichever way it is facing.
     */
    fun inputToWorld(ix: Float, iy: Float, rot: Int): FloatArray {
        // Screen -> view: undo the 2:1 skew.
        val vx = iy + ix * 0.5f
        val vy = iy - ix * 0.5f
        return when (rot and 3) {
            0 -> floatArrayOf(vx, vy)
            1 -> floatArrayOf(-vy, vx)
            2 -> floatArrayOf(-vx, -vy)
            else -> floatArrayOf(vy, -vx)
        }
    }
}
