package dev.mooner.starlight.ui.widget

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A line of figures that flips only the ones that changed: when "12:10:28" becomes "12:10:29" the seconds
 * slide out and in, and the rest stands still.
 */
class FlipTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : AppCompatTextView(context, attrs) {

    /** A stretch of the line in flight: the columns it takes, and what stood there before. */
    private class Flip(val left: Int, val right: Int, val outgoing: String, val outgoingX: Float)

    private var flips: List<Flip> = emptyList()

    /** The text the flips were made for. They are not drawn over any other. */
    private var flippedText: CharSequence? = null
    private var outgoingBaseline = 0f
    private val outgoingPaint = TextPaint()

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = FLIP_MILLIS
        addUpdateListener { invalidate() }
        addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                flips = emptyList()
                invalidate()
            }
        })
    }

    /** Shows [next], flipping the figures that differ from the ones shown. The first text just appears. */
    fun flipTo(next: CharSequence) {
        val previous = text.toString()
        if (TextUtils.equals(previous, next))
            return
        animator.cancel()

        val before = layout
        // Not isLaidOut: it stays false on a page the pager took off the window and put back, since nothing
        // lays this view out again while its size is the same.
        if (before == null || !isAttachedToWindow || previous.isEmpty() || next.isEmpty()) {
            text = next
            return
        }
        // Read before the text is set: the layout is reused for the next text.
        val previousX = compoundPaddingLeft + before.getPrimaryHorizontal(0)
        outgoingBaseline = baseline.toFloat()

        text = next
        val layout = layout ?: return
        flips = changedFigures(previous, next)
            ?.map { run ->
                val from = compoundPaddingLeft + layout.getPrimaryHorizontal(run.first)
                val to = compoundPaddingLeft + layout.getPrimaryHorizontal(run.last + 1)
                Flip(min(from, to).roundToInt(), max(from, to).roundToInt(), previous.substring(run.first, run.last + 1), min(from, to))
            }
            // Nothing of the old line stands for anything of the new one, so the whole line flips.
            ?: listOf(Flip(0, width, previous, previousX))
        flippedText = next
        outgoingPaint.set(paint)
        animator.start()
    }

    override fun onDraw(canvas: Canvas) {
        if (flips.isEmpty() || !TextUtils.equals(text, flippedText)) {
            super.onDraw(canvas)
            return
        }
        val progress = animator.animatedFraction
        val travel = lineHeight * TRAVEL

        // What did not change is drawn as it always is, around the flips.
        val still = canvas.save()
        for (flip in flips)
            canvas.clipOutRect(flip.left, 0, flip.right, height)
        super.onDraw(canvas)
        canvas.restoreToCount(still)

        outgoingPaint.color = currentTextColor
        outgoingPaint.alpha = (Color.alpha(currentTextColor) * (1 - progress)).roundToInt()
        for (flip in flips) {
            val flight = canvas.save()
            canvas.clipRect(flip.left, 0, flip.right, height)
            canvas.drawText(flip.outgoing, flip.outgoingX, outgoingBaseline + travel * progress, outgoingPaint)
            // The new figures are the line itself, drawn through the flip's columns, so they land exactly where they rest.
            canvas.saveLayerAlpha(flip.left.toFloat(), 0f, flip.right.toFloat(), height.toFloat(), (255 * progress).roundToInt())
            canvas.translate(0f, -travel * (1 - progress))
            super.onDraw(canvas)
            canvas.restoreToCount(flight)
        }
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val FLIP_MILLIS = 200L

        /** How far a figure slides as it leaves or arrives, in line heights. */
        const val TRAVEL = 0.45f
    }
}

/**
 * The runs of digits in [next] that differ from the ones in their place in [previous]. Null when the two
 * are not shaped alike, with a figure of another length or other characters between the figures: then no
 * part of one stands for a part of the other.
 */
internal fun changedFigures(previous: CharSequence, next: CharSequence): List<IntRange>? {
    val alike = previous.length == next.length && next.indices.all { index ->
        if (next[index].isDigit()) previous[index].isDigit() else previous[index] == next[index]
    }
    if (!alike)
        return null

    val runs = mutableListOf<IntRange>()
    var index = 0
    while (index < next.length) {
        if (!next[index].isDigit()) {
            index++
            continue
        }
        val start = index
        while (index < next.length && next[index].isDigit())
            index++
        val run = start until index
        if (run.any { previous[it] != next[it] })
            runs += run
    }
    return runs
}
