package dev.mooner.starlight.ui.widget

import androidx.lifecycle.Lifecycle
import dev.mooner.starlight.R
import dev.mooner.configdsl.R as SlR
import dev.mooner.starlight.plugincore.Session
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.plugincore.widget.widget
import dev.mooner.starlight.plugincore.widget.x
import dev.mooner.starlight.stats.ScriptWidgetEntries
import dev.mooner.starlight.stats.ScriptWidgetEntries.Entry
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

const val WIDGET_SCRIPT = "widget_script"

val ScriptWidget = widget(WIDGET_SCRIPT) {
    name {
        Locale.ENGLISH { "Script values" }
        Locale.KOREAN  { "스크립트 값" }
    }
    span(default = 4 x 2, min = 2 x 1, max = 8 x 6)

    settings {
        choice(
            id = SETTING_PROJECT,
            title = translate {
                Locale.ENGLISH { "Project" }
                Locale.KOREAN  { "표시할 프로젝트" }
            },
            options = listOf("" to translate {
                Locale.ENGLISH { "All projects" }
                Locale.KOREAN  { "모든 프로젝트" }
            }) + projectOptions(),
        )
    }

    content {
        val binding = panel(SlR.drawable.ic_sl_code, R.string.widget_script)
        val projectId = settings.string(SETTING_PROJECT).orEmpty()

        fun render() {
            val entries = (if (isPreview) sampleEntries() else ScriptWidgetEntries.all())
                .filter { projectId.isEmpty() || it.projectId.toString() == projectId }
            val latest = entries.firstOrNull()
            if (latest == null) {
                binding.setSummary("", Tone.NEUTRAL)
                if (!isCompact)
                    binding.setContent(listOf(createMessage(translate {
                        Locale.ENGLISH { "Show values with HomeWidget.set(key, label, value)" }
                        Locale.KOREAN  { "HomeWidget.set(key, label, value)로 값을 표시해 보세요" }
                    })))
                return
            }
            if (isCompact) {
                binding.setSummary("${latest.label} ${latest.value}", Tone.GOLD, pill = false)
                return
            }
            val showProject = entries.distinctBy(ScriptWidgetEntries.Entry::projectId).size > 1
            binding.setSummary(if (showProject) "" else latest.projectName, Tone.NEUTRAL)
            binding.setContent(entries.take(rowCapacity()).map { entry ->
                createRow(
                    title = if (showProject) "${entry.projectName} · ${entry.label}" else entry.label,
                    value = entry.value,
                    tone = Tone.GOLD,
                    fill = false,
                    mono = entry.value.all { it.code < 0x80 },
                )
            })
        }

        render()
        repeatWhile(Lifecycle.State.STARTED) {
            render()
            ScriptWidgetEntries.updates.collect {
                render()
                delay(RENDER_INTERVAL)
            }
        }
    }
}

/** What the widget shows where it is picked. */
private fun sampleEntries(): List<Entry> {
    val project = SampleProjects.attendance
    return listOf(
        translate {
            Locale.ENGLISH { "Checked in today" }
            Locale.KOREAN  { "오늘 출석" }
        } to "18",
        translate {
            Locale.ENGLISH { "Longest streak" }
            Locale.KOREAN  { "최장 연속 출석" }
        } to "42",
        translate {
            Locale.ENGLISH { "Rooms" }
            Locale.KOREAN  { "참여 중인 방" }
        } to "5",
    ).map { (label, value) -> Entry(project.id, project.name, key = label, label, value, updatedMillis = 0) }
}

private const val SETTING_PROJECT = "project"
private val RENDER_INTERVAL = 300.milliseconds

private fun projectOptions(): List<Pair<String, String>> {
    if (!Session.isInitComplete)
        return emptyList()
    return Session.projectManager.getProjects()
        .sortedBy { it.info.name }
        .map { it.info.id.toString() to it.info.name }
}
