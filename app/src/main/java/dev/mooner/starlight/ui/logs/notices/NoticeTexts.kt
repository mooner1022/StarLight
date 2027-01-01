package dev.mooner.starlight.ui.logs.notices

import android.content.Context
import android.text.SpannableStringBuilder
import android.text.format.DateUtils
import androidx.core.text.color
import dev.mooner.starlight.diagnostics.DiagnosticResult
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.plugincore.utils.TimeUtils
import dev.mooner.starlight.script.errors.ProjectError
import dev.mooner.configdsl.R as SlR

/** When it happened and what it leads to, in a line. The day is worked out as it is shown, so it is never yesterday's. */
internal fun DiagnosticResult.describe(): String =
    listOfNotNull(millis?.let(::formatMoment), detail).joinToString(" · ")

/** When the error last happened, where, and how often. */
internal fun ProjectError.describe(): String =
    listOfNotNull(
        formatMoment(millis),
        placeName,
        translate {
            Locale.ENGLISH { "$count times" }
            Locale.KOREAN  { "${count}번" }
        }.takeIf { count > 1 },
    ).joinToString(" · ")

/** The error with the line of the script it is in, the way an editor shows it. */
internal fun ProjectError.toCode(context: Context): CharSequence =
    SpannableStringBuilder().apply {
        val name = summary.substringBefore(": ", missingDelimiterValue = "")
        color(context.getColor(SlR.color.sl_danger)) { append(name) }
        append(summary.removePrefix(name))
        val source = readSource() ?: return@apply
        color(context.getColor(SlR.color.sl_text_2)) { append("\n${place?.line}  $source") }
    }

private fun formatMoment(millis: Long): String {
    val time = TimeUtils.formatMillis(millis, "HH:mm")
    return when {
        DateUtils.isToday(millis) -> translate {
            Locale.ENGLISH { "Today $time" }
            Locale.KOREAN  { "오늘 $time" }
        }
        DateUtils.isToday(millis + DateUtils.DAY_IN_MILLIS) -> translate {
            Locale.ENGLISH { "Yesterday $time" }
            Locale.KOREAN  { "어제 $time" }
        }
        else -> TimeUtils.formatMillis(millis, "MM/dd HH:mm")
    }
}
