package dev.mooner.starlight.ui.widget.chart

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import androidx.annotation.ColorRes
import dev.mooner.configdsl.R as SlR
import dev.mooner.starlight.R
import dev.mooner.starlight.utils.getColorCompat
import kotlin.math.roundToInt

/** One series as a line over a light wash, with a dot where it is now. */
class LineChartView(context: Context) : ChartView(context) {

    /** What is drawn, oldest first; null where nothing is known, which the line starts after. */
    var values: List<Float?> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    /** What the top of the view stands for. */
    var peak: Float = 1f

    /** Names a dashed line along the top, for a limit that [peak] is; null draws none. */
    var limit: String? = null

    /** Whether the line runs in curves, for a shape more than for its values. */
    var isCurved: Boolean = true

    @get:ColorRes
    var color: Int = R.color.chart_line
        set(value) {
            field = value
            linePaint.color = context.getColorCompat(value)
            washPaint.color = linePaint.color
            washPaint.alpha = WASH_ALPHA
        }

    private val linePaint = paint(R.color.chart_line) {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val washPaint = paint(R.color.chart_line) { alpha = WASH_ALPHA }
    private val ringPaint = paint(SlR.color.sl_surface)
    private val limitPaint = paint(SlR.color.sl_text_3) {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
        pathEffect = DashPathEffect(floatArrayOf(dp(6f), dp(4f)), 0f)
    }
    private val labelPaint = textPaint(SlR.color.sl_text_3, 11f)

    private val line = Path()
    private val wash = Path()

    private val dotRadius = dp(3.5f)
    private val step: Float
        get() = (width - 2 * dotRadius) / (values.size - 1).coerceAtLeast(1)

    override fun partAt(x: Float, y: Float): Int =
        if (values.isEmpty()) NONE else ((x - dotRadius) / step).roundToInt().coerceIn(values.indices)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // The dot at the line's end stays clear of the edges, but a limit is at the very top.
        val top = if (limit == null) dotRadius else 0f
        val floor = height - dotRadius
        val points = values.mapIndexedNotNull { index, value ->
            value?.let { PointF(dotRadius + index * step, floor - (floor - top) * (it / peak).coerceIn(0f, 1f)) }
        }
        limit?.let { label ->
            val y = limitPaint.strokeWidth / 2
            canvas.drawLine(0f, y, width.toFloat(), y, limitPaint)
            canvas.drawText(label, 0f, dp(4f) - labelPaint.ascent(), labelPaint)
        }
        if (points.isEmpty())
            return

        line.rewind()
        line.moveTo(points.first().x, points.first().y)
        if (isCurved)
            line.curveThrough(points)
        else
            points.forEach { line.lineTo(it.x, it.y) }
        wash.set(line)
        wash.lineTo(points.last().x, height.toFloat())
        wash.lineTo(points.first().x, height.toFloat())
        wash.close()
        canvas.drawPath(wash, washPaint)
        canvas.drawPath(line, linePaint)

        if (picked != NONE)
            drawPick(canvas, dotRadius + picked * step)
        val last = points.last()
        canvas.drawCircle(last.x, last.y, dotRadius + dp(1.5f), ringPaint)
        linePaint.style = Paint.Style.FILL
        canvas.drawCircle(last.x, last.y, dotRadius, linePaint)
        linePaint.style = Paint.Style.STROKE
    }

    private companion object {
        /** A tenth. */
        const val WASH_ALPHA = 26
    }
}
