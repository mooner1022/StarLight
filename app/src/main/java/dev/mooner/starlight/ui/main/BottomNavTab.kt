package dev.mooner.starlight.ui.main

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import android.widget.Button
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import dev.mooner.starlight.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import dev.mooner.configdsl.R as SlR

/**
 * A tab of the [BottomNavBar]. Idle, it is its line icon. Open, it is a gold pill that holds the icon and its
 * label.
 *
 * The tab draws itself, and how far it is open is two numbers the bar moves together: [layoutProgress] is how
 * much room the pill has taken (its padding, the label's width, the icon's size), and [fade] is how much of
 * the pill and the label shows. They are the same while the bar animates, and differ only when the system has
 * animations off: the pill is then at its size at once and only fades.
 */
internal class BottomNavTab(context: Context, val item: NavItem) : View(context) {

    private val iconSize = resources.getDimension(SlR.dimen.sl_icon_24)
    private val pillHeight = resources.getDimension(SlR.dimen.sl_nav_item_height)
    private val minTouchWidth = resources.getDimension(SlR.dimen.sl_touch_target)
    /** The narrowest the bar makes the tab while it is idle. */
    val minWidth = min(minTouchWidth, resources.getDimension(R.dimen.shell_tab_min_width))

    private val padIdle = resources.getDimension(R.dimen.shell_tab_pad_idle)
    private val padStart = resources.getDimension(R.dimen.shell_tab_pad_start)
    private val padEnd = resources.getDimension(R.dimen.shell_tab_pad_end)
    private val labelGap = resources.getDimension(R.dimen.shell_tab_label_gap)
    private val labelShift = resources.getDimension(R.dimen.shell_tab_label_shift)
    private val iconScale = ResourcesCompat.getFloat(resources, R.dimen.shell_tab_icon_scale)
    private val pressScale = ResourcesCompat.getFloat(resources, R.dimen.shell_tab_press_scale)

    private val colors = context.getColorStateList(SlR.color.sl_nav_item)
    private val idleColor = colors.getColorForState(intArrayOf(), colors.defaultColor)
    private val activeColor = colors.getColorForState(intArrayOf(android.R.attr.state_selected), colors.defaultColor)

    private val pill = requireNotNull(ContextCompat.getDrawable(context, R.drawable.bg_shell_indicator)).mutate()
    private val icon = item.icon

    val badge = NavBadge(this, item)

    private val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = resources.getDimension(R.dimen.shell_tab_label_size)
        typeface = ResourcesCompat.getFont(context, R.font.wantedsans_bold) ?: Typeface.DEFAULT_BOLD
    }

    // The label, cut at the widest the pill and the bar let it be.
    private val labelMax = resources.getDimension(R.dimen.shell_tab_label_max)
    private var labelRoom = Float.NaN
    private var labelText: CharSequence = item.label
    private var labelWidth = 0f

    /** How much room the pill has taken, from 0 (idle) to 1 (open). */
    var layoutProgress = 0f
        private set

    /** How much of the pill and the label shows, from 0 to 1. */
    var fade = 0f
        private set

    init {
        val size = iconSize.roundToInt()
        icon.setBounds(0, 0, size, size)
        icon.setTint(idleColor)
        cutLabel(labelMax)

        isClickable = true
        isFocusable = true
        contentDescription = item.title
        ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = Button::class.java.name
            }
        })
    }

    fun setProgress(layoutProgress: Float, fade: Float) {
        this.layoutProgress = layoutProgress
        this.fade = fade
        icon.setTint(ColorUtils.blendARGB(idleColor, activeColor, fade))
        invalidate()
    }

    /**
     * Cuts the label to what an open tab holds in [widest] px, the most that the bar has for one. That is settled
     * here and not as the tab is drawn: a tab that is still opening is too narrow for its label as well.
     */
    fun fitLabel(widest: Float) =
        cutLabel(min(labelMax, widest - padStart - iconSize - labelGap - padEnd))

    private fun cutLabel(room: Float) {
        if (room == labelRoom)
            return
        labelRoom = room
        val label = item.label
        labelText = if (labelPaint.measureText(label, 0, label.length) > room)
            TextUtils.ellipsize(label, labelPaint, room, TextUtils.TruncateAt.END)
        else
            label
        labelWidth = labelPaint.measureText(labelText, 0, labelText.length)
        invalidate()
    }

    /** The width of what the tab draws at [progress]: its padding, the icon and the part of the label that has opened. */
    fun contentWidth(progress: Float = layoutProgress): Float =
        lerp(padIdle, padStart, progress) + iconSize + lerp(padIdle, padEnd, progress) +
            progress * (labelGap + labelWidth)

    /** The width the tab asks of the bar: its content, but never less than a thumb needs. */
    fun preferredWidth(): Float =
        max(minTouchWidth, contentWidth())

    /** How much narrower than [preferredWidth] an idle tab can be squeezed to, in px. */
    fun squeezableWidth(): Float =
        (minTouchWidth - minWidth) * (1f - layoutProgress)

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        // Pressing shrinks the tab. With animations off nothing changes size.
        if (!NavMotion.isMotionEnabled)
            return
        val scale = if (pressed) pressScale else 1f
        animate()
            .scaleX(scale)
            .scaleY(scale)
            .setDuration(resources.getInteger(SlR.integer.sl_dur_quick).toLong())
            .setInterpolator(NavMotion.easeOut)
            .start()
    }

    override fun onDraw(canvas: Canvas) {
        val viewWidth = width.toFloat()
        val viewHeight = height.toFloat()
        val progress = layoutProgress
        val content = min(contentWidth(), viewWidth)
        val left = (viewWidth - content) / 2f
        val centerY = viewHeight / 2f

        if (fade > 0f) {
            val top = centerY - pillHeight / 2f
            pill.setBounds(
                left.roundToInt(), top.roundToInt(),
                (left + content).roundToInt(), (top + pillHeight).roundToInt(),
            )
            pill.alpha = (fade * 255f).roundToInt()
            pill.draw(canvas)
        }

        val iconLeft = left + lerp(padIdle, padStart, progress)
        val scale = lerp(1f, iconScale, progress)
        val saved = canvas.save()
        canvas.translate(iconLeft, centerY - iconSize / 2f)
        canvas.scale(scale, scale, iconSize / 2f, iconSize / 2f)
        icon.draw(canvas)
        canvas.restoreToCount(saved)
        badge.draw(canvas, iconLeft, centerY, iconSize, progress)

        if (fade <= 0f || progress <= 0f)
            return

        // The label opens from its start, as the pill grows, and settles in from a little before its place.
        val labelLeft = iconLeft + iconSize + labelGap * progress
        val labelRight = left + content - lerp(padIdle, padEnd, progress)
        val room = labelRight - labelLeft
        if (room <= 0.5f)
            return
        labelPaint.color = activeColor
        labelPaint.alpha = (fade * 255f).roundToInt()
        val metrics = labelPaint.fontMetrics
        val baseline = centerY - (metrics.ascent + metrics.descent) / 2f
        val savedLabel = canvas.save()
        canvas.clipRect(labelLeft, 0f, labelRight, viewHeight)
        canvas.drawText(labelText, 0, labelText.length, labelLeft + (progress - 1f) * labelShift, baseline, labelPaint)
        canvas.restoreToCount(savedLabel)
    }
}
