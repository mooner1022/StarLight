package dev.mooner.starlight.ui.agent

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.LineBackgroundSpan
import dev.mooner.configdsl.R as SlR

/**
 * Colors the unified-diff text of [dev.mooner.starlight.agent.tools.TextDiff]: an added line in green on a soft green
 * and a removed one in red on a soft red, each filling the whole width of its line; hunk headers are quiet. The block
 * it goes in (the surface, a ring and the small radius, in Maple Mono) is the view's.
 */
internal object DiffText {

    fun render(context: Context, diff: String): CharSequence {
        val added = context.getColor(SlR.color.sl_ok)
        val addedFill = context.getColor(SlR.color.sl_ok_soft)
        val removed = context.getColor(SlR.color.sl_danger)
        val removedFill = context.getColor(SlR.color.sl_danger_soft)
        val faint = context.getColor(SlR.color.sl_text_3)
        val out = SpannableStringBuilder()
        val lines = diff.lines()
        lines.forEachIndexed { index, line ->
            val start = out.length
            out.append(line)
            val end = out.length
            if (index < lines.lastIndex)
                out.append('\n')
            val (text, fill) = when {
                line.startsWith("@@") || line.startsWith("…") -> faint to null
                line.startsWith("+")                          -> added to addedFill
                line.startsWith("-")                          -> removed to removedFill
                else                                          -> null to null
            }
            if (text != null)
                out.setSpan(ForegroundColorSpan(text), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (fill != null)
                out.setSpan(LineFill(fill), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return out
    }

    /** Paints the whole width of the line behind its text, where a background span would stop at the last letter. */
    private class LineFill(private val color: Int) : LineBackgroundSpan {
        override fun drawBackground(
            canvas: Canvas, paint: Paint, left: Int, right: Int, top: Int, baseline: Int, bottom: Int,
            text: CharSequence, start: Int, end: Int, lineNumber: Int,
        ) {
            val before = paint.color
            paint.color = color
            canvas.drawRect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat(), paint)
            paint.color = before
        }
    }
}
