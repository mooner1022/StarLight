package dev.mooner.starlight.ui.widget.chart

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextUtils
import dev.mooner.configdsl.R as SlR
import dev.mooner.starlight.R

/** A row of cells for each name, the darker the more: who and when at once. */
class HeatMapView(context: Context) : ChartView(context) {

    class Row(val name: String, val values: List<Float>)

    var rows: List<Row> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    /** How far from the start the cells begin, to leave room for the names; 0 leaves the names out. */
    var nameWidth: Int = 0

    private val cellGap = dp(3f)
    private val rowGap = dp(4f)
    private val radius = dp(5f)
    private val ringWidth = dp(1.5f)

    private val levelPaints = LEVEL_COLORS.map { paint(it) }
    private val namePaint = textPaint(SlR.color.sl_text_2, 12f)
    private val ringPaint = paint(SlR.color.sl_text_1) {
        style = Paint.Style.STROKE
        strokeWidth = ringWidth
    }
    private val rect = RectF()

    private val columns: Int
        get() = rows.firstOrNull()?.values?.size ?: 0
    private val cellWidth: Float
        get() = (width - nameWidth - cellGap * (columns - 1)) / columns
    private val rowHeight: Float
        get() = (height - rowGap * (rows.size - 1)) / rows.size

    override fun partAt(x: Float, y: Float): Int {
        if (columns == 0 || x < nameWidth)
            return NONE
        val column = ((x - nameWidth) / (cellWidth + cellGap)).toInt().coerceIn(0, columns - 1)
        val row = (y / (rowHeight + rowGap)).toInt().coerceIn(rows.indices)
        return row * columns + column
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (columns == 0)
            return
        val peak = rows.maxOf { it.values.max() }
        rows.forEachIndexed { index, row ->
            val top = index * (rowHeight + rowGap)
            if (nameWidth > 0) {
                val name = TextUtils.ellipsize(row.name, namePaint, nameWidth - dp(6f), TextUtils.TruncateAt.END)
                canvas.drawText(name, 0, name.length, 0f, namePaint.baselineAt(top + rowHeight / 2), namePaint)
            }
            row.values.forEachIndexed { column, value ->
                val left = nameWidth + column * (cellWidth + cellGap)
                rect.set(left, top, left + cellWidth, top + rowHeight)
                canvas.drawRoundRect(rect, radius, radius, levelPaints[levelOf(value, peak)])
                if (picked == index * columns + column) {
                    rect.inset(ringWidth / 2, ringWidth / 2)
                    canvas.drawRoundRect(rect, radius, radius, ringPaint)
                }
            }
        }
    }

    companion object {

        val LEVEL_COLORS = listOf(
            R.color.chart_heat_0, R.color.chart_heat_1, R.color.chart_heat_2, R.color.chart_heat_3, R.color.chart_heat_4)

        /** The shares of the peak that the levels above the first two start at: closer together where most values are. */
        private val LEVEL_STARTS = listOf(0.08f, 0.25f, 0.6f)

        /** How dark a cell is: 0 for nothing at all, up to 4 near the [peak] of the map. */
        fun levelOf(value: Float, peak: Float): Int =
            if (value <= 0f) 0 else 1 + LEVEL_STARTS.count { value >= peak * it }
    }
}
