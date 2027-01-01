package dev.mooner.starlight.ui.projects

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import dev.mooner.configdsl.utils.PeekType
import dev.mooner.starlight.R
import dev.mooner.starlight.plugincore.project.Project
import dev.mooner.starlight.utils.peek
import dev.mooner.starlight.utils.showConfirmDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private val createZipDocument = ActivityResultContracts.CreateDocument("application/zip")

/** Registers the same project key before the host starts, so a recreated host receives the picker result. */
internal fun ComponentActivity.registerProjectExport(project: Project): () -> Unit {
    val launcher = activityResultRegistry.register(
        "project_archive_export:${project.info.id}",
        this,
        createZipDocument,
    ) { uri ->
        if (uri != null)
            writeProjectArchive(project, uri)
    }
    return { launcher.launch("${project.info.name}.zip") }
}

/** Opens the picker from a host without a launcher registered up front. */
internal fun ComponentActivity.exportProject(project: Project) {
    lateinit var launcher: ActivityResultLauncher<String>
    launcher = activityResultRegistry.register(
        "project_archive_export_request:${UUID.randomUUID()}",
        createZipDocument,
    ) { uri ->
        // AndroidX marks the launch complete after this callback. Unregister after dispatch to remove the request key.
        ContextCompat.getMainExecutor(this).execute(launcher::unregister)
        if (uri != null)
            writeProjectArchive(project, uri)
    }
    launcher.launch("${project.info.name}.zip")
}

private fun ComponentActivity.writeProjectArchive(project: Project, uri: Uri) {
    lifecycleScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                contentResolver.openOutputStream(uri)!!.use { ProjectArchive.export(project, it) }
            }
            project.info.name
        }
            .onSuccess { name -> peek(getString(R.string.project_export_done, name), PeekType.SUCCESS) }
            .onFailure { e -> peek(getString(R.string.project_export_failed, e.message ?: e.toString()), PeekType.ERROR) }
    }
}

/** Imports the project zip at [uri] picked by the user; of a project that is here already, a copy if they want one. */
internal fun LifecycleOwner.importProject(context: Context, uri: Uri, asCopy: Boolean = false) {
    lifecycleScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)!!.use { ProjectArchive.import(it, asCopy = asCopy) }
            }
        }
            .onSuccess { project -> context.peek(context.getString(R.string.project_import_done, project.info.name), PeekType.SUCCESS) }
            .onFailure { e ->
                if (e is ProjectExistsException)
                    showConfirmDialog(
                        context = context,
                        title = context.getString(R.string.project_import_exists_title),
                        message = context.getString(R.string.project_import_exists_message, e.copyName),
                    ) { confirm -> if (confirm) importProject(context, uri, asCopy = true) }
                else
                    context.peek(context.getString(R.string.project_import_failed, e.message ?: e.toString()), PeekType.ERROR)
            }
    }
}
