package dev.mooner.starlight.ui.agent

import androidx.lifecycle.Lifecycle
import dev.mooner.starlight.R
import dev.mooner.starlight.agent.AgentHub
import dev.mooner.starlight.agent.model.RunState
import dev.mooner.starlight.agent.runtime.AgentNotifier
import dev.mooner.starlight.agent.runtime.LiveRun
import dev.mooner.starlight.agent.store.ConversationSummary
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.plugincore.widget.widget
import dev.mooner.starlight.plugincore.widget.x
import dev.mooner.starlight.ui.widget.Tone
import dev.mooner.starlight.ui.widget.createRow
import dev.mooner.starlight.ui.widget.isCompact
import dev.mooner.starlight.ui.widget.panel
import dev.mooner.starlight.ui.widget.rowCapacity
import dev.mooner.starlight.ui.widget.setClickAction
import dev.mooner.starlight.ui.widget.setContent
import dev.mooner.starlight.ui.widget.setSummary
import dev.mooner.starlight.ui.widget.setTileClickAction
import dev.mooner.configdsl.R as SlR
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

const val WIDGET_AGENT = "widget_agent"

/** The AI agent on the home screen: what it is doing, and a way to ask it something. */
val AgentWidget = widget(WIDGET_AGENT) {
    name {
        Locale.ENGLISH { "AI agent" }
        Locale.KOREAN  { "AI 에이전트" }
    }
    span(default = 4 x 2, min = 2 x 1, max = 8 x 4)

    content {
        val binding = panel(SlR.drawable.ic_sl_sparkle, R.string.agent_widget)

        fun render(summaries: List<ConversationSummary>, live: Map<String, LiveRun>) {
            val running = summaries.filter { it.id in live }
            if (running.isNotEmpty())
                binding.setSummary(context.getString(R.string.agent_widget_running, running.size), Tone.INFO)
            else
                binding.setSummary(context.getString(R.string.agent_widget_idle), Tone.GOLD, pill = false)
            val target = running.firstOrNull()?.id
            binding.root.setClickAction { view -> view.context.startActivity(AgentChatActivity.intent(view.context, target)) }
            if (isCompact)
                return
            val shown = (running + summaries.filter { it.id !in live }).take(rowCapacity())
            binding.setContent(shown.map { item ->
                val run = live[item.id]
                createRow(
                    title = item.title,
                    value = run?.let { AgentNotifier.phaseText(context, it) } ?: AgentUi.relativeTime(context, item.updatedAt),
                    tone = if (run != null) Tone.INFO else Tone.MUTED,
                    titleColor = SlR.color.sl_text_1,
                    fill = false,
                    pill = run != null,
                ).apply {
                    setTileClickAction { view -> view.context.startActivity(AgentChatActivity.intent(view.context, item.id)) }
                }
            })
        }

        if (isPreview) {
            val samples = sampleConversations()
            render(samples, live = samples.take(1).associate { it.id to LiveRun(it.id, LiveRun.Phase.WRITING) })
            return@content
        }

        val hub = AgentHub.get(context)
        repeatWhile(Lifecycle.State.STARTED) {
            val phases = hub.runtime.live
                .map { runs -> runs.mapValues { (_, run) -> run.copy(text = "", thinking = "") } }
                .distinctUntilChanged()
            combine(hub.store.summaries, phases) { summaries, live -> summaries to live }
                .collect { (summaries, live) -> render(summaries, live) }
        }
    }
}

/** What the widget shows where it is picked. */
private fun sampleConversations(): List<ConversationSummary> {
    val now = System.currentTimeMillis()
    return listOf(
        translate {
            Locale.ENGLISH { "Make a bot that tells the weather" }
            Locale.KOREAN  { "날씨 알려 주는 봇 만들기" }
        },
        translate {
            Locale.ENGLISH { "Add streaks to the attendance bot" }
            Locale.KOREAN  { "출석봇에 연속 출석 추가" }
        },
        translate {
            Locale.ENGLISH { "Why does the translator fail?" }
            Locale.KOREAN  { "번역봇 오류 원인 찾기" }
        },
    ).mapIndexed { index, title ->
        ConversationSummary(id = "sample_$index", title, updatedAt = now - index * 50 * 60_000L, state = RunState.IDLE)
    }
}
