package dev.mooner.starlight.ui.projects

import dev.mooner.starlight.api.ApiLevels
import dev.mooner.starlight.plugincore.Session
import dev.mooner.starlight.plugincore.Session.projectManager
import dev.mooner.starlight.plugincore.project.Project
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.plugincore.utils.getStarLightDirectory
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** A project that can't be imported as it is, as one like it is here; [copyName] is free for a copy of it. */
internal class ProjectExistsException(val copyName: String): IllegalArgumentException("The project is already here")

/**
 * Moves projects in and out of StarLight as zip files through the system file picker. Google Play
 * builds keep projects in the app-specific folder, which other apps can't open, so this is how users
 * back them up or bring them in.
 */
internal object ProjectArchive {

    private const val INFO_FILE_NAME = "project.json"
    private const val KEY_ENABLED = "isEnabled"
    private const val KEY_SHUTDOWN = "shutdown"
    private const val KEY_NAME = "name"
    private const val KEY_ID = "id"
    private val SKIPPED_FILES = setOf("logs.json")
    /** The debug room's chats and the files bots sent there, which can be large and are only for testing. */
    private val SKIPPED_DIRS = setOf("debugroom")

    /** Writes the project's folder, without its logs and debug room, to [output] as a zip. */
    fun export(project: Project, output: OutputStream) =
        export(project.directory, output)

    internal fun export(root: File, output: OutputStream) {
        ZipOutputStream(output.buffered()).use { zip ->
            root.walkTopDown()
                .onEnter { dir -> dir == root || dir.relativeTo(root).invariantSeparatorsPath !in SKIPPED_DIRS }
                .filter { it.isFile && it.relativeTo(root).invariantSeparatorsPath !in SKIPPED_FILES }
                .forEach { file ->
                    zip.putNextEntry(ZipEntry(file.relativeTo(root).invariantSeparatorsPath))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
        }
    }

    /**
     * Unpacks a zip made by [export], with its files at the root or in one folder, as a new project
     * and loads it. One whose name or id is taken comes in [asCopy], with a name and an id of its own, or is refused
     * with a [ProjectExistsException].
     *
     * The project comes in turned off, however it was exported: one that was on would be compiled and answer real
     * chats the moment it is imported, which the user didn't ask for. [keepEnabled] leaves it as it was, for putting
     * back a project that was here.
     */
    fun import(input: InputStream, keepEnabled: Boolean = false, asCopy: Boolean = false): Project {
        val baseDir = getStarLightDirectory()
        val staging = baseDir.resolve(".project-import").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            unzip(input, staging)
            val root = staging.takeIf { it.resolve(INFO_FILE_NAME).isFile }
                ?: staging.listFiles()?.singleOrNull { it.isDirectory && it.resolve(INFO_FILE_NAME).isFile }
                ?: throw IllegalArgumentException(translate {
                    Locale.ENGLISH { "It has no $INFO_FILE_NAME" }
                    Locale.KOREAN  { "$INFO_FILE_NAME 파일이 없어요" }
                })

            val infoFile = root.resolve(INFO_FILE_NAME)
            if (!keepEnabled)
                turnOff(infoFile)
            val info = Session.projectLoader.readProjectInfo(root)
            require(info.name.isNotBlank() && info.name != "." && info.name != ".." && info.name.none { it == '/' || it == '\\' }) {
                translate {
                    Locale.ENGLISH { "Invalid project name: ${info.name}" }
                    Locale.KOREAN  { "올바르지 않은 프로젝트 이름이에요: ${info.name}" }
                }
            }
            val name = freeName(info.name)
            if (name != info.name || projectManager.getProjectById(info.id.toString()) != null) {
                if (!asCopy)
                    throw ProjectExistsException(name)
                makeCopy(infoFile, name)
            }

            val target = projectFolder(name)
            try {
                if (!root.renameTo(target)) {
                    root.copyRecursively(target)
                }
                // One exported before levels gets them as the projects here did.
                return Session.projectLoader.loadProject(target).also(ApiLevels::migrate)
            } catch (e: Throwable) {
                // Left in place, the folder would load on the next start although the import failed.
                target.deleteRecursively()
                throw e
            }
        } finally {
            staging.deleteRecursively()
        }
    }

    /** [name], or the first of `name-2`, `name-3` and so on that no project and no folder has. */
    private fun freeName(name: String): String =
        (sequenceOf(name) + generateSequence(2, Int::inc).map { "$name-$it" })
            .first { projectManager.getProjectByName(it, ignoreCase = true) == null && !isProjectFolderTaken(it) }

    /** Sets the project in [infoFile] to off, and not because of an error it had where it was exported. */
    internal fun turnOff(infoFile: File) =
        editInfo(infoFile, KEY_ENABLED to JsonPrimitive(false), KEY_SHUTDOWN to null)

    /** Makes the project in [infoFile] another one than the one it was exported from, named [name]. */
    internal fun makeCopy(infoFile: File, name: String) =
        editInfo(infoFile, KEY_NAME to JsonPrimitive(name), KEY_ID to JsonPrimitive(UUID.randomUUID().toString()))

    /** Changes only the keys of [changes], taking out those set to `null`: the rest stays as it was exported. */
    private fun editInfo(infoFile: File, vararg changes: Pair<String, JsonPrimitive?>) {
        val info = Json.parseToJsonElement(infoFile.readText()).jsonObject
        val edited = JsonObject((info + changes).mapNotNull { (key, value) -> value?.let { key to it } }.toMap())
        if (edited != info)
            infoFile.writeText(edited.toString())
    }

    private fun unzip(input: InputStream, dir: File) {
        val rootPath = dir.canonicalPath + File.separator
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val target = dir.resolve(entry.name).canonicalFile
                require(target.path.startsWith(rootPath)) { "Invalid entry: ${entry.name}" }
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { zip.copyTo(it) }
                }
            }
        }
    }
}
