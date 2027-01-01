package dev.mooner.starlight.ui.widget.chart

import kotlin.math.max

/** A rectangle of a [treemap]. */
internal data class Tile(val left: Float, val top: Float, val width: Float, val height: Float)

/**
 * Cuts a [width] by [height] area into a tile for each of [weights], the largest first, as large as its weight and as
 * square as they get (Bruls, Huizing and van Wijk's squarified treemap).
 */
internal fun treemap(weights: List<Float>, width: Float, height: Float): List<Tile> {
    val total = weights.sum()
    if (total <= 0f || width <= 0f || height <= 0f)
        return emptyList()
    val areas = weights.map { it / total * width * height }
    val tiles = ArrayList<Tile>(areas.size)
    var left = 0f
    var top = 0f
    var from = 0
    while (from < areas.size) {
        val restWidth = width - left
        val restHeight = height - top
        val side = minOf(restWidth, restHeight)
        // The tiles go along the shorter side for as long as another one makes them no longer and thinner.
        var to = from + 1
        while (to < areas.size && worstRatio(areas.subList(from, to + 1), side) <= worstRatio(areas.subList(from, to), side))
            to++
        val strip = areas.subList(from, to)
        val depth = strip.sum() / side
        var offset = 0f
        for (area in strip) {
            val length = area / depth
            tiles += if (restWidth >= restHeight)
                Tile(left, top + offset, depth, length)
            else
                Tile(left + offset, top, length, depth)
            offset += length
        }
        if (restWidth >= restHeight) left += depth else top += depth
        from = to
    }
    return tiles
}

/** How much longer than wide the worst of the tiles of [areas] gets, side by side along [side]. */
private fun worstRatio(areas: List<Float>, side: Float): Float {
    val depth = areas.sum() / side
    return areas.maxOf { area -> (area / depth).let { max(it / depth, depth / it) } }
}
