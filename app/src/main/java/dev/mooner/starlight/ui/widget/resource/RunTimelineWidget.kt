package dev.mooner.starlight.ui.widget.resource

import dev.mooner.starlight.R
import dev.mooner.starlight.plugincore.Session
import dev.mooner.starlight.plugincore.project.Project
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.plugincore.widget.widget
import dev.mooner.starlight.plugincore.widget.x
import dev.mooner.starlight.ui.widget.Tone
import dev.mooner.starlight.ui.widget.chart.RunTimelineView
import dev.mooner.starlight.ui.widget.chart.RunTimelineView.Lane
import dev.mooner.starlight.ui.widget.chart.RunTimelineView.Mark
import dev.mooner.starlight.ui.widget.createAxis
import dev.mooner.starlight.ui.widget.createMessage
import dev.mooner.starlight.ui.widget.isCompact
import dev.mooner.starlight.ui.widget.isNarrow
import dev.mooner.starlight.ui.widget.panel
import dev.mooner.starlight.ui.widget.setContent
import dev.mooner.starlight.ui.widget.setSummary
import kotlin.time.Duration.Companion.seconds
import dev.mooner.configdsl.R as SlR

const val WIDGET_RUN_TIMELINE = "widget_run_timeline"

/** What the projects ran in the last minute, and what has been running for too long. */
val RunTimelineWidget = widget(WIDGET_RUN_TIMELINE) {
    name {
        Locale.ENGLISH { "Recent runs" }
        Locale.KOREAN  { "실행 기록" }
    }
    span(default = 4 x 3, min = 2 x 1, max = 8 x 6)

    content {
        val binding = panel(SlR.drawable.ic_sl_timer, R.string.widget_runs).fromTop()
        val windowSeconds = if (isNarrow) 30 else 60
        val window = translate {
            Locale.ENGLISH { "${windowSeconds}s" }
            Locale.KOREAN  { if (isNarrow) "30초" else "1분" }
        }
        val chart = RunTimelineView(context).apply {
            windowMillis = windowSeconds * 1000L
            nameWidth = rowNameWidth
        }

        fun render() {
            val now = System.currentTimeMillis()
            val lanes = (if (isPreview) SampleReadings.lanes(now) else recentLanes())
                .map { lane -> Lane(lane.name, lane.marks.filter { it.startMillis + it.durationMillis >= now - chart.windowMillis }) }
                .filter { it.marks.isNotEmpty() }
            val slowLane = lanes.filter(Lane::isSlow).maxByOrNull { lane -> lane.marks.filter(Mark::isSlow).maxOf(Mark::durationMillis) }
            val slowest = slowLane?.marks?.filter(Mark::isSlow)?.maxBy(Mark::durationMillis)
            val slowText = slowest?.let { it.label ?: formatCpuTime(it.durationMillis) }
            val slowCount = lanes.sumOf { it.marks.count(Mark::isSlow) }
            val count = lanes.sumOf { it.marks.size }

            if (isCompact)
                binding.panelTitle.text = slowLane?.name ?: context.getString(R.string.widget_runs)
            when {
                slowText != null && isNarrow -> binding.setSummary(slowText, Tone.WARN)
                slowCount > 0 -> binding.setSummary(translate {
                    Locale.ENGLISH { "$slowCount slow" }
                    Locale.KOREAN  { "${slowCount}개 오래 걸림" }
                }, Tone.WARN)
                count > 0 -> binding.setSummary(translate {
                    Locale.ENGLISH { if (count == 1) "1 run" else "$count runs" }
                    Locale.KOREAN  { "${count}번 실행" }
                }, Tone.NEUTRAL)
                else -> binding.setSummary(translate {
                    Locale.ENGLISH { "Idle" }
                    Locale.KOREAN  { "대기 중" }
                }, Tone.MUTED)
            }
            if (isCompact)
                return
            if (lanes.isEmpty()) {
                binding.setContent(listOf(createMessage(translate {
                    Locale.ENGLISH { "Nothing ran in the last $window" }
                    Locale.KOREAN  { "최근 $window 동안 실행된 것이 없어요" }
                })))
                return
            }

            // The latest ones get the lanes there are, and stay in one order on them.
            val shown = lanes
                .sortedWith(compareByDescending(Lane::isSlow).thenByDescending { it.marks.last().startMillis })
                .take(chartRows)
                .sortedWith(compareByDescending(Lane::isSlow).thenBy(Lane::name))
            chart.show(shown, now)
            chart.contentDescription = shown.joinToString { "${it.name} ${it.marks.size}" }
            showRows(binding, chart, shown.size, createAxis(translate {
                Locale.ENGLISH { "$window ago" }
                Locale.KOREAN  { "$window 전" }
            }, nowLabel, indent = chart.nameWidth))
        }

        render()
        if (!isPreview)
            ticker(1.seconds) { render() }
    }
}

private fun recentLanes(): List<Lane> =
    if (Session.isInitComplete)
        Session.projectManager.getProjects().map(::laneOf)
    else
        emptyList()

private fun laneOf(project: Project): Lane =
    Lane(project.info.name, project.recentRuns().map { run ->
        Mark(run.startMillis, run.durationMillis, run.isSlow, if (run.isSlow && run.isRunning) runningFor(run.durationMillis) else null)
    })

/** How long a run has been going on, in whole seconds. */
internal fun runningFor(millis: Long): String =
    translate {
        Locale.ENGLISH { "${millis / 1000}s so far" }
        Locale.KOREAN  { "${millis / 1000}초째" }
    }
