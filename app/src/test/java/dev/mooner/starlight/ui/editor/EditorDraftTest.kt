package dev.mooner.starlight.ui.editor

import dev.mooner.starlight.ui.editor.tab.EditorSession
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** A tab as it is kept while its text isn't saved. */
class EditorDraftTest {

    @Test
    fun `a draft keeps its text and the file it was typed over`() {
        val session = EditorSession(
            sessionId = "lib/util.js".hashCode(),
            fileName  = "lib/util.js",
            language  = DefaultEditorActivity.Language.JAVASCRIPT,
            code      = null,
            isUpdated = true,
            isLoaded  = true,
            diskStamp = 1234L,
        )
        val text = Json.encodeToString(listOf(session.copy(code = "const 가 = `\n`;\n")))
        val draft = Json.decodeFromString<List<EditorSession>>(text).single()

        assertEquals(session, draft)
        assertEquals("lib/util.js", draft.fileName)
        assertEquals("const 가 = `\n`;\n", draft.code)
        assertEquals(1234L, draft.diskStamp)
        assertFalse(draft.isLoaded)
    }
}
