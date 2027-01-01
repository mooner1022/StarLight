package dev.mooner.starlight.ui.main

import android.animation.ValueAnimator
import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import androidx.annotation.MenuRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.core.content.withStyledAttributes
import dev.mooner.starlight.R
import kotlin.math.roundToInt
import dev.mooner.configdsl.R as SlR

/**
 * The tabs of a wide window, in a rail at its start.
 *
 * Its first item folds it open and shut, between a width that holds only the icons and one that holds their
 * labels too. A soft gold pill sits behind the open tab and glides to the next one when another is picked; it is
 * as wide as the rail's items, so it grows and shrinks with the rail. The labels fade in one after the other,
 * from the top, when the rail opens.
 *
 * The rail asks for a new layout on every frame of its width changing, so that the page beside it follows.
 */
class NavRailView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ViewGroup(context, attrs), MainNavigation {

    private val itemHeight = resources.getDimension(SlR.dimen.sl_rail_item_height)
    private val itemGap = resources.getDimension(R.dimen.shell_rail_item_gap)
    private val collapsedWidth = resources.getDimension(SlR.dimen.sl_rail_width_collapsed)
    private val expandedWidth = resources.getDimension(SlR.dimen.sl_rail_width_expanded)
    private val dividerHeight = resources.getDimensionPixelSize(SlR.dimen.sl_stroke).coerceAtLeast(1)

    // Padding between the rail's edge and its 48dp pills (72 - 24 = 48dp).
    private val padH = resources.getDimension(R.dimen.shell_rail_pad_h)
    private val padV = resources.getDimension(R.dimen.shell_rail_pad_v)

    private val indicator = View(context).apply {
        background = ContextCompat.getDrawable(context, R.drawable.bg_shell_rail_indicator)
        visibility = View.INVISIBLE
    }

    private val bottomDivider = View(context).apply {
        setBackgroundColor(ContextCompat.getColor(context, SlR.color.sl_line))
        visibility = View.GONE
    }

    private val toggle: NavRailItem
    private val tabs = ArrayList<NavRailItem>()
    private var bottomTab: NavRailItem? = null
    private var tabPillTops = FloatArray(0)

    // The toggle, then the tabs: the rows from the top.
    private val rows = ArrayList<NavRailItem>()

    private var selectedIndex = -1
    private var isIndicatorGliding = false
    private var expandFraction = 0f
    private var widthAnimator: ValueAnimator? = null

    /** Whether the rail is open to its labels, or has shrunk to its icons. */
    var isExpanded = false
        private set

    /** Called with the new state when the user folds the rail open or shut, and not by [expandTo]. */
    var onExpandedChanged: ((expanded: Boolean) -> Unit)? = null

    override var onItemSelected: ((id: Int) -> Unit)? = null

    override val selectedItemId: Int
        get() = tabs.getOrNull(selectedIndex)?.item?.id ?: View.NO_ID

    init {
        addView(indicator)
        addView(bottomDivider)

        val name = context.getString(R.string.app_name)
        val menuIcon = requireNotNull(AppCompatResources.getDrawable(context, SlR.drawable.ic_sl_menu)).mutate()
        toggle = NavRailItem(context, NavItem(R.id.buttonExpandMenu, name, name, menuIcon))
        toggle.id = R.id.buttonExpandMenu
        toggle.setOnClickListener {
            expandTo(!isExpanded)
            onExpandedChanged?.invoke(isExpanded)
        }
        rows += toggle
        addView(toggle)

        context.withStyledAttributes(attrs, R.styleable.ShellNavigation) {
            val menu = getResourceId(R.styleable.ShellNavigation_shellMenu, 0)
            if (menu != 0)
                setMenu(menu)
        }
    }

    /** Replaces the tabs with those of the menu [menuRes]. */
    fun setMenu(@MenuRes menuRes: Int) {
        indicator.animate().cancel()
        indicator.visibility = View.INVISIBLE
        for (tab in tabs) {
            removeView(tab)
            rows.remove(tab)
        }
        tabs.clear()
        bottomTab = null
        selectedIndex = -1
        for (item in context.loadNavItems(menuRes)) {
            val tab = NavRailItem(context, item)
            tab.setOnClickListener { pick(tab) }
            tab.setLabelShown(isExpanded, animate = false)
            tabs += tab
            rows += tab
            addView(tab)
        }
        bottomTab = tabs.lastOrNull()?.takeIf { it.item.id == R.id.nav_settings && tabs.size > 1 }
        bottomDivider.visibility = if (bottomTab != null) View.VISIBLE else View.GONE
        tabPillTops = FloatArray(tabs.size)
        requestLayout()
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

    /**
     * Opens the rail to its labels, or shrinks it to its icons. With [animate] set, and once the rail is on
     * screen, the width glides and the labels follow one after the other; with the system's animations off the
     * width changes at once and the labels only fade.
     */
    fun expandTo(expanded: Boolean, animate: Boolean = true) {
        isExpanded = expanded
        widthAnimator?.cancel()
        widthAnimator = null
        val target = if (expanded) 1f else 0f

        if (!animate || !isLaidOut || !isShown) {
            expandFraction = target
            rows.forEach { it.setLabelShown(expanded, animate = false) }
            requestLayout()
            return
        }

        if (!NavMotion.isMotionEnabled) {
            expandFraction = target
            rows.forEach { it.setLabelShown(expanded, animate = true, motion = false) }
            requestLayout()
            return
        }

        widthAnimator = ValueAnimator.ofFloat(expandFraction, target).apply {
            duration = resources.getInteger(SlR.integer.sl_dur_sheet).toLong()
            interpolator = NavMotion.decelerate
            addUpdateListener {
                expandFraction = it.animatedValue as Float
                requestLayout()
            }
            start()
        }
        val first = resources.getInteger(R.integer.shell_label_stagger_first).toLong()
        val step = resources.getInteger(R.integer.shell_label_stagger_step).toLong()
        rows.forEachIndexed { index, row ->
            // The toggle's label comes first; each tab's follows the one above it. Closing has no stagger.
            val delay = if (index == 0) 0L else first + (index - 1) * step
            row.setLabelShown(expanded, animate = true, delayMs = delay)
        }
    }

    private fun pick(tab: NavRailItem) {
        val index = tabs.indexOf(tab)
        if (index < 0 || index == selectedIndex)
            return
        moveSelection(index, animate = isLaidOut)
        onItemSelected?.invoke(tab.item.id)
    }

    private fun pillTopForTab(index: Int): Float =
        tabPillTops.getOrElse(index) { padV + (index + 1) * (itemHeight + itemGap) }

    private fun moveSelection(index: Int, animate: Boolean) {
        selectedIndex = index
        tabs.forEachIndexed { i, tab -> tab.setOpen(i == index, animate) }

        val offset = pillTopForTab(index)
        val firstTime = indicator.visibility != View.VISIBLE
        indicator.animate().cancel()
        isIndicatorGliding = false
        indicator.visibility = View.VISIBLE
        if (!animate || firstTime) {
            indicator.translationY = offset
            indicator.alpha = 1f
            return
        }
        if (NavMotion.isMotionEnabled) {
            isIndicatorGliding = true
            indicator.animate()
                .translationY(offset)
                .setDuration(resources.getInteger(SlR.integer.sl_dur_nav).toLong())
                .setInterpolator(NavMotion.decelerate)
                .withEndAction { isIndicatorGliding = false }
                .start()
        } else {
            // It doesn't glide: it is at the new tab at once, and fades in there.
            indicator.translationY = offset
            indicator.alpha = 0f
            indicator.animate()
                .alpha(1f)
                .setDuration(resources.getInteger(SlR.integer.sl_dur_reduced).toLong())
                .setInterpolator(NavMotion.easeOut)
                .start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = lerp(collapsedWidth, expandedWidth, expandFraction).roundToInt()
        val extraDivider = if (bottomTab != null) itemGap + dividerHeight else 0f
        val minContentHeight = (2 * padV + rows.size * itemHeight + (rows.size - 1) * itemGap + extraDivider).roundToInt()
        val height = when (View.MeasureSpec.getMode(heightMeasureSpec)) {
            View.MeasureSpec.EXACTLY -> View.MeasureSpec.getSize(heightMeasureSpec)
            View.MeasureSpec.AT_MOST -> maxOf(minContentHeight, View.MeasureSpec.getSize(heightMeasureSpec))
            else -> minContentHeight
        }
        setMeasuredDimension(width, height)

        val inner = width - 2 * padH.roundToInt()
        indicator.measure(
            View.MeasureSpec.makeMeasureSpec(inner, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(itemHeight.roundToInt(), View.MeasureSpec.EXACTLY),
        )
        if (bottomDivider.visibility == View.VISIBLE) {
            bottomDivider.measure(
                View.MeasureSpec.makeMeasureSpec(inner, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dividerHeight, View.MeasureSpec.EXACTLY),
            )
        }
        val rowHeight = (itemHeight + itemGap).roundToInt()
        for (row in rows)
            row.measure(
                View.MeasureSpec.makeMeasureSpec(inner, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(rowHeight, View.MeasureSpec.EXACTLY),
            )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val left = padH.roundToInt()
        val right = (r - l) - left
        val totalHeight = (b - t).toFloat()
        val rowHeight = (itemHeight + itemGap).roundToInt()
        val halfGap = itemGap / 2f

        // Indicator's own origin is y = 0; translationY places it directly over any tab's pill.
        indicator.layout(left, 0, right, itemHeight.roundToInt())

        // 1. Toggle button pinned at top.
        val togglePillTop = padV
        val toggleRowTop = (togglePillTop - halfGap).roundToInt()
        toggle.layout(left, toggleRowTop, right, toggleRowTop + rowHeight)

        if (tabPillTops.size != tabs.size)
            tabPillTops = FloatArray(tabs.size)

        // 2. Optional bottom-pinned Settings tab + subtle hairline divider above it.
        val pinnedBottom = bottomTab
        val middleCount = if (pinnedBottom != null) tabs.size - 1 else tabs.size
        val bottomBoundary: Float
        if (pinnedBottom != null) {
            val botPillTop = (totalHeight - padV - itemHeight).coerceAtLeast(
                togglePillTop + (middleCount + 1) * (itemHeight + itemGap) + itemGap
            )
            val botRowTop = (botPillTop - halfGap).roundToInt()
            pinnedBottom.layout(left, botRowTop, right, botRowTop + rowHeight)
            tabPillTops[tabs.size - 1] = botPillTop

            val divTop = (botPillTop - itemGap - dividerHeight / 2f).roundToInt()
            bottomDivider.layout(left, divTop, right, divTop + dividerHeight)
            bottomBoundary = divTop - itemGap
        } else {
            bottomBoundary = totalHeight - padV
        }

        // 3. Main tabs vertically centered in the thumb-reachable middle band.
        if (middleCount > 0) {
            val midGroupHeight = middleCount * itemHeight + (middleCount - 1) * itemGap
            val topBound = togglePillTop + itemHeight + itemGap
            val available = (bottomBoundary - topBound).coerceAtLeast(midGroupHeight)
            val midStart = topBound + (available - midGroupHeight) / 2f
            for (i in 0 until middleCount) {
                val pillTop = midStart + i * (itemHeight + itemGap)
                tabPillTops[i] = pillTop
                val rowTop = (pillTop - halfGap).roundToInt()
                tabs[i].layout(left, rowTop, right, rowTop + rowHeight)
            }
        }

        if (selectedIndex in tabs.indices && !isIndicatorGliding) {
            indicator.visibility = View.VISIBLE
            indicator.translationY = tabPillTops[selectedIndex]
        }
    }

    override fun onDetachedFromWindow() {
        // Settles on the width the rail was going to, so that it isn't left half way if it comes back.
        widthAnimator?.end()
        indicator.animate().cancel()
        super.onDetachedFromWindow()
    }
}
