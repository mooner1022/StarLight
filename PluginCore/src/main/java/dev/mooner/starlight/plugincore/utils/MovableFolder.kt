package dev.mooner.starlight.plugincore.utils

import java.io.File
import java.io.IOException
import java.nio.file.Files

/**
 * A folder that may be moved or deleted while its files are being written elsewhere. A write in [write] is never cut in
 * two by that, and never brings the old folder back, as an [android.util.AtomicFile] does that makes the folders it needs.
 */
internal class MovableFolder(directory: File) {

    /** Where the folder is now. */
    @Volatile
    var directory: File = directory
        private set

    private var isDeleted = false

    /** Runs [block] with the folder, which stays where it is meanwhile. */
    fun <T> read(block: (directory: File) -> T): T =
        synchronized(this) { block(directory) }

    /** [read], but not for a folder that was deleted. */
    fun write(block: (directory: File) -> Unit) =
        read { if (!isDeleted) block(it) }

    /** Whether something else is at [target]. Shared storage takes the folder's own name in another case for the folder. */
    fun isTaken(target: File): Boolean =
        target.exists() && !isAt(target)

    private fun isAt(target: File): Boolean =
        directory.exists() && Files.isSameFile(directory.toPath(), target.toPath())

    /**
     * @throws java.nio.file.FileAlreadyExistsException if something else is at [target].
     * @throws IOException if the folder can't be moved.
     */
    fun moveTo(target: File) = synchronized(this) {
        // Files.move does nothing for a folder that is there already, which leaves out a change of case alone.
        if (!target.exists() || !isAt(target))
            Files.move(directory.toPath(), target.toPath())
        else if (!directory.renameTo(target))
            throw IOException("Unable to rename $directory to $target")
        directory = target
    }

    fun delete(): Boolean = synchronized(this) {
        isDeleted = true
        directory.deleteRecursively()
    }
}
