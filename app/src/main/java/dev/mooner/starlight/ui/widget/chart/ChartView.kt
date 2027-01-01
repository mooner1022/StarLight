package dev.mooner.starlight.ui.widget.chart

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextPaint
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import androidx.annotation.ColorRes
import androidx.core.content.res.ResourcesCompat
import dev.mooner.starlight.ui.widget.Face
import dev.mooner.starlight.utils.getColorCompat
import dev.mooner.configdsl.R as SlR

/** A chart on a widget. Once [onPick] is set, a tap picks a part of it, and another on the same part lets it go. */
abstract class ChartView(context: Context) : View(context) {

    /** The part that is picked, or [NONE]. */
    var picked: Int = NONE
        private set

    /** Told when [picked] changes. */
    var onPick: (() -> Unit)? = null
        set(value) {
            field = value
            isClickable = value != null
        }

    protected val density: Float = resources.displayMetrics.density

    private val pickPaint by lazy { paint(SlR.color.sl_text_1) { strokeWidth = dp(1.5f) } }

    private var touchX = 0f
    private var touchY = 0f

    /** The part at a point of the view, or [NONE]. */
    protected open fun partAt(x: Float, y: Float): Int = NONE

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            touchX = event.x
            touchY = event.y
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        val part = partAt(touchX, touchY)
        picked = if (part == picked) NONE else part
        invalidate()
        onPick?.invoke()
        return super.performClick()
    }

    /** A part stays picked for as long as it is looked at. */
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE || picked == NONE)
            return
        picked = NONE
        // A view is told this as it is taken out of its parent too, in the middle of which the widget can't redo its views.
        post { onPick?.invoke() }
    }

    /** Draws the line that marks the picked part of a chart over time, [x] px in. */
    protected fun drawPick(canvas: Canvas, x: Float) {
        val inside = x.coerceIn(pickPaint.strokeWidth, width - pickPaint.strokeWidth)
        canvas.drawLine(inside, 0f, inside, height.toFloat(), pickPaint)
    }

    protected fun dp(value: Float): Float =
        value * density

    protected fun paint(@ColorRes color: Int, block: Paint.() -> Unit = {}): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = context.getColorCompat(color)
            block()
        }

    internal fun textPaint(@ColorRes color: Int, sizeSp: Float, face: Face = Face.REGULAR): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = context.getColorCompat(color)
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, resources.displayMetrics)
            typeface = ResourcesCompat.getFont(context, face.font)
        }

    /** The baseline that centers text of this paint on [y]. */
    protected fun Paint.baselineAt(y: Float): Float =
        y - (ascent() + descent()) / 2

    companion object {
        const val NONE = -1
    }
}
