package dev.mooner.starlight.ui.main

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.view.View
import android.widget.Button
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import dev.mooner.starlight.R
import kotlin.math.roundToInt
import dev.mooner.configdsl.R as SlR

/**
 * A row of the [NavRailView]: a line icon, and beside it a label that the rail shows only while it is open.
 * The row that is open is in gold with its label bold; the pill behind it is the rail's, not the row's.
 *
 * The row is as tall as the pill plus the gap under it, so that a finger between two rows still picks one.
 * What it draws is centered in that height.
 */
internal class NavRailItem(context: Context, val item: NavItem) : View(context) {

    private val iconSize = resources.getDimension(SlR.dimen.sl_rail_icon)
    // The icon stands in the middle of the pill behind it, which is a circle while the rail is shut.
    private val padStart = (resources.getDimension(SlR.dimen.sl_rail_item_height) - iconSize) / 2f
    private val iconGap = resources.getDimension(R.dimen.shell_rail_icon_gap)
    private val labelShift = resources.getDimension(R.dimen.shell_rail_label_shift)
    private val iconScale = ResourcesCompat.getFloat(resources, R.dimen.shell_rail_icon_scale)
    private val pressScale = ResourcesCompat.getFloat(resources, SlR.dimen.sl_press_scale)

    private val colors = context.getColorStateList(SlR.color.sl_nav_item)
    private val idleColor = colors.getColorForState(intArrayOf(), colors.defaultColor)
    private val activeColor = colors.getColorForState(intArrayOf(android.R.attr.state_selected), colors.defaultColor)

    private val regular = ResourcesCompat.getFont(context, R.font.wantedsans_medium) ?: Typeface.DEFAULT
    private val bold = ResourcesCompat.getFont(context, R.font.wantedsans_bold) ?: Typeface.DEFAULT_BOLD
    private val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = resources.getDimension(R.dimen.shell_rail_label_size)
    }

    private val icon = item.icon

    val badge = NavBadge(this, item)

    // How much of the row is the open one (its color, its icon's size, its label's weight).
    private var selection = 0f
    private var selectionAnimator: ValueAnimator? = null

    // How much of the label shows, and how far it has settled into its place (0 is a little before it).
    private var labelAlpha = 0f
    private var labelSettle = 0f
    private var alphaAnimator: ValueAnimator? = null
    private var settleAnimator: ValueAnimator? = null

    init {
        val size = iconSize.roundToInt()
        icon.setBounds(0, 0, size, size)
        icon.setTint(idleColor)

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

    /** Marks the row as the open one, or not. It changes color over a moment when [animate] is set. */
    fun setOpen(open: Boolean, animate: Boolean) {
        isSelected = open
        selectionAnimator?.cancel()
        val target = if (open) 1f else 0f
        if (!animate) {
            applySelection(target)
            return
        }
        selectionAnimator = ValueAnimator.ofFloat(selection, target).apply {
            duration = resources.getInteger(R.integer.shell_dur_label_fade).toLong()
            interpolator = NavMotion.easeOut
            addUpdateListener { applySelection(it.animatedValue as Float) }
            start()
        }
    }

    /**
     * Shows or hides the label. When it shows, it fades in and settles into its place, starting after
     * [delayMs]. With [motion] off it only fades, and over a shorter time.
     */
    fun setLabelShown(shown: Boolean, animate: Boolean, delayMs: Long = 0L, motion: Boolean = true) {
        alphaAnimator?.cancel()
        settleAnimator?.cancel()
        val target = if (shown) 1f else 0f
        if (!animate) {
            labelAlpha = target
            labelSettle = target
            invalidate()
            return
        }

        alphaAnimator = ValueAnimator.ofFloat(labelAlpha, target).apply {
            duration = resources.getInteger(if (motion) R.integer.shell_dur_label_fade else SlR.integer.sl_dur_reduced).toLong()
            startDelay = if (shown && motion) delayMs else 0L
            interpolator = NavMotion.easeOut
            addUpdateListener {
                labelAlpha = it.animatedValue as Float
                invalidate()
            }
            start()
        }
        if (!motion) {
            labelSettle = target
            return
        }
        settleAnimator = ValueAnimator.ofFloat(labelSettle, target).apply {
            duration = resources.getInteger(R.integer.shell_dur_label_shift).toLong()
            startDelay = if (shown) delayMs else 0L
            interpolator = NavMotion.decelerate
            addUpdateListener {
                labelSettle = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        // Pressing shrinks the row. With animations off nothing changes size.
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

    override fun onDetachedFromWindow() {
        selectionAnimator?.cancel()
        alphaAnimator?.cancel()
        settleAnimator?.cancel()
        super.onDetachedFromWindow()
    }

    private fun applySelection(value: Float) {
        selection = value
        icon.setTint(ColorUtils.blendARGB(idleColor, activeColor, value))
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val centerY = height / 2f
        val color = ColorUtils.blendARGB(idleColor, activeColor, selection)

        val scale = lerp(1f, iconScale, selection)
        val saved = canvas.save()
        canvas.translate(padStart, centerY - iconSize / 2f)
        canvas.scale(scale, scale, iconSize / 2f, iconSize / 2f)
        icon.draw(canvas)
        canvas.restoreToCount(saved)
        badge.draw(canvas, padStart, centerY, iconSize, selection)

        if (labelAlpha <= 0f)
            return
        val label = item.title
        labelPaint.typeface = if (selection >= 0.5f) bold else regular
        labelPaint.color = color
        labelPaint.alpha = (labelAlpha * 255f).roundToInt()
        val metrics = labelPaint.fontMetrics
        val baseline = centerY - (metrics.ascent + metrics.descent) / 2f
        val x = padStart + iconSize + iconGap + (labelSettle - 1f) * labelShift
        canvas.drawText(label, 0, label.length, x, baseline, labelPaint)
    }
}
