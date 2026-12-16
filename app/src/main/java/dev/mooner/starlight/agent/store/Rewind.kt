package dev.mooner.starlight.agent.store

import dev.mooner.starlight.agent.store.CheckpointStore.Kind
import java.io.File

/** Puts back what [CheckpointStore.changes] lists; [Projects] does what involves StarLight's project list. */
object Rewind {

    interface Projects {
        /** The folder of the project [name], or null if there is no such project. */
        fun directory(name: String): File?
        fun remove(name: String)
        /** Loads the project saved in the zip [archive]. */
        fun restore(archive: File)
        fun setEvents(name: String, allowedEventIds: List<String>)
        /** Sets the icon of the project [name] and its color, as `project.json` holds them. */
        fun setLook(name: String, icon: String?, color: String?)
        /** The events, switch and icon of the project [name] as they are now, or null if there is no such project. */
        fun info(name: String): CheckpointStore.SavedInfo?
    }

    class Result(
        /** What was put back, such as "hello-bot/main.js". */
        val restored: List<String>,
        /** What couldn't be, with why. */
        val failed: List<String>,
        /** Projects whose files or settings were put back, to compile again. */
        val touched: Set<String>,
        /** Each project's switch as it was, to set once it is compiled again. */
        val enabled: Map<String, Boolean>,
        /** The [CheckpointStore.Entry.key]s of what couldn't be put back, which stays to be tried again. */
        val failedKeys: Set<String> = emptySet(),
    )

    /**
     * Records, with [recorder], how each thing [changes] would put back is now, so that putting them back can be
     * undone. A rewind writes the files as they were over whatever they hold, the user's own edits since then
     * included, and removes a project the agent created with all that was added to it: this is the way back.
     * [archive] writes a project's folder as the zip [Projects.restore] reads.
     */
    fun keepPresent(
        changes: List<CheckpointStore.Change>,
        projects: Projects,
        recorder: CheckpointStore.Recorder,
        archive: (directory: File, output: java.io.OutputStream) -> Unit,
    ) {
        // Whole projects first, as apply() handles them first: one kept whole needs none of its files kept.
        val whole = hashSetOf<String>()
        for (change in changes.filter { it.entry.kind == Kind.PROJECT && !it.entry.skipped }) {
            val name = change.entry.project
            val directory = projects.directory(name)
            if (directory == null) {
                recorder.project(name)
            } else {
                val bytes = directory.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                recorder.project(name, bytes) { output -> archive(directory, output) }
            }
            whole += name
        }
        for (change in changes.filter { it.entry.kind != Kind.PROJECT && !it.entry.skipped }) {
            val entry = change.entry
            if (entry.project in whole)
                continue
            val directory = projects.directory(entry.project) ?: continue
            when (entry.kind) {
                Kind.FILE    -> entry.path?.let { recorder.file(entry.project, directory, it) }
                Kind.INFO    -> projects.info(entry.project)?.let { recorder.info(entry.project, it) }
                Kind.PROJECT -> {}
            }
        }
    }

    fun apply(changes: List<CheckpointStore.Change>, projects: Projects): Result {
        val restored = mutableListOf<String>()
        val failed = mutableListOf<String>()
        val touched = linkedSetOf<String>()
        val enabled = linkedMapOf<String, Boolean>()
        val failedKeys = linkedSetOf<String>()
        /** Projects that didn't exist before; their files go with them. */
        val removed = hashSetOf<String>()

        // Projects first, since the files below may be put back into one.
        for (change in changes.filter { it.entry.kind == Kind.PROJECT }) {
            val name = change.entry.project
            val archive = change.blobFile
            runCatching {
                check(!change.entry.skipped) { "it was too large to keep a copy" }
                if (projects.directory(name) != null)
                    projects.remove(name)
                if (archive == null) {
                    removed += name
                } else {
                    projects.restore(archive)
                    touched += name
                }
                restored += describe(change.entry)
            }.onFailure {
                failed += "${describe(change.entry)}: ${it.message}"
                failedKeys += change.entry.key
            }
        }
        for (change in changes.filter { it.entry.kind == Kind.FILE }) {
            val entry = change.entry
            if (entry.project in removed)
                continue
            runCatching {
                check(!entry.skipped) { "it was too large to keep a copy" }
                val dir = projects.directory(entry.project) ?: error("the project isn't there")
                val target = File(dir, entry.path ?: error("no path")).canonicalFile
                require(target.path.startsWith(dir.canonicalPath + File.separator)) { "it is outside the project" }
                val copy = change.blobFile
                if (copy != null) {
                    target.parentFile?.mkdirs()
                    copy.copyTo(target, overwrite = true)
                } else if (target.exists() && !target.delete()) {
                    error("it couldn't be deleted")
                }
                touched += entry.project
                restored += describe(entry)
            }.onFailure {
                failed += "${describe(entry)}: ${it.message}"
                failedKeys += entry.key
            }
        }
        for (change in changes.filter { it.entry.kind == Kind.INFO }) {
            val entry = change.entry
            val info = entry.info ?: continue
            if (entry.project in removed || projects.directory(entry.project) == null)
                continue
            runCatching {
                projects.setEvents(entry.project, info.allowedEventIds)
                info.look?.let { projects.setLook(entry.project, it.icon, it.color) }
                enabled[entry.project] = info.isEnabled
                touched += entry.project
                restored += describe(entry)
            }.onFailure {
                failed += "${describe(entry)}: ${it.message}"
                failedKeys += entry.key
            }
        }
        return Result(restored, failed, touched, enabled, failedKeys)
    }

    /** One line for a change, for the user and for the agent. */
    fun describe(entry: CheckpointStore.Entry): String = when (entry.kind) {
        Kind.FILE    -> "${entry.project}/${entry.path}"
        Kind.PROJECT -> "${entry.project} (project)"
        Kind.INFO    -> "${entry.project} (events, switch and icon)"
    }
}
