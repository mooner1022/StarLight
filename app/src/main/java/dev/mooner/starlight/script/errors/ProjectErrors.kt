package dev.mooner.starlight.script.errors

import android.content.Context
import dev.mooner.starlight.CA_SEEN_ERRORS
import dev.mooner.starlight.languages.ScriptErrors
import dev.mooner.starlight.plugincore.Session
import dev.mooner.starlight.plugincore.config.GlobalConfig
import dev.mooner.starlight.plugincore.event.EventHandler
import dev.mooner.starlight.plugincore.event.Events
import dev.mooner.starlight.plugincore.event.on
import dev.mooner.starlight.plugincore.logger.LogData
import dev.mooner.starlight.plugincore.logger.LogType
import dev.mooner.starlight.plugincore.project.Project
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.ui.editor.DefaultEditorActivity
import dev.mooner.starlight.utils.updatedMillis

/** Something that went wrong in [project], as a log tells it in [text]: once, or [count] times and last at [millis]. */
internal class ProjectError(
    val project: Project,
    val text: String,
    val millis: Long,
    val count: Int = 1,
) {
    constructor(project: Project, log: LogData, count: Int = 1): this(project, log.message, log.millis, count)

    /** What went wrong, in a line. */
    val summary: String = ScriptErrors.headline(text)

    val place: ScriptErrors.Location? = ScriptErrors.locate(text, project.info.name, project.directory)

    /** The [place] to read: the file and the line. */
    val placeName: String?
        get() = place?.let { place ->
            // Rhino calls the main script by the project's name.
            val file = place.source?.takeUnless { it == project.info.name } ?: project.info.mainScript
            translate {
                Locale.ENGLISH { "$file line ${place.line}" }
                Locale.KOREAN  { "$file ${place.line}행" }
            }
        }

    fun isSameAs(other: ProjectError): Boolean =
        summary == other.summary && place == other.place

    /** The line of the script it went wrong at, as the file has it now. */
    fun readSource(): String? {
        val place = place ?: return null
        val file = ScriptErrors.fileOf(place, project.directory) ?: project.directory.resolve(project.info.mainScript)
        return runCatching { file.useLines { it.elementAtOrNull(place.line - 1) } }.getOrNull()
            ?.trim()
            ?.ifEmpty { null }
    }

    /** Opens the editor where it went wrong. */
    fun open(context: Context) =
        DefaultEditorActivity.open(context, project, place)
}

/** The errors of the projects: each project's log has them, and here is how they are read and which the user has seen. */
internal object ProjectErrors {

    /** From now on, a project that compiles replaces its version, and what went wrong in that one is over with it. */
    fun start() {
        EventHandler.on<Events.Project.Compile> { see(project) }
    }

    /** What went wrong in a project, if that is what [log] tells. */
    fun of(log: LogData): ProjectError? {
        if (!log.isError && log.type != LogType.WARN)
            return null
        val project = log.projectId?.let { Session.projectManager.getProjectById(it.toString()) }
        return project?.let { ProjectError(it, log) }
    }

    /** What went wrong in [project] after [millis], the latest first and the same error once. */
    fun of(project: Project, after: Long = 0): List<ProjectError> {
        val logs = project.logger.logs.let { logs -> synchronized(logs) { logs.toList() } }
        return logs
            .filter { it.isError && it.millis > after }
            .map { ProjectError(project, it) }
            .groupBy { it.summary to it.place }
            .map { (_, same) -> same.last().run { ProjectError(project, text, millis, count = same.size) } }
            .sortedByDescending(ProjectError::millis)
    }

    /** The errors the user hasn't seen. Those from before the app was updated aren't told of: they may be gone with it. */
    fun unseen(context: Context, project: Project): List<ProjectError> =
        of(project, after = maxOf(seenMillis(project), context.updatedMillis))

    /** The user has seen what went wrong in [project] until now, or replaced the version it went wrong in. */
    fun see(project: Project) {
        if (of(project, after = seenMillis(project)).isEmpty())
            return
        GlobalConfig.edit {
            category(CA_SEEN_ERRORS)[project.info.id.toString()] = System.currentTimeMillis()
        }
    }

    private fun seenMillis(project: Project): Long =
        GlobalConfig.category(CA_SEEN_ERRORS).getLong(project.info.id.toString(), 0)
}

/** The error that keeps the project from running, if one does. */
internal val Project.shutdownError: ProjectError?
    get() = info.shutdown?.let { ProjectError(this, it.error, it.millis) }

internal val LogData.isError: Boolean
    get() = type == LogType.ERROR || type == LogType.CRITICAL
