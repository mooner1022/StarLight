package dev.mooner.starlight.ui.widget.chart

import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.text.TextUtils
import dev.mooner.configdsl.R as SlR
import dev.mooner.starlight.R
import dev.mooner.starlight.ui.widget.Face
import kotlin.math.max
import kotlin.math.min

/** A lane for each project, with what ran on it as marks as long as they took, up to now at the end. */
class RunTimelineView(context: Context) : ChartView(context) {

    /** A mark from [startMillis] on. One that [isSlow] stands out, and carries its [label] when it still runs. */
    class Mark(val startMillis: Long, val durationMillis: Long, val isSlow: Boolean, val label: String?)

    class Lane(val name: String, val marks: List<Mark>) {
        val isSlow: Boolean = marks.any(Mark::isSlow)
    }

    /** How far back the lanes go. */
    var windowMillis: Long = 60_000

    var nameWidth: Int = 0

    private var lanes: List<Lane> = emptyList()
    private var nowMillis = 0L

    private val laneGap = dp(4f)
    private val laneRadius = dp(8f)
    private val markHeight = dp(10f)
    private val minMarkWidth = dp(4f)

    private val lanePaint = paint(SlR.color.sl_fill_1)
    private val markPaint = paint(R.color.chart_line_rest)
    private val slowPaint = paint(SlR.color.sl_attn_dot)
    private val slowTextPaint = textPaint(SlR.color.sl_attn, 11f, Face.BOLD)
    private val namePaint = textPaint(SlR.color.sl_text_2, 12f)
    private val slowNamePaint = textPaint(SlR.color.sl_text_1, 12f, Face.BOLD)
    private val rect = RectF()
    private val clip = Path()

    fun show(lanes: List<Lane>, nowMillis: Long) {
        this.lanes = lanes
        this.nowMillis = nowMillis
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (lanes.isEmpty())
            return
        val laneHeight = (height - laneGap * (lanes.size - 1)) / lanes.size
        lanes.forEachIndexed { index, lane ->
            val top = index * (laneHeight + laneGap)
            val middle = top + laneHeight / 2
            val paint = if (lane.isSlow) slowNamePaint else namePaint
            val name = TextUtils.ellipsize(lane.name, paint, nameWidth - dp(6f), TextUtils.TruncateAt.END)
            canvas.drawText(name, 0, name.length, 0f, paint.baselineAt(middle), paint)

            rect.set(nameWidth.toFloat(), top, width.toFloat(), top + laneHeight)
            canvas.drawRoundRect(rect, laneRadius, laneRadius, lanePaint)
            clip.rewind()
            clip.addRoundRect(rect, laneRadius, laneRadius, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clip)
            lane.marks.forEach { drawMark(canvas, it, middle) }
            canvas.restore()
        }
    }

    private fun drawMark(canvas: Canvas, mark: Mark, middle: Float) {
        val left = xOf(mark.startMillis)
        val right = max(xOf(mark.startMillis + mark.durationMillis), left + minMarkWidth)
        rect.set(max(left, nameWidth - markHeight), middle - markHeight / 2, min(right, width + markHeight), middle + markHeight / 2)
        val radius = min(rect.width(), markHeight) / 2
        canvas.drawRoundRect(rect, radius, radius, if (mark.isSlow) slowPaint else markPaint)

        val label = mark.label ?: return
        val textWidth = slowTextPaint.measureText(label)
        val start = left - textWidth - dp(6f)
        if (start < nameWidth + dp(4f))
            return
        // On the lane's own color, over the marks it would cross.
        rect.set(start - dp(3f), middle - markHeight, start + textWidth + dp(3f), middle + markHeight)
        canvas.drawRect(rect, lanePaint)
        canvas.drawText(label, start, slowTextPaint.baselineAt(middle), slowTextPaint)
    }

    private fun xOf(millis: Long): Float =
        width - (nowMillis - millis) * (width - nameWidth).toFloat() / windowMillis
}
