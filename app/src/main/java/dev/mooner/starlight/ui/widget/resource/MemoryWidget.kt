package dev.mooner.starlight.ui.widget.resource

import dev.mooner.starlight.R
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.plugincore.widget.widget
import dev.mooner.starlight.plugincore.widget.x
import dev.mooner.starlight.ui.widget.Tone
import dev.mooner.starlight.ui.widget.chart.ChartView
import dev.mooner.starlight.ui.widget.chart.LineChartView
import dev.mooner.starlight.ui.widget.filling
import dev.mooner.starlight.ui.widget.isCompact
import dev.mooner.starlight.ui.widget.isNarrow
import dev.mooner.starlight.ui.widget.panel
import dev.mooner.starlight.ui.widget.setContent
import dev.mooner.starlight.ui.widget.setSummary
import dev.mooner.configdsl.R as SlR

const val WIDGET_MEMORY = "widget_memory"

/** The heap of the app over the last hour, under the limit it has. */
val MemoryWidget = widget(WIDGET_MEMORY) {
    name {
        Locale.ENGLISH { "App memory" }
        Locale.KOREAN  { "앱 메모리" }
    }
    span(default = 4 x 2, min = 2 x 1, max = 8 x 6)

    content {
        val binding = panel(SlR.drawable.ic_sl_trend, R.string.widget_memory)
        val chart = LineChartView(context).filling().apply { isCurved = false }

        renderReadings(chart) {
            val load = readings.load
            val used = formatMemory(load.heapBytes)
            val tone = if (load.isHeapHigh) Tone.WARN else Tone.NEUTRAL
            if (isCompact)
                return@renderReadings binding.setSummary(used, tone)

            val history = readings.heapHistory()
            val limit = formatMemory(load.heapLimitBytes)
            chart.peak = load.heapLimitBytes.toFloat()
            chart.values = history.map { it?.toFloat() }
            chart.limit = if (isNarrow)
                limit
            else
                translate {
                    Locale.ENGLISH { "Limit $limit" }
                    Locale.KOREAN  { "한도 $limit" }
                }
            chart.contentDescription = "$used / $limit"

            if (chart.picked != ChartView.NONE)
                binding.setSummary("${clockAt(chart.picked)} · ${history[chart.picked]?.let(::formatMemory) ?: "-"}", Tone.NEUTRAL)
            else
                binding.setSummary(used, tone)
            binding.setContent(listOf(chart, createHourAxis()))
        }
    }
}
