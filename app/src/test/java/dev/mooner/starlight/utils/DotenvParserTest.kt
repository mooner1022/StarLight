package dev.mooner.starlight.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class DotenvParserTest {

    @Test
    fun normalizesCrLfWithoutSplittingLoneCarriageReturns() {
        val lfSource = listOf(
            "MESSAGE=\"\"\"",
            "first",
            "second",
            "\"\"\"",
            "AFTER=parsed",
        ).joinToString("\n")
        val expected = mapOf(
            "MESSAGE" to "first\nsecond",
            "AFTER" to "parsed",
        )

        assertEquals(expected, DotenvParser.parseString(lfSource))
        assertEquals(expected, DotenvParser.parseString(lfSource.replace("\n", "\r\n")))
        assertEquals(
            mapOf("VALUE" to "first\rsecond"),
            DotenvParser.parseString("VALUE=first\rsecond"),
        )
    }
}
