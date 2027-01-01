package dev.mooner.starlight.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import dev.mooner.starlight.ui.widget.chart.ChartView
import dev.mooner.configdsl.R as SlR
import kotlin.math.ceil
import kotlin.math.max

class ActivityChartView(context: Context) : ChartView(context) {

    var values: IntArray = IntArray(0)
        set(value) {
            field = value
            invalidate()
        }

    /** What to set apart of each value, in gold under the rest in grey; null when a bar is all one thing. */
    var parts: IntArray? = null

    /** The narrowest a bar and its gap get, in dp. Values are added up into fewer bars to keep to it. */
    var slotWidth: Int = 5

    private val barGap = dp(2f)
    private val minBarHeight = dp(2f)
    private val rect = RectF()

    private val barPaint = paint(SlR.color.sl_gold_primary)
    private val restPaint = paint(SlR.color.sl_fill_3)
    private val emptyPaint = paint(SlR.color.sl_fill_2)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (values.isEmpty() || width == 0)
            return
        val bars = values.toList().chunked(groupSize, List<Int>::sum)
        val accents = parts?.toList()?.chunked(groupSize, List<Int>::sum)
        val maxValue = max(bars.max(), 1)
        val barWidth = (width - barGap * (bars.size - 1)) / bars.size
        val radius = barWidth / 2
        bars.forEachIndexed { index, value ->
            val left = index * (barWidth + barGap)
            val barHeight = if (value == 0) minBarHeight else max(minBarHeight, height * value.toFloat() / maxValue)
            val accentHeight = if (accents == null || value == 0) barHeight else barHeight * accents[index] / value
            val alpha = if (picked == NONE || picked == index) 0xFF else FADED_ALPHA
            // The rest stands on the part set apart, a hairline over it.
            if (accentHeight < barHeight) {
                val floor = if (accentHeight > 0) height - max(accentHeight, minBarHeight) - density else height.toFloat()
                rect.set(left, height - barHeight, left + barWidth, floor)
                drawBar(canvas, radius, restPaint, alpha)
            }
            if (accentHeight > 0) {
                rect.set(left, height - max(accentHeight, minBarHeight), left + barWidth, height.toFloat())
                drawBar(canvas, radius, if (value == 0) emptyPaint else barPaint, alpha)
            }
        }
    }

    private fun drawBar(canvas: Canvas, radius: Float, paint: Paint, alpha: Int) {
        if (rect.height() <= 0)
            return
        paint.alpha = alpha
        canvas.drawRoundRect(rect, radius, radius, paint)
    }

    private val groupSize: Int
        get() = ceil(values.size / (width / (slotWidth * density))).toInt().coerceAtLeast(1)

    override fun partAt(x: Float, y: Float): Int =
        if (values.isEmpty()) NONE else (x / width * ceil(values.size / groupSize.toFloat())).toInt().coerceIn(0, (values.size - 1) / groupSize)

    /** The values that the bar [part] adds up. */
    fun indicesOf(part: Int): IntRange =
        (part * groupSize until (part + 1) * groupSize).let { it.first..minOf(it.last, values.lastIndex) }

    private companion object {
        /** A bar beside the picked one. */
        const val FADED_ALPHA = 0x58
    }
}
