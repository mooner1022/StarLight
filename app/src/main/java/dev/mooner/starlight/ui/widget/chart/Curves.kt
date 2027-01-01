package dev.mooner.starlight.ui.widget.chart

import android.graphics.Path
import android.graphics.PointF

/** Takes the edge off a series: each value with half the weight of its neighbours. */
internal fun List<Float>.smoothed(): List<Float> =
    indices.map { i -> (this[maxOf(i - 1, 0)] + 2 * this[i] + this[minOf(i + 1, lastIndex)]) / 4 }

/** Draws on through [points], with curves that are level at each of them so that none overshoots. */
internal fun Path.curveThrough(points: List<PointF>) {
    for ((from, to) in points.zipWithNext()) {
        val middle = (from.x + to.x) / 2
        cubicTo(middle, from.y, middle, to.y, to.x, to.y)
    }
}
