package dev.mooner.starlight.ui.widget.resource

import dev.mooner.starlight.R
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.widget.widget
import dev.mooner.starlight.plugincore.widget.x
import dev.mooner.starlight.ui.widget.Tone
import dev.mooner.starlight.ui.widget.chart.TreemapView
import dev.mooner.starlight.ui.widget.filling
import dev.mooner.starlight.ui.widget.isCompact
import dev.mooner.starlight.ui.widget.setContent
import dev.mooner.starlight.ui.widget.setSummary
import dev.mooner.starlight.ui.widget.setSummaryView
import dev.mooner.configdsl.R as SlR

const val WIDGET_CPU_TREEMAP = "widget_cpu_treemap"

/** A share below it has no tile, as none of it would be seen. */
private const val MIN_SHARE = 0.01f

/** The CPU time of all the projects as an area, cut up by who used it. */
val CpuTreemapWidget = widget(WIDGET_CPU_TREEMAP) {
    name {
        Locale.ENGLISH { "CPU share" }
        Locale.KOREAN  { "CPU 비율" }
    }
    span(default = 4 x 3, min = 2 x 1, max = 8 x 6)

    content {
        val binding = cpuPanel(SlR.drawable.ic_sl_pie_chart, R.string.widget_cpu_share)
        val chart = TreemapView(context).filling()

        renderUsages(binding, chart) { usages ->
            val parts = usages.zip(usages.shares())
                .filter { (_, share) -> share >= MIN_SHARE }
                .map { (usage, share) -> TreemapView.Part(usage.project.name, formatShare(share), share) }
            chart.parts = parts
            if (isCompact)
                return@renderUsages binding.setSummaryView(chart)

            // A tile too small for its words tells them here once it is tapped.
            binding.setSummary(parts.getOrNull(chart.picked)?.let { "${it.name} ${it.value}" } ?: lastHour, Tone.NEUTRAL)
            binding.setContent(listOf(chart))
        }
    }
}
