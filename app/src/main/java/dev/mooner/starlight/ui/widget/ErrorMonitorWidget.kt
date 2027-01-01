package dev.mooner.starlight.ui.widget

import androidx.lifecycle.Lifecycle
import dev.mooner.starlight.R
import dev.mooner.configdsl.R as SlR
import dev.mooner.starlight.languages.ScriptErrors
import dev.mooner.starlight.plugincore.Session
import dev.mooner.starlight.plugincore.logger.LogData
import dev.mooner.starlight.plugincore.logger.LogType
import dev.mooner.starlight.plugincore.project.Project
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.plugincore.utils.TimeUtils
import dev.mooner.starlight.plugincore.widget.widget
import dev.mooner.starlight.plugincore.widget.x
import dev.mooner.starlight.stats.LogStats
import dev.mooner.starlight.ui.editor.DefaultEditorActivity
import dev.mooner.starlight.utils.showLogsDialog
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

const val WIDGET_ERRORS = "widget_errors"

val ErrorMonitorWidget = widget(WIDGET_ERRORS) {
    name {
        Locale.ENGLISH { "Error monitor" }
        Locale.KOREAN  { "오류 모니터" }
    }
    span(default = 4 x 2, min = 2 x 1, max = 8 x 6)

    settings {
        toggle(
            id = SETTING_INCLUDE_WARNINGS,
            title = translate {
                Locale.ENGLISH { "Show warnings in the list" }
                Locale.KOREAN  { "목록에 경고도 표시" }
            },
        )
    }

    content {
        val binding = panel(SlR.drawable.ic_sl_warning, R.string.widget_errors)
        val includeWarnings = settings.boolean(SETTING_INCLUDE_WARNINGS)
        binding.root.setClickAction { it.context.showLogsDialog() }

        fun render() {
            val errors = LogStats.errorCount
            val warnings = LogStats.warningCount
            val tone = when {
                errors > 0   -> Tone.ERROR
                warnings > 0 -> Tone.WARN
                else         -> Tone.OK
            }
            binding.setSummary(translate {
                Locale.ENGLISH { "Errors $errors · Warnings $warnings" }
                Locale.KOREAN  { "오류 $errors · 경고 $warnings" }
            }, tone)
            if (isCompact)
                return

            val recent = latestProjectErrors(includeWarnings).take(rowCapacity())
            if (recent.isEmpty()) {
                binding.setContent(listOf(createMessage(translate {
                    Locale.ENGLISH { "No project errors yet" }
                    Locale.KOREAN  { "아직 프로젝트 오류가 없어요" }
                })))
                return
            }
            binding.setContent(recent.map { (project, log) ->
                createRow(
                    title = "${project.info.name}: ${log.message.lineSequence().first()}",
                    value = TimeUtils.formatMillis(log.millis, "HH:mm"),
                    tone = Tone.MUTED,
                    icon = SlR.drawable.ic_sl_warning,
                    iconTint = if (log.isError) Tone.ERROR.ink else Tone.WARN.ink,
                    titleColor = SlR.color.sl_text_1,
                    fill = false,
                    mono = true,
                ).apply {
                    setTileClickAction {
                        val place = ScriptErrors.locate(log.message, project.info.name, project.directory)
                        DefaultEditorActivity.open(it.context, project, place)
                    }
                }
            })
        }

        render()
        repeatWhile(Lifecycle.State.STARTED) {
            render()
            LogStats.updates.collect {
                render()
                delay(RENDER_INTERVAL)
            }
        }
    }
}

private fun latestProjectErrors(includeWarnings: Boolean): List<Pair<Project, LogData>> {
    if (!Session.isInitComplete)
        return emptyList()
    return Session.projectManager.getProjects()
        .mapNotNull { project ->
            val logs = project.logger.logs
            synchronized(logs) {
                logs.lastOrNull { log ->
                    (log.isError || (includeWarnings && log.type == LogType.WARN)) && log.millis >= LogStats.startedMillis
                }
            }
                ?.let { project to it }
        }
        .sortedByDescending { (_, log) -> log.millis }
}

private val LogData.isError: Boolean
    get() = type == LogType.ERROR || type == LogType.CRITICAL

private const val SETTING_INCLUDE_WARNINGS = "include_warnings"
private val RENDER_INTERVAL = 500.milliseconds
