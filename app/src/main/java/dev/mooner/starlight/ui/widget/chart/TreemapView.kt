package dev.mooner.starlight.ui.widget.chart

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.text.TextPaint
import dev.mooner.configdsl.R as SlR
import dev.mooner.starlight.R
import dev.mooner.starlight.ui.widget.Face

/** A whole cut into a tile for each part, the first one set apart. */
class TreemapView(context: Context) : ChartView(context) {

    /** A part of the whole, written as [name] and [value] where its tile has room. */
    class Part(val name: String, val value: String, val weight: Float)

    /** The largest first. */
    var parts: List<Part> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    private val gap = dp(4f)
    private val padX = dp(9f)
    private val padY = dp(8f)

    private val accentPaint = paint(R.color.chart_accent)
    private val restPaint = paint(SlR.color.sl_fill_2)
    private val pickedPaint = paint(SlR.color.sl_fill_3)

    private val accentNamePaint = textPaint(SlR.color.sl_on_gold, 12.5f, Face.BOLD)
    private val accentValuePaint = textPaint(SlR.color.sl_on_gold, 22f, Face.MONO)
    private val accentSmallValuePaint = textPaint(SlR.color.sl_on_gold, 12f, Face.MONO)
    private val namePaint = textPaint(SlR.color.sl_text_1, 12f, Face.MEDIUM)
    private val valuePaint = textPaint(SlR.color.sl_text_2, 12f, Face.MONO)
    private val rect = RectF()

    private val tiles: List<Tile>
        get() = treemap(parts.map(Part::weight), width + gap, height + gap)

    override fun partAt(x: Float, y: Float): Int =
        tiles.indexOfFirst { x >= it.left && x < it.left + it.width && y >= it.top && y < it.top + it.height }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        tiles.forEachIndexed { index, tile ->
            rect.set(tile.left, tile.top, tile.left + tile.width - gap, tile.top + tile.height - gap)
            val radius = minOf(dp(10f), rect.width() / 2, rect.height() / 2)
            canvas.drawRoundRect(rect, radius, radius, when (index) {
                0      -> accentPaint
                picked -> pickedPaint
                else   -> restPaint
            })
            drawLabel(canvas, parts[index], isAccent = index == 0)
        }
    }

    /** Writes the part into [rect]: its name over its value, else both in a line, else only what fits. */
    private fun drawLabel(canvas: Canvas, part: Part, isAccent: Boolean) {
        val names = if (isAccent) accentNamePaint else namePaint
        val large = if (isAccent) accentValuePaint else valuePaint
        val small = if (isAccent) accentSmallValuePaint else valuePaint
        val room = rect.width() - 2 * padX
        val nameWidth = names.measureText(part.name)
        val values = if (rect.height() >= 2 * padY + names.lineHeight + large.lineHeight && large.measureText(part.value) <= room) large else small
        val valueWidth = values.measureText(part.value)

        val isStacked = rect.height() >= 2 * padY + names.lineHeight + values.lineHeight
        when {
            isStacked && nameWidth <= room && valueWidth <= room -> {
                canvas.drawText(part.name, rect.left + padX, rect.top + padY - names.ascent(), names)
                canvas.drawText(part.value, rect.left + padX, rect.bottom - padY - values.descent(), values)
            }
            rect.height() < names.lineHeight -> return
            nameWidth + valueWidth + padX <= room -> {
                canvas.drawText(part.name, rect.left + padX, names.baselineAt(rect.centerY()), names)
                canvas.drawText(part.value, rect.right - padX - valueWidth, values.baselineAt(rect.centerY()), values)
            }
            nameWidth <= room ->
                canvas.drawText(part.name, rect.left + padX, names.baselineAt(rect.centerY()), names)
        }
    }

    private val TextPaint.lineHeight: Float
        get() = descent() - ascent()
}
