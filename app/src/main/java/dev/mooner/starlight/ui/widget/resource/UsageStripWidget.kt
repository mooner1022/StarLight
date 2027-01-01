package dev.mooner.starlight.ui.widget.resource

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import dev.mooner.starlight.R
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.plugincore.widget.WidgetScope
import dev.mooner.starlight.plugincore.widget.widget
import dev.mooner.starlight.plugincore.widget.x
import dev.mooner.starlight.ui.widget.ActivityChartView
import dev.mooner.starlight.ui.widget.Face
import dev.mooner.starlight.ui.widget.chart.LineChartView
import dev.mooner.starlight.ui.widget.createText
import dev.mooner.starlight.ui.widget.isNarrow
import dev.mooner.starlight.ui.widget.panel
import dev.mooner.starlight.ui.widget.setSummaryView
import dev.mooner.starlight.utils.getColorCompat
import dev.mooner.configdsl.R as SlR

const val WIDGET_USAGE_STRIP = "widget_usage_strip"

private const val SETTING_SHOWN = "shown"
private const val SHOW_CPU = "cpu"
private const val SHOW_MEMORY = "memory"

/** What the whole app uses right now, in one line with the last hour before it. */
val UsageStripWidget = widget(WIDGET_USAGE_STRIP) {
    name {
        Locale.ENGLISH { "Usage in a line" }
        Locale.KOREAN  { "한 줄 사용량" }
    }
    span(default = 4 x 1, min = 2 x 1, max = 8 x 1)

    settings {
        choice(
            id = SETTING_SHOWN,
            title = translate {
                Locale.ENGLISH { "Show" }
                Locale.KOREAN  { "표시할 항목" }
            },
            options = listOf(
                SHOW_CPU to "CPU",
                SHOW_MEMORY to translate {
                    Locale.ENGLISH { "Memory" }
                    Locale.KOREAN  { "메모리" }
                },
            ),
        )
    }

    content {
        val isMemory = settings.string(SETTING_SHOWN) == SHOW_MEMORY
        val binding = if (isMemory)
            panel(SlR.drawable.ic_sl_trend, R.string.widget_memory_short)
        else
            panel(SlR.drawable.ic_sl_chip, R.string.widget_cpu)
        val columns = ActivityChartView(context).apply { slotWidth = 7 }
        val line = LineChartView(context).apply { isCurved = false }
        val figure = createText("", if (isNarrow) 16f else 19f, SlR.color.sl_text_1, Face.MONO)
        binding.setSummaryView(createReadout((if (isMemory) line else columns).takeUnless { isNarrow }, figure))

        renderReadings {
            val load = readings.load
            if (isMemory) {
                val history = readings.heapHistory()
                line.peak = history.maxOf { it ?: 0 }.toFloat()
                line.values = history.map { it?.toFloat() }
                figure.text = formatMemory(load.heapBytes)
                figure.setTextColor(context.getColorCompat(if (load.isHeapHigh) SlR.color.sl_attn else SlR.color.sl_text_1))
            } else {
                columns.values = readings.cpuHistory().toIntArray()
                figure.text = formatShare(load.cpu)
            }
        }
    }
}

/** A chart and the figure it comes to, side by side for the end of a header; with no chart only the figure. */
private fun WidgetScope.createReadout(chart: View?, figure: View): LinearLayout =
    LinearLayout(context).apply {
        gravity = Gravity.END or Gravity.CENTER_VERTICAL
        if (chart != null)
            addView(chart, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        addView(figure, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            if (chart != null)
                marginStart = resources.getDimensionPixelSize(R.dimen.widget_spacing)
        })
    }
