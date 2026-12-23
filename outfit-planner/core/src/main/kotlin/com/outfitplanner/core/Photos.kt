package com.outfitplanner.core

data class Bounds(val left: Int, val top: Int, val width: Int, val height: Int)

private const val VISIBLE_ALPHA = 24

/** The smallest box holding every visible pixel, or null when the picture is empty. */
fun opaqueBounds(argb: IntArray, width: Int, height: Int): Bounds? {
    var left = width
    var right = -1
    var top = height
    var bottom = -1
    for (y in 0 until height) for (x in 0 until width) {
        if (argb[y * width + x] ushr 24 < VISIBLE_ALPHA) continue
        if (x < left) left = x
        if (x > right) right = x
        if (y < top) top = y
        bottom = y
    }
    return if (right < 0) null else Bounds(left, top, right - left + 1, bottom - top + 1)
}

fun fitSize(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
    val longest = maxOf(width, height)
    if (longest <= maxSide) return width to height
    fun scale(side: Int) = (side.toLong() * maxSide / longest).toInt().coerceAtLeast(1)
    return scale(width) to scale(height)
}
