package dev.mooner.starlight.ui.widget.chart

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import dev.mooner.configdsl.R as SlR
import dev.mooner.starlight.R
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** The app's star as a dial: a petal is lit for every eighth of [value]. */
class StarDialView(context: Context) : ChartView(context) {

    /** From 0 to 1. */
    var value: Float = 0f
        set(value) {
            field = value
            invalidate()
        }

    /** Whether the value is one to look after. */
    var isHigh: Boolean = false

    private val litPaint = paint(R.color.chart_accent, ::asPetal)
    private val highPaint = paint(SlR.color.sl_attn_dot, ::asPetal)
    private val restPaint = paint(SlR.color.sl_fill_2, ::asPetal)
    private val petal = Path()

    private fun asPetal(paint: Paint) = with(paint) {
        style = Paint.Style.FILL_AND_STROKE
        strokeJoin = Paint.Join.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val unit = min(width, height) / 128f
        val lit = litPetals(value)
        for (index in 0 until PETALS) {
            val paint = when {
                index >= lit -> restPaint
                isHigh       -> highPaint
                else         -> litPaint
            }
            paint.strokeWidth = 3 * unit
            petal.rewind()
            OUTLINE.forEachIndexed { corner, (radius, degrees) ->
                val angle = Math.toRadians(-90.0 + 360.0 / PETALS * index + degrees)
                val x = width / 2 + (unit * radius * cos(angle)).toFloat()
                val y = height / 2 + (unit * radius * sin(angle)).toFloat()
                if (corner == 0) petal.moveTo(x, y) else petal.lineTo(x, y)
            }
            petal.close()
            canvas.drawPath(petal, paint)
        }
    }

    companion object {

        private const val PETALS = 8

        /** A petal's corners, as the distance from the middle, of 64 to the edge, and the degrees off its axis. */
        private val OUTLINE = listOf(10f to 0f, 38f to -17f, 62f to 0f, 38f to 17f)

        /** How many petals [value] lights: to the nearest, but one as soon as there is anything. */
        fun litPetals(value: Float): Int =
            if (value <= 0f) 0 else (value * PETALS).roundToInt().coerceIn(1, PETALS)
    }
}
