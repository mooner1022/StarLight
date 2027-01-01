package dev.mooner.starlight.plugincore.logger

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.UUID

/** Which project a log entry says it is of. */
class LogOriginTest {

    private val entry = LogData(type = LogType.INFO, tag = "bot", message = "hello")

    @Test
    fun `an entry is of the project that logged it, or of none`() {
        val id = UUID.randomUUID()

        assertNull(entry.projectId)
        assertEquals(id, entry.copy().loggedBy(id).projectId)
    }

    @Test
    fun `the project isn't written along, as a project's log is in its own folder`() {
        val written = Json.encodeToString(LogData.serializer(), entry)

        assertEquals(written, Json.encodeToString(LogData.serializer(), entry.copy().loggedBy(UUID.randomUUID())))
        assertNull(Json.decodeFromString(LogData.serializer(), written).projectId)
    }
}
