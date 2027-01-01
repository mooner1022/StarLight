package dev.mooner.starlight.ui.widget.chart

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import dev.mooner.configdsl.R as SlR
import dev.mooner.starlight.utils.getColorCompat
import kotlin.math.roundToInt

/** Series laid on top of each other, so that their top edge is the sum. */
class LayerChartView(context: Context) : ChartView(context) {

    /** One series, drawn in [color]. */
    class Layer(val values: List<Float>, val color: Int)

    /** From the bottom up, all with as many values. */
    var layers: List<Layer> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    // The gap that keeps two layers apart, drawn along their edge.
    private val gapPaint = paint(SlR.color.sl_surface) {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()

    private val count: Int
        get() = layers.firstOrNull()?.values?.size ?: 0
    private val step: Float
        get() = width.toFloat() / (count - 1).coerceAtLeast(1)

    override fun partAt(x: Float, y: Float): Int =
        if (count == 0) NONE else (x / step).roundToInt().coerceIn(0, count - 1)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (count == 0)
            return
        val series = layers.map { it.values.smoothed() }
        val peak = (0 until count).maxOf { i -> series.sumOf { it[i].toDouble() } }.toFloat().coerceAtLeast(1f)
        val tops = series.runningReduce { floor, values -> floor.zip(values, Float::plus) }

        // From the top down, each as all there is under its edge, so that the next one covers what isn't its own.
        for (index in layers.indices.reversed()) {
            val edge = tops[index].mapIndexed { i, value -> PointF(i * step, height * (1 - value / peak)) }
            path.rewind()
            path.moveTo(edge.first().x, edge.first().y)
            path.curveThrough(edge)
            if (index < layers.lastIndex)
                canvas.drawPath(path, gapPaint)
            path.lineTo(width.toFloat(), height.toFloat())
            path.lineTo(0f, height.toFloat())
            path.close()
            fillPaint.color = context.getColorCompat(layers[index].color)
            canvas.drawPath(path, fillPaint)
        }
        if (picked != NONE)
            drawPick(canvas, picked * step)
    }
}
