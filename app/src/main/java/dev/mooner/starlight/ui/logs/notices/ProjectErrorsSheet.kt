package dev.mooner.starlight.ui.logs.notices

import android.content.Context
import android.text.TextUtils
import android.view.LayoutInflater
import androidx.core.view.isVisible
import dev.mooner.starlight.R
import dev.mooner.starlight.databinding.ItemProjectErrorBinding
import dev.mooner.starlight.databinding.SheetProjectErrorsBinding
import dev.mooner.starlight.diagnostics.Diagnosis
import dev.mooner.starlight.plugincore.project.Project
import dev.mooner.starlight.script.errors.ProjectError
import dev.mooner.starlight.script.errors.ProjectErrors
import dev.mooner.starlight.script.errors.shutdownError
import dev.mooner.starlight.ui.common.showSheet
import dev.mooner.starlight.ui.projects.loadProjectIcon

/** The errors from before that the sheet has room for; the logs have the rest. */
private const val MAX_EARLIER = 5

/**
 * Shows what went wrong in [project], which the [diagnosis] is about: the error that keeps it from running, or its
 * latest one, and those before it. [onRecompile] is offered for a project that doesn't run.
 */
internal fun Context.showProjectErrors(
    project: Project,
    diagnosis: Diagnosis,
    onRecompile: () -> Unit,
    onShowLogs: () -> Unit,
) {
    val errors = ProjectErrors.of(project)
    val current = project.shutdownError ?: errors.firstOrNull() ?: return
    val earlier = errors.filterNot(current::isSameAs).take(MAX_EARLIER)

    val binding = SheetProjectErrorsBinding.inflate(LayoutInflater.from(this))
    binding.current.text = current.toCode(this)
    binding.earlierLabel.isVisible = earlier.isNotEmpty()
    binding.earlier.isVisible = earlier.isNotEmpty()
    for (error in earlier)
        ItemProjectErrorBinding.inflate(LayoutInflater.from(this), binding.earlier, true).bind(error)

    showSheet {
        title = diagnosis.result.summary
        message = current.describe()
        iconLoader = { loadProjectIcon(project.info) }
        content(binding.root)
        neutral(R.string.project_errors_logs) { onShowLogs() }
        if (diagnosis.isProblem)
            negative(R.string.project_recompile) { onRecompile() }
        positive(diagnosis.diagnostic.fixLabel) { diagnosis.diagnostic.fix(this@showProjectErrors) }
    }
    diagnosis.diagnostic.see(this)
}

/** An error in a line, which a tap opens to the whole of what the log has. */
private fun ItemProjectErrorBinding.bind(error: ProjectError) {
    summary.text = error.summary
    meta.text = error.describe()
    root.setOnClickListener {
        val isOpen = summary.ellipsize == null
        summary.ellipsize = if (isOpen) TextUtils.TruncateAt.END else null
        summary.maxLines = if (isOpen) 1 else Int.MAX_VALUE
        summary.text = if (isOpen) error.summary else error.text
    }
}
