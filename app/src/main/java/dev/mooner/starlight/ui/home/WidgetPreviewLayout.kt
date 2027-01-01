package dev.mooner.starlight.ui.home

import android.content.Context
import android.util.AttributeSet
import android.util.Size
import android.view.MotionEvent
import android.widget.FrameLayout
import kotlin.math.roundToInt

/** A picture of the one view it holds, which is laid out at the size it has on the home screen and drawn small enough to fit. */
class WidgetPreviewLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    private var homeSize: Size? = null
    private var homeWidth = 0

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    /**
     * Shows a view that measures [size] on the home screen; with a height of 0 it is as tall as it wants to be.
     *
     * @param widest The width at home that takes the whole width here, so that a narrower view looks narrower.
     */
    fun showAtHomeSize(size: Size, widest: Int) {
        homeSize = size
        homeWidth = maxOf(size.width, widest)
        requestLayout()
    }

    /** Shows a view made for this place, as it is. */
    fun showAsIs() {
        homeSize = null
        requestLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = homeSize
        val child = getChildAt(0)
        if (size == null || child == null || homeWidth == 0) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val scale = (width - paddingLeft - paddingRight).toFloat() / homeWidth
        child.measure(
            MeasureSpec.makeMeasureSpec(size.width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(size.height, if (size.height > 0) MeasureSpec.EXACTLY else MeasureSpec.UNSPECIFIED),
        )
        child.pivotX = 0f
        child.pivotY = 0f
        child.scaleX = scale
        child.scaleY = scale
        setMeasuredDimension(width, paddingTop + (child.measuredHeight * scale).roundToInt() + paddingBottom)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        if (homeSize == null) {
            super.onLayout(changed, left, top, right, bottom)
            return
        }
        val child = getChildAt(0) ?: return
        val start = ((width - child.measuredWidth * child.scaleX) / 2).roundToInt()
        child.layout(start, paddingTop, start + child.measuredWidth, paddingTop + child.measuredHeight)
    }

    /** Nothing in a picture can be pressed: a touch on it is one on what it is in. */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean = false
}
