package dev.mooner.starlight.ui.presets

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import androidx.core.content.res.ResourcesCompat
import dev.mooner.starlight.R
import dev.mooner.starlight.utils.dp
import kotlin.math.max
import kotlin.math.roundToInt
import dev.mooner.configdsl.R as SlR

/** How many things wait for the user, as a red pill: beside a label, or over the icon of a tab. It is nothing at 0. */
internal class CountBadge(context: Context) : Drawable() {

    var count: Int = 0
        set(value) {
            field = value
            invalidateSelf()
        }

    private val text: String
        get() = if (count > MAX_COUNT) "$MAX_COUNT+" else count.toString()

    private val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(SlR.color.sl_danger)
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.count_badge_text)
        textAlign = Paint.Align.CENTER
        textSize = dp(10.5f)
        typeface = ResourcesCompat.getFont(context, R.font.wantedsans_bold)
    }

    override fun getIntrinsicHeight(): Int =
        dp(HEIGHT_DP)

    override fun getIntrinsicWidth(): Int =
        max(intrinsicHeight, (label.measureText(text) + dp(9f)).roundToInt())

    override fun draw(canvas: Canvas) {
        if (count <= 0)
            return
        val radius = bounds.height() / 2f
        canvas.drawRoundRect(bounds.left.toFloat(), bounds.top.toFloat(), bounds.right.toFloat(), bounds.bottom.toFloat(), radius, radius, pill)
        canvas.drawText(text, bounds.exactCenterX(), bounds.exactCenterY() - (label.ascent() + label.descent()) / 2f, label)
    }

    override fun setAlpha(alpha: Int) {
        pill.alpha = alpha
        label.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        pill.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        const val HEIGHT_DP = 17
        const val MAX_COUNT = 99
    }
}
