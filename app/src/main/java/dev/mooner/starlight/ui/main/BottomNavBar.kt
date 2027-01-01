package dev.mooner.starlight.ui.main

import android.animation.ValueAnimator
import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import androidx.annotation.MenuRes
import androidx.core.content.withStyledAttributes
import dev.mooner.starlight.R
import kotlin.math.min
import kotlin.math.roundToInt
import dev.mooner.configdsl.R as SlR

/**
 * The tabs of a narrow window, in a bar that floats over the page.
 *
 * The open tab is a gold pill that holds its icon and its label, and the others are only their icons. Picking
 * another tab closes one pill and opens the next in the same stroke. The tabs are spread over the bar with the
 * same room to each; when there isn't room, the idle ones give up some of theirs first and then the open
 * one gives up some of its label's.
 */
class BottomNavBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ViewGroup(context, attrs), MainNavigation {

    private val tabs = ArrayList<BottomNavTab>()
    private var selectedIndex = -1
    private var transition: ValueAnimator? = null

    override var onItemSelected: ((id: Int) -> Unit)? = null

    override val selectedItemId: Int
        get() = tabs.getOrNull(selectedIndex)?.item?.id ?: View.NO_ID

    init {
        // The bar is over the page: a touch that misses a tab doesn't reach what is under it.
        isClickable = true
        context.withStyledAttributes(attrs, R.styleable.ShellNavigation) {
            val menu = getResourceId(R.styleable.ShellNavigation_shellMenu, 0)
            if (menu != 0)
                setMenu(menu)
        }
    }

    /** Replaces the tabs with those of the menu [menuRes]. */
    fun setMenu(@MenuRes menuRes: Int) {
        transition?.cancel()
        removeAllViews()
        tabs.clear()
        selectedIndex = -1
        for (item in context.loadNavItems(menuRes)) {
            val tab = BottomNavTab(context, item)
            tab.setOnClickListener { pick(tab) }
            tabs += tab
            addView(tab)
        }
    }

    override fun selectItem(id: Int) {
        val index = tabs.indexOfFirst { it.item.id == id }
        if (index < 0 || index == selectedIndex)
            return
        moveSelection(index, animate = isLaidOut && isShown)
    }

    override fun setBadge(id: Int, count: Int) {
        tabs.find { it.item.id == id }?.badge?.show(count)
    }

    private fun pick(tab: BottomNavTab) {
        val index = tabs.indexOf(tab)
        if (index < 0 || index == selectedIndex)
            return
        moveSelection(index, animate = isLaidOut)
        onItemSelected?.invoke(tab.item.id)
    }

    private fun moveSelection(index: Int, animate: Boolean) {
        transition?.cancel()
        transition = null
        selectedIndex = index
        tabs.forEachIndexed { i, tab -> tab.isSelected = i == index }

        val targets = FloatArray(tabs.size) { if (it == index) 1f else 0f }
        if (!animate) {
            tabs.forEachIndexed { i, tab -> tab.setProgress(targets[i], targets[i]) }
            layoutTabs()
            return
        }

        val fromLayout = FloatArray(tabs.size) { tabs[it].layoutProgress }
        val fromFade = FloatArray(tabs.size) { tabs[it].fade }
        val motion = NavMotion.isMotionEnabled
        transition = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = resources.getInteger(if (motion) SlR.integer.sl_dur_nav else SlR.integer.sl_dur_reduced).toLong()
            interpolator = if (motion) NavMotion.decelerate else LinearInterpolator()
            addUpdateListener { animator ->
                val t = animator.animatedValue as Float
                tabs.forEachIndexed { i, tab ->
                    // With animations off the pill has its size at once and only fades.
                    val layout = if (motion) lerp(fromLayout[i], targets[i], t) else targets[i]
                    tab.setProgress(layout, lerp(fromFade[i], targets[i], t))
                }
                layoutTabs()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredWidth = tabs.sumOf { it.preferredWidth().toDouble() }.roundToInt() + paddingLeft + paddingRight
        val desiredHeight = resources.getDimensionPixelSize(SlR.dimen.sl_bottom_bar_height)
        setMeasuredDimension(
            View.resolveSize(desiredWidth, widthMeasureSpec),
            View.resolveSize(desiredHeight, heightMeasureSpec),
        )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        fitLabels()
        layoutTabs()
    }

    /** Cuts the labels to what the bar has for an open tab: all that is left by the others at their narrowest. */
    private fun fitLabels() {
        val spare = width - paddingLeft - paddingRight - tabs.sumOf { it.minWidth.toDouble() }.toFloat()
        for (tab in tabs)
            tab.fitLabel(spare + tab.minWidth)
    }

    override fun onDetachedFromWindow() {
        // Settles on the tab that is open, so that it isn't left half way if the bar comes back.
        transition?.end()
        super.onDetachedFromWindow()
    }

    /** Sizes and places the tabs for what they are at this moment, without asking the window for another layout. */
    private fun layoutTabs() {
        val barWidth = width
        val barHeight = height
        if (barWidth <= 0 || barHeight <= 0 || tabs.isEmpty())
            return

        val available = (barWidth - paddingLeft - paddingRight).toFloat()
        val widths = FloatArray(tabs.size) { tabs[it].preferredWidth() }
        val deficit = widths.sum() - available
        if (deficit > 0f)
            squeeze(widths, deficit)

        // The room that is left goes to the tabs, the same to each, so that the bar has no part that isn't a tab.
        // A tab draws what it holds in the middle of itself, so the room is seen as space between them.
        if (deficit < 0f)
            for (i in widths.indices)
                widths[i] += -deficit / tabs.size
        val rtl = layoutDirection == View.LAYOUT_DIRECTION_RTL
        var x = paddingLeft.toFloat()
        tabs.forEachIndexed { i, tab ->
            val start = x.roundToInt()
            val end = (x + widths[i]).roundToInt()
            x += widths[i]
            val left = if (rtl) barWidth - end else start
            val right = if (rtl) barWidth - start else end
            tab.measure(
                View.MeasureSpec.makeMeasureSpec(right - left, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(barHeight, View.MeasureSpec.EXACTLY),
            )
            tab.layout(left, 0, right, barHeight)
        }
    }

    /** Takes [deficit] px off [widths]: from the idle tabs down to their narrowest, then from the open one. */
    private fun squeeze(widths: FloatArray, deficit: Float) {
        val slack = FloatArray(tabs.size) { tabs[it].squeezableWidth() }
        val slackTotal = slack.sum()
        val fromIdle = min(deficit, slackTotal)
        if (slackTotal > 0f)
            for (i in widths.indices)
                widths[i] -= slack[i] / slackTotal * fromIdle

        val remaining = deficit - fromIdle
        if (remaining <= 0f)
            return
        val openness = FloatArray(tabs.size) { tabs[it].layoutProgress }
        val opennessTotal = openness.sum()
        for (i in widths.indices)
            widths[i] -= if (opennessTotal > 0f) remaining * openness[i] / opennessTotal else remaining / widths.size
    }
}
