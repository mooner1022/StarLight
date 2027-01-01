package dev.mooner.starlight.plugincore.logger

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which entries a project's log forgets when it is full. */
class LogTrimTest {

    private fun log(vararg entries: String): MutableList<LogData> =
        entries.mapTo(arrayListOf()) { LogData(type = if (it.startsWith("E")) LogType.ERROR else LogType.INFO, message = it) }

    private fun MutableList<LogData>.trimmed(maxSize: Int, errorsKept: Int) =
        apply { trim(maxSize, errorsKept) }.map(LogData::message)

    @Test
    fun `the oldest entries go first`() {
        assertEquals(listOf("b", "c"), log("a", "b", "c").trimmed(maxSize = 2, errorsKept = 1))
        assertEquals(listOf("a", "b"), log("a", "b").trimmed(maxSize = 2, errorsKept = 1))
    }

    @Test
    fun `the latest errors stay however much is logged after them`() {
        assertEquals(listOf("E1", "c", "d"), log("E1", "a", "b", "c", "d").trimmed(maxSize = 3, errorsKept = 1))
        assertEquals(listOf("E2", "c", "d"), log("E1", "E2", "b", "c", "d").trimmed(maxSize = 3, errorsKept = 1))
    }

    @Test
    fun `equal entries are told apart`() {
        assertEquals(listOf("E", "a"), log("E", "E", "a", "a").trimmed(maxSize = 2, errorsKept = 1))
    }
}
