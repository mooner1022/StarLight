package dev.mooner.starlight.ui.widget.resource

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.lifecycle.Lifecycle
import dev.mooner.starlight.R
import dev.mooner.starlight.databinding.WidgetPanelBinding
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.plugincore.widget.WidgetScope
import dev.mooner.starlight.stats.ResourceReadings
import dev.mooner.starlight.stats.ResourceReadings.Companion.WINDOW_MINUTES
import dev.mooner.starlight.stats.ResourceReadings.Load
import dev.mooner.starlight.stats.ResourceReadings.Usage
import dev.mooner.starlight.stats.ResourceStats
import dev.mooner.starlight.ui.widget.Tone
import dev.mooner.starlight.ui.widget.chart.ChartView
import dev.mooner.starlight.ui.widget.createAxis
import dev.mooner.starlight.ui.widget.createMessage
import dev.mooner.starlight.ui.widget.dp
import dev.mooner.starlight.ui.widget.fitRows
import dev.mooner.starlight.ui.widget.isCompact
import dev.mooner.starlight.ui.widget.isNarrow
import dev.mooner.starlight.ui.widget.panel
import dev.mooner.starlight.ui.widget.rowCapacity
import dev.mooner.starlight.ui.widget.setContent
import dev.mooner.starlight.ui.widget.setSummary
import java.text.SimpleDateFormat
import kotlin.math.roundToInt
import java.util.Locale as JavaLocale

/** What the widget draws: the readings of this app, or made-up ones where it is shown to be picked. */
internal val WidgetScope.readings: ResourceReadings
    get() = if (isPreview) SampleReadings else ResourceStats

/** A panel on the CPU time of the projects, named [title] where there is room for more than what it is about. */
internal fun WidgetScope.cpuPanel(@DrawableRes icon: Int, @StringRes title: Int): WidgetPanelBinding =
    panel(icon, if (isNarrow) R.string.widget_cpu else title)

/** Has the panel list its rows from the top on, for one that is often taller than they need. */
internal fun WidgetPanelBinding.fromTop(): WidgetPanelBinding = apply {
    panelContent.gravity = Gravity.TOP
}

/** Runs [render] now, at each reading while the widget is on screen, and when a part of [chart] is picked, unless it is a mere line. */
internal fun WidgetScope.renderReadings(chart: ChartView? = null, render: () -> Unit) {
    if (!isCompact)
        chart?.onPick = render
    render()
    repeatWhile(Lifecycle.State.STARTED) {
        readings.updates.collect { render() }
    }
}

/** The same with the projects that used the CPU lately, the heaviest first. Where there are none, the panel tells so. */
internal fun WidgetScope.renderUsages(binding: WidgetPanelBinding, chart: ChartView? = null, render: (List<Usage>) -> Unit) {
    val title = binding.panelTitle.text
    renderReadings(chart) {
        val usages = readings.usages()
        chart?.contentDescription = usages.describe()
        if (usages.isNotEmpty())
            return@renderReadings render(usages)
        binding.panelTitle.text = title
        showQuiet(binding)
    }
}

/** Has the panel tell that no project used the CPU lately. */
private fun WidgetScope.showQuiet(binding: WidgetPanelBinding) {
    if (isCompact) {
        binding.setSummary(translate {
            Locale.ENGLISH { "Quiet" }
            Locale.KOREAN  { "조용해요" }
        }, Tone.MUTED)
        return
    }
    binding.setSummary("", Tone.MUTED)
    binding.setContent(listOf(createMessage(translate {
        Locale.ENGLISH { "No project used the CPU in the last hour" }
        Locale.KOREAN  { "최근 1시간 동안 CPU를 쓴 프로젝트가 없어요" }
    })))
}

/** The width in px of the names that lead the rows of a chart. */
internal val WidgetScope.rowNameWidth: Int
    get() = context.dp(if (isNarrow) 50 else 72)

/** How many rows of a chart the panel has room for, over the chart's axis. */
internal val WidgetScope.chartRows: Int
    get() = rowCapacity(rowHeight = if (isNarrow || span.y < 3) 16 else 24, reserved = AXIS_HEIGHT)

/** Fills the panel with [chart], which has [rows] rows, over its [axis]. */
internal fun WidgetScope.showRows(binding: WidgetPanelBinding, chart: View, rows: Int, axis: View) {
    fitRows(chart, rows, MAX_ROW_HEIGHT, reserved = AXIS_HEIGHT)
    binding.setContent(listOf(chart, axis))
}

/** The axis of a chart over the last hour. */
internal fun WidgetScope.createHourAxis(indent: Int = 0): LinearLayout =
    createAxis(clockAt(0), nowLabel, indent)

private const val AXIS_HEIGHT = 20
private const val MAX_ROW_HEIGHT = 32

/** The share of its limit from which the heap is close to running out. */
private const val HIGH_HEAP = 0.85f

internal val Load.isHeapHigh: Boolean
    get() = heap >= HIGH_HEAP

/** The part of the CPU time of every project that each one used. */
internal fun List<Usage>.shares(): List<Float> {
    val total = sumOf(Usage::total).toFloat()
    return map { it.total / total }
}

/** The CPU time of all the projects together, in milliseconds by the minute. */
internal fun List<Usage>.sumByMinute(): LongArray =
    LongArray(WINDOW_MINUTES) { minute -> sumOf { it.minutes[minute] } }

internal fun LongArray.toIntArray(): IntArray =
    IntArray(size) { this[it].toInt() }

/** What a chart of the projects tells, for a screen reader. */
internal fun List<Usage>.describe(): String =
    zip(shares()) { usage, share -> "${usage.project.name} ${formatShare(share)}" }.joinToString()

internal val WidgetScope.lastHour: String
    get() = if (isNarrow)
        translate {
            Locale.ENGLISH { "1 h" }
            Locale.KOREAN  { "1시간" }
        }
    else
        translate {
            Locale.ENGLISH { "Last hour" }
            Locale.KOREAN  { "최근 1시간" }
        }

internal val nowLabel: String
    get() = translate {
        Locale.ENGLISH { "Now" }
        Locale.KOREAN  { "지금" }
    }

/** The time of day at the minute [index] of the window. */
internal fun clockAt(index: Int): String =
    SimpleDateFormat("HH:mm", JavaLocale.getDefault())
        .format(System.currentTimeMillis() - (WINDOW_MINUTES - 1 - index) * 60_000L)

internal fun formatShare(share: Float): String =
    if (share > 0f && share < 0.01f) "<1%" else "${(share * 100).roundToInt()}%"

internal fun formatCpuTime(millis: Long): String =
    when {
        millis < 1_000  -> "${millis}ms"
        millis < 60_000 -> "%.1f".format(millis / 100 / 10f).let {
            translate {
                Locale.ENGLISH { "${it}s" }
                Locale.KOREAN  { "${it}초" }
            }
        }
        else -> {
            val minutes = millis / 60_000
            val seconds = millis / 1000 % 60
            translate {
                Locale.ENGLISH { "${minutes}m ${seconds}s" }
                Locale.KOREAN  { "${minutes}분 ${seconds}초" }
            }
        }
    }

internal fun formatMemory(bytes: Long): String =
    "${(bytes / (1024f * 1024f)).roundToInt()}MB"
