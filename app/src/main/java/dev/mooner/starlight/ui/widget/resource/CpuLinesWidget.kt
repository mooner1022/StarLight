package dev.mooner.starlight.ui.widget.resource

import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import dev.mooner.starlight.R
import dev.mooner.starlight.plugincore.project.ProjectInfo
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.widget.WidgetScope
import dev.mooner.starlight.plugincore.widget.widget
import dev.mooner.starlight.plugincore.widget.x
import dev.mooner.starlight.stats.ResourceReadings.Usage
import dev.mooner.starlight.ui.projects.loadProjectIcon
import dev.mooner.starlight.ui.widget.Face
import dev.mooner.starlight.ui.widget.Tone
import dev.mooner.starlight.ui.widget.chart.LineChartView
import dev.mooner.starlight.ui.widget.chart.smoothed
import dev.mooner.starlight.ui.widget.createText
import dev.mooner.starlight.ui.widget.dp
import dev.mooner.starlight.ui.widget.isCompact
import dev.mooner.starlight.ui.widget.isNarrow
import dev.mooner.starlight.ui.widget.rowCapacity
import dev.mooner.starlight.ui.widget.setContent
import dev.mooner.starlight.ui.widget.setSummary
import dev.mooner.starlight.ui.widget.setSummaryView
import dev.mooner.configdsl.R as SlR

const val WIDGET_CPU_LINES = "widget_cpu_lines"

private const val LINE_ROW_HEIGHT = 32

/** A line over the last hour for each project, all on one scale. */
val CpuLinesWidget = widget(WIDGET_CPU_LINES) {
    name {
        Locale.ENGLISH { "CPU by project" }
        Locale.KOREAN  { "프로젝트별 CPU" }
    }
    span(default = 4 x 4, min = 2 x 1, max = 8 x 6)

    content {
        val binding = cpuPanel(SlR.drawable.ic_sl_trend, R.string.widget_cpu_by_project).fromTop()

        renderUsages(binding) { usages ->
            val shown = usages.take(rowCapacity(LINE_ROW_HEIGHT))
            val lines = shown.map { usage -> usage.minutes.map(Long::toFloat).smoothed() }
            val peak = lines.maxOf { it.max() }
            if (isCompact) {
                binding.panelTitle.text = shown.first().project.name
                return@renderUsages binding.setSummaryView(createLine(lines.first(), peak, isFirst = true))
            }
            binding.setSummary(lastHour, Tone.NEUTRAL)
            binding.setContent(shown.mapIndexed { index, usage ->
                createLineRow(usage, createLine(lines[index], peak, isFirst = index == 0), isFirst = index == 0)
            })
        }
    }
}

private fun WidgetScope.createLine(values: List<Float>, peak: Float, isFirst: Boolean): LineChartView =
    LineChartView(context).apply {
        this.values = values
        this.peak = peak
        color = if (isFirst) R.color.chart_line else R.color.chart_line_rest
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

private fun WidgetScope.createLineRow(usage: Usage, line: View, isFirst: Boolean): LinearLayout =
    LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, context.dp(LINE_ROW_HEIGHT))

        fun add(view: View, width: Int, height: Int = LinearLayout.LayoutParams.WRAP_CONTENT, weight: Float = 0f) =
            addView(view, LinearLayout.LayoutParams(width, height, weight).apply {
                if (childCount > 0)
                    marginStart = context.dp(8)
            })

        if (!isNarrow)
            add(createProjectIcon(usage.project), context.dp(28), context.dp(28))
        add(createText(usage.project.name, 12.5f, SlR.color.sl_text_1, if (isFirst) Face.BOLD else Face.REGULAR),
            context.dp(if (isNarrow) 42 else 64))
        add(line, 0, LinearLayout.LayoutParams.MATCH_PARENT, weight = 1f)
        add(createText(formatCpuTime(usage.total), 12f, if (isFirst) SlR.color.sl_text_gold else SlR.color.sl_text_2, Face.MEDIUM).apply {
            gravity = Gravity.END
            minWidth = context.dp(36)
        }, LinearLayout.LayoutParams.WRAP_CONTENT)
    }

private fun WidgetScope.createProjectIcon(project: ProjectInfo): ImageView =
    ImageView(context).apply {
        setBackgroundResource(SlR.drawable.bg_sl_entity_icon)
        context.dp(6).let { setPadding(it, it, it, it) }
        scaleType = ImageView.ScaleType.FIT_CENTER
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        loadProjectIcon(project)
    }
