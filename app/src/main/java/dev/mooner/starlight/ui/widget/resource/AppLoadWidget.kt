package dev.mooner.starlight.ui.widget.resource

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.Space
import androidx.core.view.isVisible
import dev.mooner.starlight.R
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.plugincore.widget.WidgetScope
import dev.mooner.starlight.plugincore.widget.widget
import dev.mooner.starlight.plugincore.widget.x
import dev.mooner.starlight.stats.ResourceReadings.Load
import dev.mooner.starlight.ui.widget.Face
import dev.mooner.starlight.ui.widget.Tone
import dev.mooner.starlight.ui.widget.chart.StarDialView
import dev.mooner.starlight.ui.widget.createText
import dev.mooner.starlight.ui.widget.dp
import dev.mooner.starlight.ui.widget.isCompact
import dev.mooner.starlight.ui.widget.isNarrow
import dev.mooner.starlight.ui.widget.panel
import dev.mooner.starlight.ui.widget.setContent
import dev.mooner.starlight.ui.widget.setSummary
import dev.mooner.starlight.ui.widget.setSummaryView
import dev.mooner.configdsl.R as SlR

const val WIDGET_APP_LOAD = "widget_app_load"

private const val HIGH_CPU = 0.8f
private const val HIGH_QUEUE = 0.5f

/** How many events can wait for one project, which is what a full dial stands for. */
private const val QUEUE_SIZE = 256f

private class Gauge(val label: String, val figure: String, val value: Float, val isHigh: Boolean)

/** What the app uses right now, as a star for each thing it can run out of. */
val AppLoadWidget = widget(WIDGET_APP_LOAD) {
    name {
        Locale.ENGLISH { "App load" }
        Locale.KOREAN  { "앱 부하" }
    }
    span(default = 4 x 2, min = 2 x 1, max = 8 x 4)

    content {
        val binding = panel(SlR.drawable.ic_sl_pulse, R.string.widget_load)
        // The gauge names itself where there is no room for both.
        val hasTitle = !(isCompact && isNarrow)
        binding.panelIcon.isVisible = hasTitle
        binding.panelTitle.isVisible = hasTitle
        binding.setSummary(nowLabel, Tone.NEUTRAL)

        renderReadings {
            val gauges = gaugesOf(readings.load)
            val single = gauges.find(Gauge::isHigh) ?: gauges.first()
            if (isCompact)
                return@renderReadings binding.setSummaryView(createGauge(single).apply {
                    if (hasTitle) gravity = Gravity.END or Gravity.CENTER_VERTICAL
                })

            val shown = if (isNarrow) listOf(single) else gauges
            binding.setContent(listOf(createGaugeRow(shown.map { if (span.y > 2) createTallGauge(it) else createGauge(it) })))
        }
    }
}

private fun gaugesOf(load: Load): List<Gauge> {
    val queue = load.queuedEvents / QUEUE_SIZE
    return listOf(
        Gauge("CPU", formatShare(load.cpu), load.cpu, isHigh = load.cpu >= HIGH_CPU),
        Gauge(translate {
            Locale.ENGLISH { "Memory" }
            Locale.KOREAN  { "메모리" }
        }, formatShare(load.heap), load.heap, isHigh = load.isHeapHigh),
        Gauge(translate {
            Locale.ENGLISH { "Queue" }
            Locale.KOREAN  { "대기열" }
        }, load.queuedEvents.toString(), queue.coerceAtMost(1f), isHigh = queue >= HIGH_QUEUE),
    )
}

private fun WidgetScope.createDial(gauge: Gauge): StarDialView =
    StarDialView(context).apply {
        value = gauge.value
        isHigh = gauge.isHigh
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

private fun WidgetScope.createFigure(gauge: Gauge, sizeSp: Float) =
    createText(gauge.figure, sizeSp, if (gauge.isHigh) SlR.color.sl_attn else SlR.color.sl_text_1, Face.MONO)

private fun WidgetScope.createLabel(gauge: Gauge) =
    createText(gauge.label, 11f, SlR.color.sl_text_2)

/** A dial with its figure and label beside it, all in a line where the widget is one. */
private fun WidgetScope.createGauge(gauge: Gauge): LinearLayout =
    LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        val dialSize = context.dp(when {
            isCompact -> 28
            isNarrow  -> 60
            else      -> 40
        })
        addView(createDial(gauge), LinearLayout.LayoutParams(dialSize, dialSize))
        addView(LinearLayout(context).apply {
            orientation = if (isCompact) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            addView(createFigure(gauge, if (isCompact) 14f else 18f))
            addView(createLabel(gauge).apply { if (isCompact) setPaddingRelative(context.dp(4), 0, 0, 0) })
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            marginStart = context.dp(6)
        })
    }

/** A dial as large as there is room, over its figure and label. */
private fun WidgetScope.createTallGauge(gauge: Gauge): LinearLayout =
    LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        addView(createDial(gauge), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            setMargins(context.dp(6), 0, context.dp(6), context.dp(6))
        })
        for (text in listOf(createFigure(gauge, 18f), createLabel(gauge)))
            addView(text, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

/** [gauges] across the panel, with what room is left between them unless they take a part of it each. */
private fun WidgetScope.createGaugeRow(gauges: List<LinearLayout>): LinearLayout =
    LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        gauges.forEachIndexed { index, gauge ->
            if (index > 0 && gauge.layoutParams == null)
                addView(Space(context), LinearLayout.LayoutParams(0, 0, 1f))
            addView(gauge)
        }
    }
