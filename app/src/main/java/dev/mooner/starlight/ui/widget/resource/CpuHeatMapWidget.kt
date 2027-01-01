package dev.mooner.starlight.ui.widget.resource

import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import dev.mooner.starlight.R
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.plugincore.widget.WidgetScope
import dev.mooner.starlight.plugincore.widget.widget
import dev.mooner.starlight.plugincore.widget.x
import dev.mooner.starlight.stats.ResourceReadings.Companion.WINDOW_MINUTES
import dev.mooner.starlight.ui.widget.Tone
import dev.mooner.starlight.ui.widget.chart.ChartView
import dev.mooner.starlight.ui.widget.chart.HeatMapView
import dev.mooner.starlight.ui.widget.createText
import dev.mooner.starlight.ui.widget.dp
import dev.mooner.starlight.ui.widget.isCompact
import dev.mooner.starlight.ui.widget.isNarrow
import dev.mooner.starlight.ui.widget.setSummary
import dev.mooner.starlight.ui.widget.setSummaryView
import dev.mooner.starlight.utils.getColorCompat
import dev.mooner.configdsl.R as SlR

const val WIDGET_CPU_HEAT_MAP = "widget_cpu_heat_map"

/** Which project used the CPU when, as a row of cells for each. */
val CpuHeatMapWidget = widget(WIDGET_CPU_HEAT_MAP) {
    name {
        Locale.ENGLISH { "CPU by time" }
        Locale.KOREAN  { "시간대별 CPU" }
    }
    span(default = 4 x 4, min = 2 x 1, max = 8 x 6)

    content {
        val binding = cpuPanel(SlR.drawable.ic_sl_chip, R.string.widget_cpu_by_time).fromTop()
        val cellMinutes = if (isNarrow) 10 else 5
        val chart = HeatMapView(context).apply { nameWidth = if (isCompact) 0 else rowNameWidth }
        val scale = createScale()

        fun rowOf(name: String, minutes: LongArray) =
            HeatMapView.Row(name, minutes.toList().chunked(cellMinutes) { it.sum().toFloat() })

        renderUsages(binding, chart) { usages ->
            if (isCompact) {
                chart.rows = listOf(rowOf("", usages.sumByMinute()))
                return@renderUsages binding.setSummaryView(chart)
            }

            val shown = usages.take(chartRows)
            chart.rows = shown.map { rowOf(it.project.name, it.minutes) }
            val cells = WINDOW_MINUTES / cellMinutes
            val picked = shown.getOrNull(chart.picked.floorDiv(cells))
            when {
                chart.picked != ChartView.NONE && picked != null -> {
                    val start = chart.picked % cells * cellMinutes
                    val used = formatCpuTime(picked.minutes.slice(start until start + cellMinutes).sum())
                    binding.setSummary(if (isNarrow) used else "${picked.project.name} ${clockAt(start)} · $used", Tone.NEUTRAL)
                }
                isNarrow -> binding.setSummary(lastHour, Tone.NEUTRAL)
                else -> binding.setSummaryView(scale, height = 16)
            }
            showRows(binding, chart, shown.size, createHourAxis(indent = chart.nameWidth))
        }
    }
}

/** What the darkness of a cell stands for. */
private fun WidgetScope.createScale(): LinearLayout =
    LinearLayout(context).apply {
        gravity = Gravity.END or Gravity.CENTER_VERTICAL
        addView(createText(translate {
            Locale.ENGLISH { "Less" }
            Locale.KOREAN  { "적음" }
        }, 11f, SlR.color.sl_text_3))
        HeatMapView.LEVEL_COLORS.forEachIndexed { level, color ->
            addView(View(context).apply {
                background = GradientDrawable().apply {
                    cornerRadius = context.dp(3).toFloat()
                    setColor(context.getColorCompat(color))
                }
            }, LinearLayout.LayoutParams(context.dp(10), context.dp(10)).apply {
                marginStart = context.dp(if (level == 0) 6 else 3)
            })
        }
        addView(createText(translate {
            Locale.ENGLISH { "More" }
            Locale.KOREAN  { "많음" }
        }, 11f, SlR.color.sl_text_3).apply { setPaddingRelative(context.dp(6), 0, 0, 0) })
    }
