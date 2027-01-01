package dev.mooner.starlight.ui.widget

import android.widget.LinearLayout
import androidx.lifecycle.Lifecycle
import dev.mooner.starlight.R
import dev.mooner.configdsl.R as SlR
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.plugincore.widget.widget
import dev.mooner.starlight.plugincore.widget.x
import dev.mooner.starlight.stats.MessageStats
import kotlinx.coroutines.delay
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

const val WIDGET_MESSAGES = "widget_messages"

val MessageActivityWidget = widget(WIDGET_MESSAGES) {
    name {
        Locale.ENGLISH { "Message activity" }
        Locale.KOREAN  { "메시지 활동량" }
    }
    span(default = 4 x 2, min = 2 x 1, max = 8 x 6)

    content {
        val binding = panel(SlR.drawable.ic_sl_chat, R.string.widget_messages)
        val roomRows = if (span.y >= 3) (rowCapacity() - CHART_ROWS).coerceAtLeast(0) else 0
        val chart = ActivityChartView(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        fun render() {
            val counts = if (isPreview) sampleCounts() else MessageStats.recentCounts()
            val total = counts.sum()
            binding.setSummary(translate {
                Locale.ENGLISH { if (isNarrow) "$total" else "$total in last hour" }
                Locale.KOREAN  { if (isNarrow) "${total}개" else "최근 1시간 ${total}개" }
            }, Tone.NEUTRAL)
            if (isCompact)
                return
            chart.values = counts
            val rooms = MessageStats.topRooms(roomRows).map { (room, count) ->
                createRow(
                    title = room,
                    value = count.toString(),
                    tone = Tone.GOLD,
                    titleColor = SlR.color.sl_text_1,
                    fill = false,
                    mono = true,
                )
            }
            binding.setContent(listOf(chart) + rooms)
        }

        render()
        ticker(30.seconds) { render() }
        repeatWhile(Lifecycle.State.STARTED) {
            render()
            MessageStats.updates.collect {
                render()
                delay(RENDER_INTERVAL)
            }
        }
    }
}

/** What the widget shows where it is picked: an hour with a lull and two busy spells. */
private fun sampleCounts(): IntArray =
    IntArray(MessageStats.WINDOW_MINUTES) { minute -> (6 + 5 * sin(minute / 7.0) + minute * 7 % 5).toInt() }

private const val CHART_ROWS = 3
private val RENDER_INTERVAL = 500.milliseconds
