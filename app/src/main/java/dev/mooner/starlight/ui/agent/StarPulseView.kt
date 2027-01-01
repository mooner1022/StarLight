package dev.mooner.starlight.ui.agent

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import androidx.core.graphics.PathParser
import kotlin.math.min
import kotlin.math.roundToInt
import dev.mooner.configdsl.R as SlR

/**
 * The StarLight mark's eight petals, lighting up one after another clockwise: the sign that the agent is working,
 * at the start of the chat's "doing now" line. It is the one motion that goes on for long on that screen. It runs
 * only while it is shown, and stands still, fully lit, when the system's animations are off.
 */
class StarPulseView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val source = PETALS.map { PathParser.createPathFromPathData(it) }
    private val petals = source.map { Path() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, SlR.color.sl_text_gold)
    }
    private var t = 0f
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = CYCLE_MS
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            t = it.animatedFraction
            invalidate()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = (DEFAULT_SIZE_DP * resources.displayMetrics.density).roundToInt()
        setMeasuredDimension(resolveSize(size, widthMeasureSpec), resolveSize(size, heightMeasureSpec))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val scale = min(w, h) / VIEWPORT
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate((w - VIEWPORT * scale) / 2f, (h - VIEWPORT * scale) / 2f)
        }
        source.forEachIndexed { index, path -> path.transform(matrix, petals[index]) }
    }

    override fun onDraw(canvas: Canvas) {
        // Asked each frame: the system's animation scale can change while the view is shown.
        val animates = ValueAnimator.areAnimatorsEnabled()
        petals.forEachIndexed { index, petal ->
            val glow = if (animates) glow((t - index * STAGGER + 1f) % 1f) else STILL
            paint.alpha = (255 * glow).roundToInt()
            canvas.drawPath(petal, paint)
        }
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible && ValueAnimator.areAnimatorsEnabled()) {
            if (!animator.isStarted)
                animator.start()
        } else
            animator.cancel()
    }

    private companion object {
        const val DEFAULT_SIZE_DP = 18
        const val VIEWPORT = 366f
        const val CYCLE_MS = 1440L
        /** Each petal starts 180ms after the one before it. */
        const val STAGGER = 180f / CYCLE_MS
        const val DIM = 0.22f
        const val STILL = 0.9f
        /** A petal is brightest at this share of the cycle, dim again at [REST], and stays dim for the rest. */
        const val RISE = 0.2f
        const val REST = 0.62f

        fun glow(phase: Float): Float = when {
            phase < RISE -> DIM + (1f - DIM) * (phase / RISE)
            phase < REST -> 1f - (1f - DIM) * ((phase - RISE) / (REST - RISE))
            else         -> DIM
        }

        /** The petals of the mark on a 366 × 366 board, clockwise from one o'clock. */
        val PETALS = listOf(
            "M249 104.505V7.24264C249 4.56993 245.769 3.23143 243.879 5.12132L187.879 61.1213C187.316 61.6839 187 62.447 187 63.2426V160.736C187 163.412 190.238 164.749 192.126 162.853L248.126 106.622C248.686 106.059 249 105.298 249 104.505Z",
            "M261.495 117H358.757C361.43 117 362.769 120.231 360.879 122.121L304.879 178.121C304.316 178.684 303.553 179 302.757 179H205.264C202.588 179 201.251 175.762 203.147 173.874L259.378 117.874C259.941 117.314 260.702 117 261.495 117Z",
            "M261.495 248H358.757C361.43 248 362.769 244.769 360.879 242.879L304.879 186.879C304.316 186.316 303.553 186 302.757 186H205.264C202.588 186 201.251 189.238 203.147 191.126L259.378 247.126C259.941 247.686 260.702 248 261.495 248Z",
            "M249 261.495V358.757C249 361.43 245.769 362.769 243.879 360.879L187.879 304.879C187.316 304.316 187 303.553 187 302.757V205.264C187 202.588 190.238 201.251 192.126 203.147L248.126 259.378C248.686 259.941 249 260.702 249 261.495Z",
            "M118 261.495V358.757C118 361.43 121.231 362.769 123.121 360.879L179.121 304.879C179.684 304.316 180 303.553 180 302.757V205.264C180 202.588 176.762 201.251 174.874 203.147L118.874 259.378C118.314 259.941 118 260.702 118 261.495Z",
            "M104.505 248H7.24264C4.56993 248 3.23143 244.769 5.12132 242.879L61.1213 186.879C61.6839 186.316 62.447 186 63.2426 186H160.736C163.412 186 164.749 189.238 162.853 191.126L106.622 247.126C106.059 247.686 105.298 248 104.505 248Z",
            "M104.505 117H7.24264C4.56993 117 3.23143 120.231 5.12132 122.121L61.1213 178.121C61.6839 178.684 62.447 179 63.2426 179H160.736C163.412 179 164.749 175.762 162.853 173.874L106.622 117.874C106.059 117.314 105.298 117 104.505 117Z",
            "M118 104.505V7.24264C118 4.56993 121.231 3.23143 123.121 5.12132L179.121 61.1213C179.684 61.6839 180 62.447 180 63.2426V160.736C180 163.412 176.762 164.749 174.874 162.853L118.874 106.622C118.314 106.059 118 105.298 118 104.505Z",
        )
    }
}
