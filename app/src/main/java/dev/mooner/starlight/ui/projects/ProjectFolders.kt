package dev.mooner.starlight.ui.projects

import dev.mooner.starlight.plugincore.project.Project
import dev.mooner.starlight.plugincore.utils.getStarLightDirectory
import java.io.File

/** The folder that a project named [name] gets. */
internal fun projectFolder(name: String): File =
    getStarLightDirectory().resolve("projects").resolve(name)

/**
 * Whether the folder for a project named [name] is there already, other than as the one [renamed] is in. A project
 * renamed before folders followed the name still has its old one, so a free name doesn't mean a free folder.
 */
internal fun isProjectFolderTaken(name: String, renamed: Project? = null): Boolean =
    projectFolder(name).let { it.exists() && it != renamed?.directory }
