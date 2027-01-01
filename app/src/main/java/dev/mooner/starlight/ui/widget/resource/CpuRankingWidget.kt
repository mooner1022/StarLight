package dev.mooner.starlight.ui.widget.resource

import dev.mooner.starlight.R
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.widget.widget
import dev.mooner.starlight.plugincore.widget.x
import dev.mooner.starlight.ui.widget.Tone
import dev.mooner.starlight.ui.widget.chart.ShareDrawable
import dev.mooner.starlight.ui.widget.createRow
import dev.mooner.starlight.ui.widget.isCompact
import dev.mooner.starlight.ui.widget.rowCapacity
import dev.mooner.starlight.ui.widget.setContent
import dev.mooner.starlight.ui.widget.setLegend
import dev.mooner.starlight.ui.widget.setSummary
import dev.mooner.configdsl.R as SlR

const val WIDGET_CPU_RANKING = "widget_cpu_ranking"

/** The projects by the CPU time they used, each on a row filled as far as its share. */
val CpuRankingWidget = widget(WIDGET_CPU_RANKING) {
    name {
        Locale.ENGLISH { "CPU ranking" }
        Locale.KOREAN  { "CPU 순위" }
    }
    span(default = 4 x 3, min = 2 x 1, max = 8 x 6)

    content {
        val binding = cpuPanel(SlR.drawable.ic_sl_chip, R.string.widget_cpu_ranking).fromTop()

        renderUsages(binding) { usages ->
            val shares = usages.shares()
            if (isCompact)
                return@renderUsages binding.setLegend("${usages.first().project.name} ${formatShare(shares.first())}", R.color.chart_accent)

            val shown = usages.take(rowCapacity())
            binding.setSummary(lastHour, Tone.NEUTRAL)
            binding.setContent(shown.mapIndexed { index, usage ->
                createRow(
                    title = usage.project.name,
                    value = formatShare(shares[index]),
                    titleColor = SlR.color.sl_text_1,
                    valueColor = SlR.color.sl_text_1,
                    fill = shown.size == rowCapacity(),
                    mono = true,
                ).apply { background = ShareDrawable(context, shares[index], isAccent = index == 0) }
            })
        }
    }
}
