package dev.mooner.starlight.plugincore.project

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.FileAlreadyExistsException

class ProjectRenameTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `a target collision preserves both scripts`() {
        val source = folder.newFile("old.js").apply { writeText("source") }
        val target = folder.newFile("new.js").apply { writeText("target") }

        assertThrows(FileAlreadyExistsException::class.java) {
            ProjectImpl._renameMainScript(folder.root, source.name, target.name)
        }

        assertEquals("source", source.readText())
        assertEquals("target", target.readText())
        assertTrue(source.exists())
        assertTrue(target.exists())
    }

    @Test
    fun `a rename moves the script without changing its contents`() {
        val source = folder.newFile("old.js").apply { writeText("script") }

        ProjectImpl._renameMainScript(folder.root, source.name, "new.js")

        assertFalse(source.exists())
        assertEquals("script", folder.root.resolve("new.js").readText())
    }

    @Test
    fun `renaming a script to its current path is a no-op`() {
        val source = folder.newFile("main.js").apply { writeText("script") }

        ProjectImpl._renameMainScript(folder.root, source.name, source.name)

        assertTrue(source.exists())
        assertEquals("script", source.readText())
    }
}
