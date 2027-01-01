package dev.mooner.starlight.ui.widget

import android.view.View
import android.widget.LinearLayout
import androidx.lifecycle.Lifecycle
import dev.mooner.starlight.R
import dev.mooner.starlight.diagnostics.Diagnosis
import dev.mooner.starlight.diagnostics.Diagnostic
import dev.mooner.starlight.diagnostics.DiagnosticLevel
import dev.mooner.starlight.diagnostics.Diagnostics
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.plugincore.widget.WidgetScope
import dev.mooner.starlight.plugincore.widget.widget
import dev.mooner.starlight.plugincore.widget.x
import dev.mooner.configdsl.R as SlR

const val WIDGET_STATUS = "widget_status"

/** The tiles that a row of them always has room for. */
private const val MIN_TILES = 4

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

        fun render(state: List<Diagnosis>) {
            val problems = state.filter(Diagnosis::isProblem)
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
            // The problems come first, so that they are the ones there is room for.
            val shown = state.filterNot(Diagnosis::isNews).sortedByDescending(Diagnosis::isProblem)
            binding.setContent(
                if (isDetailed)
                    shown.take(rowCapacity()).map { createDetailedItem(it) }
                else
                    shown.take(maxOf(span.x, MIN_TILES)).map { createIconItem(it, showLabel = span.x > 2) })
        }

        repeatWhile(Lifecycle.State.STARTED) { Diagnostics.state.collect(::render) }
    }
}

private fun WidgetScope.createIconItem(diagnosis: Diagnosis, showLabel: Boolean): View {
    val (diagnostic, result) = diagnosis
    val label = if (showLabel) shortTileLabel(diagnostic) else null
    return createTile(diagnostic.icon, result.level.tone, label).apply {
        contentDescription = "${diagnostic.title}: ${result.summary}"
        bindFix(this, diagnosis)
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

/** A problem says what is wrong and what a tap does about it; anything else how it is. */
private fun WidgetScope.createDetailedItem(diagnosis: Diagnosis): View {
    val (diagnostic, result) = diagnosis
    val hasFix = diagnosis.isProblem && diagnostic.isFixable
    return createRow(
        title = if (diagnosis.isProblem) result.summary else diagnostic.title,
        value = if (hasFix) context.getString(diagnostic.fixLabel) else result.summary,
        tone = result.level.tone,
        icon = diagnostic.icon,
        pill = true,
    ).also { bindFix(it, diagnosis) }
}

private fun bindFix(view: View, diagnosis: Diagnosis) {
    if (diagnosis.isProblem && diagnosis.diagnostic.isFixable)
        view.setTileClickAction { diagnosis.diagnostic.fix(it.context) }
}

private val DiagnosticLevel.tone: Tone
    get() = when (this) {
        DiagnosticLevel.OK      -> Tone.OK
        DiagnosticLevel.INFO,
        DiagnosticLevel.NEWS    -> Tone.INFO
        DiagnosticLevel.WARNING -> Tone.WARN
        DiagnosticLevel.ERROR   -> Tone.ERROR
    }
