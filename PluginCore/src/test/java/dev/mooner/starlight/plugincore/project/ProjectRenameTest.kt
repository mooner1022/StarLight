package dev.mooner.starlight.plugincore.project

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files

class ProjectRenameTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `a target collision preserves both scripts`() {
        val source = folder.newFile("old.js").apply { writeText("source") }
        val target = folder.newFile("new.js").apply { writeText("target") }

        assertThrows(FileAlreadyExistsException::class.java) {
            ProjectImpl.renameMainScript(folder.root, source.name, target.name)
        }

        assertEquals("source", source.readText())
        assertEquals("target", target.readText())
        assertTrue(source.exists())
        assertTrue(target.exists())
    }

    @Test
    fun `a rename moves the script without changing its contents`() {
        val source = folder.newFile("old.js").apply { writeText("script") }

        ProjectImpl.renameMainScript(folder.root, source.name, "new.js")

        assertFalse(source.exists())
        assertEquals("script", folder.root.resolve("new.js").readText())
    }

    @Test
    fun `a new project doesn't take a folder that is there`() {
        val script = folder.newFolder("bot").resolve("bot.js").apply { writeText("script") }
        val info = ProjectInfo(name = "bot", mainScript = "bot.js", languageId = "js_neon", isEnabled = false)

        assertThrows(FileAlreadyExistsException::class.java) {
            ProjectImpl.create(folder.root, info, emptyMap())
        }

        assertEquals("script", script.readText())
        assertEquals(listOf(script.name), script.parentFile!!.list()!!.toList())
    }

    @Test
    fun `renaming a script to its current path follows Files move semantics`() {
        val source = folder.newFile("main.js").apply { writeText("script") }

        val storedName = ProjectImpl.renameMainScript(folder.root, source.name, source.name)

        assertEquals(source.name, storedName)
        assertTrue(source.exists())
        assertEquals("script", source.readText())
    }

    @Test
    fun `a case-only alias follows Files move same-file semantics`() {
        val source = folder.newFile("Bot.js").apply { writeText("script") }
        val target = folder.root.resolve("bot.js")
        assumeTrue(target.exists() && Files.isSameFile(source.toPath(), target.toPath()))

        val storedName = ProjectImpl.renameMainScript(folder.root, source.name, target.name)

        assertEquals(target.name, storedName)
        assertEquals("script", source.readText())
        assertEquals(listOf(source.name), folder.root.listFiles()!!.map { it.name })
    }
}
