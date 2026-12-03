package dev.mooner.starlight.ui.projects

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import dev.mooner.configdsl.utils.PeekType
import dev.mooner.starlight.R
import dev.mooner.starlight.plugincore.Session.projectManager
import dev.mooner.starlight.plugincore.project.Project
import dev.mooner.starlight.utils.peek
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class ProjectExporter(private val activity: ComponentActivity) {
    var selectedProjectId: String? = null

    private val launcher = activity.registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val projectId = selectedProjectId
        selectedProjectId = null
        if (uri == null)
            return@registerForActivityResult
        activity.lifecycleScope.launch {
            runCatching {
                val project = requireNotNull(projectManager.getProjectById(requireNotNull(projectId)))
                withContext(Dispatchers.IO) {
                    activity.contentResolver.openOutputStream(uri)!!.use { ProjectArchive.export(project, it) }
                }
                project.info.name
            }
                .onSuccess { name -> activity.peek(activity.getString(R.string.project_export_done, name), PeekType.SUCCESS) }
                .onFailure { e -> activity.peek(activity.getString(R.string.project_export_failed, e.message ?: e.toString()), PeekType.ERROR) }
        }
    }

    fun export(project: Project) {
        selectedProjectId = project.info.id.toString()
        launcher.launch("${project.info.name}.zip")
    }
}

/** Imports the project zip at [uri] picked by the user. */
internal fun LifecycleOwner.importProject(context: Context, uri: Uri) {
    lifecycleScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)!!.use { ProjectArchive.import(it) }
            }
        }
            .onSuccess { project -> context.peek(context.getString(R.string.project_import_done, project.info.name), PeekType.SUCCESS) }
            .onFailure { e -> context.peek(context.getString(R.string.project_import_failed, e.message ?: e.toString()), PeekType.ERROR) }
    }
}
