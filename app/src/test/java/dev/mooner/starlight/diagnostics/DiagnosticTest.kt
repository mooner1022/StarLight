package dev.mooner.starlight.diagnostics

import dev.mooner.starlight.plugincore.translation.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What an answer tells the user, and when two of them are the same. */
class DiagnosticTest {

    private fun question(id: String) = diagnostic(id) {
        title(id)
        check { ok { Locale.ENGLISH { "Fine" } } }
    }

    private fun answer(id: String, answer: DiagnosticCheckScope.() -> DiagnosticResult) =
        Diagnosis(question(id), DiagnosticCheckScope.answer())

    @Test
    fun `only a warning and an error leave something to do`() {
        assertTrue(answer("a") { warning { Locale.ENGLISH { "Off" } } }.isProblem)
        assertTrue(answer("a") { error { Locale.ENGLISH { "Off" } } }.isProblem)

        val news = answer("a") { news { Locale.ENGLISH { "An update" } } }
        assertTrue(news.isNews)
        assertFalse(news.isProblem)
        for (state in listOf(answer("a") { ok { Locale.ENGLISH { "On" } } }, answer("a") { info { Locale.ENGLISH { "None" } } })) {
            assertFalse(state.isProblem)
            assertFalse(state.isNews)
        }
    }

    @Test
    fun `an answer keeps its detail and time next to the summary`() {
        val result = answer("a") { error { Locale.ENGLISH { "Off" } } detail "main.js line 32" since 5L }.result

        assertEquals(DiagnosticResult(DiagnosticLevel.ERROR, "Off", detail = "main.js line 32", millis = 5L), result)
    }

    @Test
    fun `asking the same again with the same answer changes nothing`() {
        val off: DiagnosticCheckScope.() -> DiagnosticResult = { error { Locale.ENGLISH { "Off" } } since 5L }

        assertEquals(listOf(answer("a", off)), listOf(answer("a", off)))
        assertNotEquals(answer("a", off), answer("b", off))
        assertNotEquals(answer("a", off), answer("a") { error { Locale.ENGLISH { "Off" } } since 6L })
    }

    @Test
    fun `a preview takes the place of the one it is of, until it is put away`() {
        val questions = listOf(question("access"), question("power"))
        val previews = listOf(question("update"), question("access")).map { DiagnosticPreviews.preview(it) }

        previews.forEach(DiagnosticPreviews::show)
        val shown = DiagnosticPreviews.over(questions)
        assertEquals(listOf("access", "power", "update"), shown.map(Diagnostic::id))
        assertEquals(listOf(true, false, true), shown.map(Diagnostic::isPreview))

        previews.map(Diagnostic::id).forEach(DiagnosticPreviews::hide)
        assertEquals(questions, DiagnosticPreviews.over(questions).toList())
        // The same answer from the real one is another: its buttons solve the problem again.
        assertNotEquals(questions.first(), previews.last())
    }
}
