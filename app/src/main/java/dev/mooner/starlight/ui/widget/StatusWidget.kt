package dev.mooner.starlight.ui.widget

import android.view.View
import android.widget.LinearLayout
import androidx.lifecycle.Lifecycle
import dev.mooner.starlight.R
import dev.mooner.starlight.diagnostics.Diagnostic
import dev.mooner.starlight.diagnostics.DiagnosticLevel
import dev.mooner.starlight.diagnostics.DiagnosticResult
import dev.mooner.starlight.diagnostics.Diagnostics
import dev.mooner.starlight.plugincore.event.Events
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.plugincore.widget.WidgetScope
import dev.mooner.starlight.plugincore.widget.widget
import dev.mooner.starlight.plugincore.widget.x
import dev.mooner.configdsl.R as SlR

const val WIDGET_STATUS = "widget_status"

private typealias DiagnosticEntry = Pair<Diagnostic, DiagnosticResult>

val StatusWidget = widget(WIDGET_STATUS) {
    name {
        Locale.ENGLISH { "Bot status" }
        Locale.KOREAN  { "봇 상태" }
    }
    span(default = 4 x 2, min = 2 x 1, max = 8 x 4)

    content {
        val binding = panel(SlR.drawable.ic_sl_power, R.string.widget_status)
        val isDetailed = span.y >= 3
        binding.panelContent.orientation = if (isDetailed) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL

        fun render() {
            val entries = Diagnostics.checkAll(context)
            val problems = entries.filter { (_, result) -> result.level.isProblem }
            if (problems.isEmpty())
                binding.setSummary(translate {
                    Locale.ENGLISH { "All good" }
                    Locale.KOREAN  { "모두 정상" }
                }, Tone.OK)
            else
                binding.setSummary(translate {
                    Locale.ENGLISH { "${problems.size} to check" }
                    Locale.KOREAN  { "${problems.size}개 확인 필요" }
                }, Tone.GOLD)

            if (isCompact) {
                val fixable = problems.firstOrNull { (diagnostic, _) -> diagnostic.isFixable }
                binding.root.setClickAction(fixable?.let { (diagnostic, _) -> { view: View -> diagnostic.fix(view.context) } })
                return
            }
            binding.setContent(entries.map { entry ->
                if (isDetailed)
                    createDetailedItem(entry)
                else
                    createIconItem(entry, showLabel = span.x > 2)
            })
        }

        render()
        repeatWhile(Lifecycle.State.RESUMED) { render() }
        on<Events.Config.GlobalConfigUpdate> { render() }
        on<Events.Project.Create> { render() }
        on<Events.Project.InfoUpdate> { render() }
        on<Events.Project.Compile> { render() }
        on<Events.Project.Delete> { render() }
    }
}

private fun WidgetScope.createIconItem(entry: DiagnosticEntry, showLabel: Boolean): View {
    val (diagnostic, result) = entry
    val label = if (showLabel) shortTileLabel(diagnostic) else null
    return createTile(diagnostic.icon, result.level.tone, label).apply {
        contentDescription = "${diagnostic.title}: ${result.summary}"
        bindFix(this, diagnostic, result)
    }
}

private fun shortTileLabel(diagnostic: Diagnostic): String = when (diagnostic.id) {
    "package_rules" -> translate {
        Locale.ENGLISH { "Packages" }
        Locale.KOREAN  { "패키지" }
    }
    "notification_access" -> translate {
        Locale.ENGLISH { "Alerts" }
        Locale.KOREAN  { "알림" }
    }
    else -> diagnostic.title
}

private fun WidgetScope.createDetailedItem(entry: DiagnosticEntry): View {
    val (diagnostic, result) = entry
    return createRow(
        title = diagnostic.title,
        value = result.summary,
        tone = result.level.tone,
        icon = diagnostic.icon,
        pill = true,
    ).also { bindFix(it, diagnostic, result) }
}

private fun bindFix(view: View, diagnostic: Diagnostic, result: DiagnosticResult) {
    if (result.level.isProblem && diagnostic.isFixable)
        view.setTileClickAction { diagnostic.fix(it.context) }
}

private val DiagnosticLevel.tone: Tone
    get() = when (this) {
        DiagnosticLevel.OK      -> Tone.OK
        DiagnosticLevel.INFO    -> Tone.INFO
        DiagnosticLevel.WARNING -> Tone.WARN
        DiagnosticLevel.ERROR   -> Tone.ERROR
    }
