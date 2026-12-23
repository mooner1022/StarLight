package dev.mooner.starlight.listener.specs

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationMessageTest {

    private fun index(ids: List<Long>, chatLogId: Long, hasSender: List<Boolean> = ids.map { true }) =
        NotificationMessage.indexFor(ids, hasSender, chatLogId)

    @Test
    fun `the message is the one with the notification's ID, not the oldest`() {
        assertEquals(2, index(listOf(1, 2, 3), 3))
        assertEquals(1, index(listOf(1, 2, 3), 2))
    }

    @Test
    fun `without a matching ID it is the latest someone sent`() {
        assertEquals(2, index(listOf(1, 2, 3), 9))
        assertEquals(1, index(listOf(0, 0), 0))
        assertEquals(1, index(listOf(0, 0, 0), 0, listOf(true, true, false)))
        assertEquals(1, index(listOf(0, 0), 0, listOf(false, false)))
        assertEquals(-1, index(emptyList(), 5))
    }
}
