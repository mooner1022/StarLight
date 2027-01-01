package dev.mooner.starlight.ui.widget.resource

import dev.mooner.starlight.R
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.widget.widget
import dev.mooner.starlight.plugincore.widget.x
import dev.mooner.starlight.ui.widget.ActivityChartView
import dev.mooner.starlight.ui.widget.Tone
import dev.mooner.starlight.ui.widget.chart.ChartView
import dev.mooner.starlight.ui.widget.filling
import dev.mooner.starlight.ui.widget.isCompact
import dev.mooner.starlight.ui.widget.isNarrow
import dev.mooner.starlight.ui.widget.setContent
import dev.mooner.starlight.ui.widget.setLegend
import dev.mooner.starlight.ui.widget.setSummary
import dev.mooner.starlight.ui.widget.setSummaryView
import dev.mooner.configdsl.R as SlR

const val WIDGET_CPU_COLUMNS = "widget_cpu_columns"

/** The CPU time of all the projects over the last hour, with the heaviest one's part set apart. */
val CpuColumnsWidget = widget(WIDGET_CPU_COLUMNS) {
    name {
        Locale.ENGLISH { "CPU usage" }
        Locale.KOREAN  { "CPU 사용량" }
    }
    span(default = 4 x 2, min = 2 x 1, max = 8 x 6)

    content {
        val binding = cpuPanel(SlR.drawable.ic_sl_pulse, R.string.widget_cpu_usage)
        val chart = ActivityChartView(context).filling().apply { slotWidth = if (isCompact) 7 else 9 }

        renderUsages(binding, chart) { usages ->
            val minutes = usages.sumByMinute()
            chart.parts = usages.first().minutes.toIntArray()
            chart.values = minutes.toIntArray()
            if (isCompact)
                return@renderUsages binding.setSummaryView(chart)

            if (chart.picked != ChartView.NONE) {
                val picked = chart.indicesOf(chart.picked)
                binding.setSummary("${clockAt(picked.first)} · ${formatCpuTime(minutes.slice(picked).sum())}", Tone.NEUTRAL)
            } else {
                val share = formatShare(usages.shares().first())
                binding.setLegend(if (isNarrow) share else "${usages.first().project.name} $share", R.color.chart_accent)
            }
            binding.setContent(listOf(chart, createHourAxis()))
        }
    }
}
