package dev.mooner.starlight.diagnostics

import android.content.Context
import dev.mooner.starlight.R
import dev.mooner.starlight.plugincore.project.Project
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.script.errors.ProjectError
import dev.mooner.starlight.script.errors.ProjectErrors
import dev.mooner.starlight.script.errors.shutdownError
import dev.mooner.configdsl.R as SlR

/** What there is to ask of [project]: why it doesn't run, or what went wrong while it does. */
internal fun projectDiagnostic(project: Project, context: Context): Diagnostic? {
    project.shutdownError?.let { return shutdownDiagnostic(project, it) }
    if (!project.info.isEnabled || !project.isCompiled)
        return null
    return ProjectErrors.unseen(context, project)
        .takeIf(List<ProjectError>::isNotEmpty)
        ?.let { errorsDiagnostic(project, it) }
}

/** Asked of a project that an [error] keeps from running. */
private fun shutdownDiagnostic(project: Project, error: ProjectError): Diagnostic =
    diagnostic("project_shutdown/${project.info.id}") {
        title(project.info.name)
        icon = SlR.drawable.ic_sl_warning
        this.project = project
        isAlerting = true
        check {
            error {
                Locale.ENGLISH { "${project.info.name} was turned off" }
                Locale.KOREAN  { "${project.info.name} 프로젝트가 꺼졌어요" }
            } detail (error.placeName ?: error.summary) since error.millis
        }
        fix(R.string.diagnostic_fix_error, error::open)
    }

/** Asked of a project that runs on after [errors], the latest first, which the user hasn't seen. */
private fun errorsDiagnostic(project: Project, errors: List<ProjectError>): Diagnostic =
    diagnostic("project_errors/${project.info.id}") {
        val latest = errors.first()
        val times = errors.sumOf(ProjectError::count)
        val where = latest.placeName ?: latest.summary
        title(project.info.name)
        icon = SlR.drawable.ic_sl_warning
        this.project = project
        check {
            news {
                Locale.ENGLISH { "${project.info.name} ran into an error" }
                Locale.KOREAN  { "${project.info.name}에서 오류가 났어요" }
            } detail {
                Locale.ENGLISH { if (times > 1) "$times times · $where" else where }
                Locale.KOREAN  { if (times > 1) "${times}번 · $where" else where }
            } since latest.millis
        }
        fix(R.string.diagnostic_fix_error, latest::open)
        seen { ProjectErrors.see(project) }
    }
