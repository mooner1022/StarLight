package dev.mooner.starlight.ui.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** An opened step shows the start of what it holds, and knows when there is more. */
class StepDetailsTest {

    @Test
    fun aShortTextIsShownWhole() {
        val head = StepDetails.head("one\ntwo", lines = 3, chars = 100)
        assertEquals("one\ntwo", head.text)
        assertFalse(head.more)
    }

    @Test
    fun linesPastTheLimitAreLeftOut() {
        val head = StepDetails.head("one\ntwo\nthree\nfour", lines = 2, chars = 100)
        assertEquals("one\ntwo", head.text)
        assertTrue(head.more)
    }

    @Test
    fun emptyLinesAtTheEndAreNotMore() {
        val head = StepDetails.head("one\ntwo\n\n", lines = 2, chars = 100)
        assertEquals("one\ntwo", head.text)
        assertFalse(head.more)
    }

    @Test
    fun aLongLineIsCutByLength() {
        val head = StepDetails.head("x".repeat(50), lines = 10, chars = 20)
        assertEquals("x".repeat(20), head.text)
        assertTrue(head.more)
    }

    @Test
    fun withoutALineLimitOnlyLengthCuts() {
        val text = "one\r\ntwo\r\nthree"
        val whole = StepDetails.head(text, lines = Int.MAX_VALUE, chars = 100)
        assertEquals(text, whole.text)
        assertFalse(whole.more)
        assertTrue(StepDetails.head(text, lines = Int.MAX_VALUE, chars = 5).more)
    }
}
