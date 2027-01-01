package dev.mooner.starlight.ui.projects.info

import android.content.Context
import dev.mooner.starlight.R
import dev.mooner.starlight.plugincore.project.Project
import dev.mooner.starlight.ui.projects.registerProjectExport
import dev.mooner.starlight.utils.startConfigActivity

fun Context.startProjectInfoActivity(
    project: Project
) {
    startConfigActivity(
        title = getString(R.string.project_info),
        subTitle = project.info.name,
        structBlock = {
            val exportProject = registerProjectExport(project)
            getProjectInfoItems(project) { exportProject() }
        }
    )
}