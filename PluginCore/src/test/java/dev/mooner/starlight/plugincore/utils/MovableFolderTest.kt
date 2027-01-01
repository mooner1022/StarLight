package dev.mooner.starlight.plugincore.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.FileAlreadyExistsException
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

class MovableFolderTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val source by lazy { tmp.newFolder("old").apply { resolve("main.js").writeText("script") } }
    private val target by lazy { tmp.root.resolve("new") }

    /** Writes as an AtomicFile does, which makes the folders it needs. */
    private fun MovableFolder.save(name: String, text: String) = write { directory ->
        directory.mkdirs()
        File(directory, name).writeText(text)
    }

    @Test
    fun `a write after the move is in the new folder and leaves the old one gone`() {
        val folder = MovableFolder(source)
        folder.moveTo(target)
        folder.save("config.json", "{}")

        assertEquals(target, folder.directory)
        assertEquals(setOf("main.js", "config.json"), target.list()!!.toSet())
        assertFalse(source.exists())
    }

    @Test
    fun `a move waits for a write that has begun`() {
        val folder = MovableFolder(source)
        val hasBegun = CountDownLatch(1)
        val writer = thread {
            folder.write { directory ->
                hasBegun.countDown()
                Thread.sleep(100)
                directory.resolve("logs.json").writeText("[]")
            }
        }
        hasBegun.await()
        folder.moveTo(target)
        writer.join()

        assertEquals("[]", target.resolve("logs.json").readText())
        assertFalse(source.exists())
    }

    @Test
    fun `another folder is not moved over, even an empty one`() {
        val folder = MovableFolder(source)
        target.mkdirs()

        assertTrue(folder.isTaken(target))
        assertThrows(FileAlreadyExistsException::class.java) { folder.moveTo(target) }
        assertEquals(source, folder.directory)
        assertEquals("script", source.resolve("main.js").readText())
    }

    @Test
    fun `a folder doesn't take its own place`() {
        val folder = MovableFolder(source)

        assertFalse(folder.isTaken(source))
        folder.moveTo(source)
        assertEquals("script", source.resolve("main.js").readText())
    }

    @Test
    fun `a write after the deletion doesn't bring the folder back`() {
        val folder = MovableFolder(source)
        assertTrue(folder.delete())
        folder.save("project.json", "{}")

        assertFalse(source.exists())
    }
}
