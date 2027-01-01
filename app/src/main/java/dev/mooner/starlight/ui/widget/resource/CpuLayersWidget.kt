package dev.mooner.starlight.ui.widget.resource

import android.widget.LinearLayout
import androidx.annotation.ColorRes
import dev.mooner.starlight.R
import dev.mooner.starlight.plugincore.project.ProjectID
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.plugincore.widget.WidgetScope
import dev.mooner.starlight.plugincore.widget.widget
import dev.mooner.starlight.plugincore.widget.x
import dev.mooner.starlight.stats.ResourceReadings.Usage
import dev.mooner.starlight.ui.widget.Tone
import dev.mooner.starlight.ui.widget.chart.ChartView
import dev.mooner.starlight.ui.widget.chart.LayerChartView
import dev.mooner.starlight.ui.widget.createText
import dev.mooner.starlight.ui.widget.dp
import dev.mooner.starlight.ui.widget.filling
import dev.mooner.starlight.ui.widget.isCompact
import dev.mooner.starlight.ui.widget.isNarrow
import dev.mooner.starlight.ui.widget.setContent
import dev.mooner.starlight.ui.widget.setLegendDot
import dev.mooner.starlight.ui.widget.setSummary
import dev.mooner.starlight.ui.widget.setSummaryView
import dev.mooner.configdsl.R as SlR

const val WIDGET_CPU_LAYERS = "widget_cpu_layers"

private val SERIES_COLORS = listOf(R.color.chart_series_1, R.color.chart_series_2, R.color.chart_series_3)

private class Series(val name: String, val minutes: LongArray, @ColorRes val color: Int)

/** The CPU time of the heaviest projects over the last hour, laid on top of each other. */
val CpuLayersWidget = widget(WIDGET_CPU_LAYERS) {
    name {
        Locale.ENGLISH { "Stacked CPU" }
        Locale.KOREAN  { "CPU 누적" }
    }
    span(default = 4 x 3, min = 2 x 1, max = 8 x 6)

    content {
        val binding = cpuPanel(SlR.drawable.ic_sl_trend, R.string.widget_cpu_stacked)
        val chart = LayerChartView(context).filling()
        val slots = arrayOfNulls<ProjectID>(SERIES_COLORS.size)

        /** The heaviest projects, each in the color it got when it came among them, and the others as one. */
        fun seriesOf(usages: List<Usage>): List<Series> {
            val heaviest = usages.take(slots.size).associateBy { it.project.id }
            for (slot in slots.indices)
                if (slots[slot] !in heaviest)
                    slots[slot] = null
            for (id in heaviest.keys - slots.toSet())
                slots[slots.indexOf(null)] = id

            val series = slots.zip(SERIES_COLORS).mapNotNull { (id, color) ->
                heaviest[id]?.let { Series(it.project.name, it.minutes, color) }
            }
            val others = usages.drop(slots.size)
            if (others.isEmpty())
                return series
            return series + Series(translate {
                Locale.ENGLISH { "Others" }
                Locale.KOREAN  { "그 외" }
            }, others.sumByMinute(), R.color.chart_rest)
        }

        renderUsages(binding, chart) { usages ->
            val series = seriesOf(usages)
            chart.layers = series.map { LayerChartView.Layer(it.minutes.map(Long::toFloat), it.color) }
            if (isCompact)
                return@renderUsages binding.setSummaryView(chart)

            val minutes = usages.sumByMinute()
            val total = formatCpuTime(minutes.sum())
            binding.setSummary(when {
                chart.picked != ChartView.NONE -> "${clockAt(chart.picked)} · ${formatCpuTime(minutes[chart.picked])}"
                isNarrow -> total
                else -> translate {
                    Locale.ENGLISH { "$total in total" }
                    Locale.KOREAN  { "합계 $total" }
                }
            }, Tone.NEUTRAL)
            // Who is who comes before when, where there is no room for both.
            binding.setContent(listOfNotNull(
                chart,
                createHourAxis().takeIf { span.y > 2 || isNarrow },
                createLegend(series).takeIf { span.y > 2 || !isNarrow },
            ))
        }
    }
}

private fun WidgetScope.createLegend(series: List<Series>): LinearLayout =
    LinearLayout(context).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        series.take(if (isNarrow) 2 else series.size).forEachIndexed { index, it ->
            addView(createText(it.name, 11f, SlR.color.sl_text_2).apply {
                maxWidth = context.dp(if (isNarrow) 64 else 84)
                setLegendDot(it.color)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                if (index > 0)
                    marginStart = context.dp(12)
            })
        }
    }
