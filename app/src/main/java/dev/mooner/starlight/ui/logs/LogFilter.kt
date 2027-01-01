/*
 * LogFilter.kt created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.ui.logs

import androidx.annotation.ColorRes
import dev.mooner.starlight.plugincore.logger.LogData
import dev.mooner.starlight.plugincore.logger.LogType
import dev.mooner.starlight.plugincore.project.ProjectID
import java.util.regex.Pattern
import dev.mooner.configdsl.R as SlR

/** The ink of a level in the Logs tab: its tag in a card, its bar in a line of text, the dot of its filter chip. */
@ColorRes
internal fun LogType.colorRes(): Int = when (this) {
    LogType.INFO     -> SlR.color.sl_log_info
    LogType.DEBUG    -> SlR.color.sl_log_debug
    LogType.WARN     -> SlR.color.sl_log_warn
    LogType.ERROR    -> SlR.color.sl_log_error
    LogType.CRITICAL -> SlR.color.sl_danger
    LogType.VERBOSE  -> SlR.color.sl_log_verbose
}

/**
 * Which logs the Logs tab shows: the ones of [types], with a tag that has one of [tags] in it, whose message has
 * a match of [message] in it, and which the project of [projectId] logged. A condition left empty lets every log
 * through.
 *
 * A word typed finds the logs it is in, whatever their case. Tags used to be taken only when equal to one typed,
 * and messages only when the pattern covered them from their first character to their last, so that typing
 * `error` showed nothing.
 */
internal class LogFilter(
    val types: List<LogType> = emptyList(),
    val tags: List<String> = emptyList(),
    val message: Pattern? = null,
    val projectId: ProjectID? = null,
) {

    /** How many of the three conditions that the user sets in the filter are set. */
    val conditions: Int
        get() = listOf(types.isNotEmpty(), tags.isNotEmpty(), message != null).count { it }

    val isActive: Boolean
        get() = conditions > 0 || projectId != null

    fun matches(log: LogData): Boolean =
        (projectId == null || log.projectId == projectId) && matches(log.type, log.tag, log.message)

    fun matches(type: LogType, tag: String?, text: String): Boolean =
        (types.isEmpty() || type in types) &&
            (tags.isEmpty() || tags.any { tag.orEmpty().contains(it, ignoreCase = true) }) &&
            (message == null || message.matcher(text).find())

    companion object {

        /**
         * The pattern for what the user typed as the message condition; throws
         * [java.util.regex.PatternSyntaxException] for one that isn't a regular expression.
         */
        fun messagePattern(text: String): Pattern =
            Pattern.compile(text, Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE)
    }
}
