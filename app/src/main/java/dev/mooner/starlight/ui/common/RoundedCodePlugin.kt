package dev.mooner.starlight.ui.common

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.Spannable
import android.text.Spanned
import android.text.TextPaint
import android.text.style.LineBackgroundSpan
import android.text.style.LineHeightSpan
import android.text.style.MetricAffectingSpan
import android.text.style.ScaleXSpan
import android.widget.TextView
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.Markwon
import io.noties.markwon.MarkwonSpansFactory
import io.noties.markwon.core.MarkwonTheme
import io.noties.markwon.core.spans.CodeSpan
import org.commonmark.node.Code
import java.lang.ref.WeakReference
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Sets inline code on a rounded surface, where Markwon paints a square one behind the text.
 *
 * The surface is drawn from the view's own layout, so the view has to be known: it is for text set through
 * [Markwon.setMarkdown] or [Markwon.setParsedMarkdown]. Text from [Markwon.toMarkdown] that is set by hand goes
 * through [surface] first, or its code keeps the square surface.
 */
internal class RoundedCodePlugin : AbstractMarkwonPlugin() {

    override fun configureSpansFactory(builder: MarkwonSpansFactory.Builder) {
        builder.setFactory(Code::class.java) { configuration, _ -> InlineCodeSpan(configuration.theme()) }
    }

    override fun beforeSetText(textView: TextView, markdown: Spanned) =
        surface(textView, markdown)

    companion object {

        /** Has the inline code of [markdown] drawn on rounded surfaces once it is the text of [textView]. */
        fun surface(textView: TextView, markdown: Spanned) {
            if (markdown !is Spannable)
                return
            for (stale in markdown.getSpans(0, markdown.length, CodeSurfaceSpan::class.java))
                markdown.removeSpan(stale)
            val codes = markdown.getSpans(0, markdown.length, InlineCodeSpan::class.java)
            if (codes.isEmpty())
                return
            codes.sortBy(markdown::getSpanStart)
            val starts = IntArray(codes.size) { markdown.getSpanStart(codes[it]) }
            val ends = IntArray(codes.size) { markdown.getSpanEnd(codes[it]) }
            markdown.setSpan(CodeSurfaceSpan(textView, codes.first().theme, starts, ends), 0, markdown.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)

            for ((index, code) in codes.withIndex()) {
                if (code.hasSurface)
                    continue
                code.hasSurface = true
                // Markwon pads code with a no-break space on each side, a whole character of the code's face wide.
                for (pad in intArrayOf(starts[index], ends[index] - 1))
                    if (markdown[pad] == NO_BREAK_SPACE)
                        markdown.setSpan(ScaleXSpan(SIDE_PADDING_SCALE), pad, pad + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }

        private const val NO_BREAK_SPACE = ' '

        /** What is left of a padding space's width: 0.4em or so in a monospace face, as the design language pads code. */
        private const val SIDE_PADDING_SCALE = 0.65f
    }
}

/** Inline code in the theme's face and ink. It paints Markwon's square surface only until a rounded one is drawn for it. */
private class InlineCodeSpan(val theme: MarkwonTheme) : CodeSpan(theme) {

    var hasSurface = false

    override fun updateDrawState(ds: TextPaint) {
        if (hasSurface)
            theme.applyCodeTextStyle(ds)
        else
            super.updateDrawState(ds)
    }
}

/**
 * Draws the surfaces of a text's inline code, a line at a time: a code that wraps has a surface on each line it is
 * on. A surface reaches a little above and below its code, into the space between the lines, so the first line and
 * the last make room for it where there is none.
 *
 * It covers the whole text, since a background span is a paragraph's and one over part of a line is not reliably
 * asked to draw.
 */
private class CodeSurfaceSpan(
    view: TextView,
    private val theme: MarkwonTheme,
    private val starts: IntArray,
    private val ends: IntArray,
) : LineBackgroundSpan, LineHeightSpan.WithDensity {

    private val view = WeakReference(view)
    private val density = view.resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val style = TextPaint()
    private val metrics = Paint.FontMetrics()
    private val rect = RectF()

    override fun drawBackground(
        canvas: Canvas, paint: Paint,
        left: Int, right: Int, top: Int, baseline: Int, bottom: Int,
        text: CharSequence, start: Int, end: Int, lineNumber: Int,
    ) {
        val view = view.get() ?: return
        val layout = view.layout ?: return
        // Only the layout that is drawing this text knows where the code stands.
        if (text !is Spanned || layout.text !== text)
            return

        forEachCode(start, end) { codeStart, codeEnd ->
            val reach = measure(text, codeStart, view.paint, max(view.lineHeight, bottom - top))
            fill.color = theme.getCodeBackgroundColor(style)

            val from = layout.getPrimaryHorizontal(max(codeStart, start))
            // A code that runs on to the next line reaches this line's end.
            val to = if (codeEnd < end) layout.getPrimaryHorizontal(codeEnd) else layout.getLineRight(lineNumber)
            rect.set(
                min(from, to),
                max(0f, baseline + metrics.ascent - reach),
                max(from, to),
                // A text cut short by its line limit ends on a line that made no room.
                min(layout.height.toFloat(), baseline + metrics.descent + reach),
            )
            canvas.drawRoundRect(rect, RADIUS_DP * density, RADIUS_DP * density, fill)
        }
    }

    override fun chooseHeight(
        text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int,
        fm: Paint.FontMetricsInt, paint: TextPaint,
    ) {
        // Between two lines a surface has the line spacing to reach into; past the first and the last it would be cut.
        val first = start == 0
        val last = end == text.length
        if (text !is Spanned || !first && !last)
            return
        val view = view.get() ?: return

        forEachCode(start, end) { codeStart, _ ->
            val reach = measure(text, codeStart, paint, max(view.lineHeight, fm.descent - fm.ascent))
            if (first) {
                fm.ascent = min(fm.ascent, floor(metrics.ascent - reach).toInt())
                fm.top = min(fm.top, fm.ascent)
            }
            if (last) {
                fm.descent = max(fm.descent, ceil(metrics.descent + reach).toInt())
                fm.bottom = max(fm.bottom, fm.descent)
            }
        }
    }

    override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt) = Unit

    private inline fun forEachCode(start: Int, end: Int, action: (codeStart: Int, codeEnd: Int) -> Unit) {
        for (index in starts.indices) {
            if (ends[index] <= start)
                continue
            if (starts[index] >= end)
                break
            action(starts[index], ends[index])
        }
    }

    /**
     * Sets [style] and [metrics] to the code at [codeStart] as it is set there, smaller than the text around it or
     * larger in a heading, and gives how far its surface reaches above and below it on a line [lineHeight] tall:
     * less than the full padding where lines stand too close for the surfaces of two of them to stay apart.
     */
    private fun measure(text: Spanned, codeStart: Int, base: TextPaint, lineHeight: Int): Float {
        style.set(base)
        for (span in text.getSpans(codeStart, codeStart + 1, MetricAffectingSpan::class.java))
            span.updateMeasureState(style)
        style.getFontMetrics(metrics)
        val room = lineHeight - (metrics.descent - metrics.ascent) - LINE_GAP_DP * density
        return (room / 2).coerceIn(0f, PADDING_DP * density)
    }

    private companion object {
        /** The radius the design language gives inline code. */
        const val RADIUS_DP = 6

        /** How far a surface reaches above and below its code, and the least it stays from one on the next line. */
        const val PADDING_DP = 2
        const val LINE_GAP_DP = 1
    }
}
