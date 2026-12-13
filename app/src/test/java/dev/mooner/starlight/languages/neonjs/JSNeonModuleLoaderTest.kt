package dev.mooner.starlight.languages.neonjs

import dev.mooner.neonjs.NeonEngine
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class JSNeonModuleLoaderTest {

    @Rule
    @JvmField
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `byte imports preserve PNG bytes and text imports remain source text`() {
        val projectDirectory = temporaryFolder.newFolder("project")
        val mainScript = File(projectDirectory, "main.js").apply { writeText("") }
        File(projectDirectory, "image.png").writeBytes(
            byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A),
        )
        File(projectDirectory, "message.js").writeText("export const message = 'text import works';")

        NeonEngine.builder().console(null).build().newContext().use { context ->
            context.setModuleLoader(JSNeon.FileModuleLoader(listOf(projectDirectory), isSandboxed = true))
            val module = context.evalModule(
                """
                import image from './image.png' with { type: 'bytes' };
                import { message } from './message.js';

                export const pngSignature = Array.from(image.slice(0, 8)).join(',');
                export const importedMessage = message;
                """.trimIndent(),
                mainScript.canonicalPath,
            )

            assertEquals("137,80,78,71,13,10,26,10", module.getMember("pngSignature").asString())
            assertEquals("text import works", module.getMember("importedMessage").asString())
        }
    }
}
