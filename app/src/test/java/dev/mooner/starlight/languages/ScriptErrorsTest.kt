package dev.mooner.starlight.languages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Where in the project a logged error leads to. */
class ScriptErrorsTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Before
    fun createProject() {
        folder.newFile("main.js")
        folder.newFolder("modules")
        File(folder.root, "modules/util.js").writeText("")
    }

    @Test
    fun `the first file of the project the error names is the place`() {
        val log = "12:30:11 Error: boom (starlight:events:3)\n    at onMessage (modules/util.js:12:5)\n    at main.js:40:1"
        assertPlace("modules/util.js", 12, 5, log)
        assertPlace("main.js", 7, null, "SyntaxError: unexpected token (main.js:7)")
    }

    @Test
    fun `rhino names the main script by the project`() {
        assertPlace("Echo", 3, null, "EvaluatorException: missing ; before statement (Echo#3)")
    }

    @Test
    fun `an error outside the project has no place`() {
        assertNull(locate("Error: refused (example.com:443), gone.js:2:1, ../other/main.js:9"))
    }

    @Test(timeout = 5_000)
    fun `a long text without a space is looked through at once`() {
        val data = "a1".repeat(200_000)
        assertNull(locate(data))
        assertPlace("main.js", 7, null, "$data (main.js:7)")
        assertEquals(data, ScriptErrors.headline(data))
    }

    @Test
    fun `the headline is the error without the engine around it`() {
        assertEquals(
            "TypeError: Cannot read property \"name\" from undefined",
            ScriptErrors.headline("org.mozilla.javascript.EcmaError: TypeError: Cannot read property \"name\" from undefined (bot#32)\n\tat bot:32"),
        )
        assertEquals("the server is down", ScriptErrors.headline("the server is down"))
    }

    private fun locate(log: String): ScriptErrors.Location? =
        ScriptErrors.locate(log, "Echo", folder.root)

    private fun assertPlace(source: String, line: Int, column: Int?, log: String) {
        val place = locate(log)!!
        assertEquals(listOf(source, line, column), listOf(place.source, place.line, place.column))
    }
}
