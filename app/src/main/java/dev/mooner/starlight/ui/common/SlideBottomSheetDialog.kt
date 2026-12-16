package dev.mooner.starlight.ui.common

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.AlphaAnimation
import android.view.animation.DecelerateInterpolator
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.doOnLayout
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import dev.mooner.starlight.R
import kotlin.math.roundToInt
import dev.mooner.configdsl.R as SlR

open class SlideBottomSheetDialog(context: Context) : BottomSheetDialog(context, R.style.ThemeOverlay_StarLight_SlideBottomSheet) {

    private var sheetAnimator: ValueAnimator? = null
    private var isDismissing = false
    private var isTracking = false

    /** The scrim behind the sheet, which gets darker as the sheet comes in. */
    private val scrimColor = ContextCompat.getColor(context, SlR.color.sl_scrim)

    private val sheet: View?
        get() = findViewById(com.google.android.material.R.id.design_bottom_sheet)

    private val scrim: View?
        get() = findViewById(com.google.android.material.R.id.touch_outside)

    init {
        behavior.skipCollapsed = true
        behavior.maxHeight = (context.resources.displayMetrics.heightPixels * MAX_HEIGHT_RATIO).toInt()
        context.resources.getDimensionPixelSize(R.dimen.dialog_width).takeIf { it > 0 }?.let { behavior.maxWidth = it }
        behavior.addBottomSheetCallback(object : BottomSheetBehavior.BottomSheetCallback() {
            override fun onStateChanged(bottomSheet: View, newState: Int) {}

            override fun onSlide(bottomSheet: View, slideOffset: Float) {
                if (!isTracking || sheetAnimator?.isRunning == true)
                    return
                val parent = bottomSheet.parent as? View ?: return
                if (bottomSheet.height > 0)
                    setScrim((parent.height - bottomSheet.top).toFloat() / bottomSheet.height)
            }
        })
    }

    override fun onStart() {
        super.onStart()
        behavior.state = BottomSheetBehavior.STATE_EXPANDED
        if (isDismissing)
            return
        val sheet = sheet ?: return
        sheet.visibility = View.INVISIBLE
        setScrim(0f)
        sheet.doOnLayout {
            sheet.visibility = View.VISIBLE
            isTracking = true
            playEnter(sheet)
        }
    }

    /**
     * The sheet slides up from under the screen's bottom edge, and the scrim darkens with it. With animations
     * turned off in the system nothing moves: the sheet only fades in, quickly.
     */
    private fun playEnter(sheet: View) {
        sheetAnimator?.cancel()
        sheet.alpha = 1f
        if (!ValueAnimator.areAnimatorsEnabled()) {
            sheet.translationY = 0f
            setScrim(1f)
            sheet.startAnimation(AlphaAnimation(0f, 1f).apply {
                duration = context.resources.getInteger(SlR.integer.sl_dur_reduced).toLong()
            })
            return
        }
        sheet.translationY = sheet.height.toFloat()
        animateSheet(sheet, 0f, ENTER_DURATION, DecelerateInterpolator(2f))
    }

    override fun dismiss() {
        if (isDismissing)
            return
        val sheet = sheet
        if (sheet == null || !sheet.isLaidOut || !isShowing || behavior.state == BottomSheetBehavior.STATE_HIDDEN) {
            removeWindow()
            return
        }
        isDismissing = true
        animateSheet(sheet, sheet.height.toFloat(), EXIT_DURATION, AccelerateInterpolator(1.6f)) {
            removeWindow()
            isDismissing = false
        }
    }

    fun dismissImmediately() {
        stopSliding()
        if (isShowing)
            removeWindow()
    }

    /**
     * The window is gone: this dialog took it away, or its screen did, as one that is destroyed takes the windows of
     * its dialogs with it. A slide that was going on has nothing left to move, and what it was to do at its end,
     * taking the window away, has been done.
     */
    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopSliding()
    }

    private fun stopSliding() {
        sheetAnimator?.removeAllListeners()
        sheetAnimator?.cancel()
        isDismissing = false
    }

    /**
     * Ends the dialog. Where its window was taken away meanwhile and the dialog not told, as by a screen that was
     * destroyed while the app was left, the window manager has nothing to remove and says so with an exception; the
     * dialog has still put itself in order by then.
     */
    private fun removeWindow() {
        try {
            super.dismiss()
        } catch (_: IllegalArgumentException) {
            // "View not attached to window manager": the window went with its screen.
        }
    }

    private fun animateSheet(sheet: View, target: Float, duration: Long, interpolator: TimeInterpolator, onEnd: (() -> Unit)? = null) {
        sheetAnimator?.cancel()
        sheetAnimator = ValueAnimator.ofFloat(sheet.translationY, target).apply {
            this.duration = duration
            this.interpolator = interpolator
            addUpdateListener {
                val y = it.animatedValue as Float
                sheet.translationY = y
                if (sheet.height > 0)
                    setScrim(1f - y / sheet.height)
            }
            if (onEnd != null)
                doOnEnd { onEnd() }
            start()
        }
    }

    private fun setScrim(visible: Float) {
        val alpha = (Color.alpha(scrimColor) * visible.coerceIn(0f, 1f)).roundToInt()
        scrim?.setBackgroundColor(ColorUtils.setAlphaComponent(scrimColor, alpha))
    }

    companion object {
        private const val MAX_HEIGHT_RATIO = 0.85f
        private const val ENTER_DURATION = 300L
        private const val EXIT_DURATION = 220L
    }
}
