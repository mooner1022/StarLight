package dev.mooner.starlight.ui.widget.chart

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import dev.mooner.configdsl.R as SlR
import dev.mooner.starlight.R
import dev.mooner.starlight.utils.getColorCompat

/** The surface of a widget's row, filled from its start for a [share] of its width. */
class ShareDrawable(context: Context, private val share: Float, isAccent: Boolean) : Drawable() {

    private val radius = context.resources.getDimension(SlR.dimen.sl_radius_sm)
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColorCompat(SlR.color.sl_fill_1) }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColorCompat(if (isAccent) R.color.chart_fill_accent else R.color.chart_rest)
    }
    private val endRadius = 4 * context.resources.displayMetrics.density
    private val rect = RectF()
    private val fill = Path()
    private val corners = FloatArray(8)

    override fun draw(canvas: Canvas) {
        rect.set(bounds)
        canvas.drawRoundRect(rect, radius, radius, trackPaint)
        // Never narrower than its round start, so that a small share is seen as well.
        rect.right = rect.left + (rect.width() * share).coerceAtLeast(radius)
        corners.fill(endRadius)
        for (corner in intArrayOf(0, 1, 6, 7))
            corners[corner] = radius
        fill.rewind()
        fill.addRoundRect(rect, corners, Path.Direction.CW)
        canvas.drawPath(fill, fillPaint)
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(filter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
