package dev.mooner.starlight.stats

import org.junit.Assert.assertEquals
import org.junit.Test

class MinuteLedgerTest {

    private val ledger = MinuteLedger<String>(window = 3)

    private fun minutes(key: String, minute: Long) = ledger.minutes(key, minute).toList()

    @Test
    fun `a growing total is split by the minute it grew in`() {
        ledger.read("bot", 10, minute = 100)
        ledger.read("bot", 30, minute = 101)
        ledger.read("bot", 35, minute = 101)
        ledger.read("bot", 35, minute = 102)
        assertEquals(listOf(10L, 25L, 0L), minutes("bot", 102))
        assertEquals(listOf(25L, 0L, 0L), minutes("bot", 103))
    }

    @Test
    fun `a total that started over counts from nothing`() {
        ledger.read("bot", 50, minute = 100)
        ledger.read("bot", 8, minute = 101)
        ledger.read("bot", 9, minute = 101)
        assertEquals(listOf(0L, 50L, 9L), minutes("bot", 101))
    }

    @Test
    fun `keys are apart, and one that is gone is forgotten`() {
        ledger.read("a", 5, minute = 100)
        ledger.read("b", 7, minute = 100)
        ledger.retain(setOf("b"))
        assertEquals(listOf(0L, 0L, 0L), minutes("a", 100))
        assertEquals(listOf(0L, 0L, 7L), minutes("b", 100))
    }
}
