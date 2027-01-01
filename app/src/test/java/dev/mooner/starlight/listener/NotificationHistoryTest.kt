package dev.mooner.starlight.listener

import dev.mooner.starlight.listener.NotificationHistory.Entry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationHistoryTest {

    private val history = NotificationHistory()

    private fun entries(vararg ids: Long) = ids.map { Entry(it, "text $it") }

    private fun post(time: Long, entries: List<Entry>, isFull: Boolean = false) =
        history.update("room", time, entries, isFull)

    private val NotificationHistory.Change.deletedIds get() = deleted.map { it.chatLogId }

    @Test
    fun `messages that pile up change nothing`() {
        for (count in 1L..3L) {
            val change = post(count, entries(*(1..count).toList().toLongArray()))
            assertTrue(change.deleted.isEmpty() && change.edited.isEmpty())
            assertFalse(change.isOld(count))
        }
    }

    @Test
    fun `the deleted last message leaves the one before, which is old`() {
        post(1, entries(1, 2, 3))
        val change = post(2, entries(1, 2))
        assertEquals(listOf(3L), change.deletedIds)
        assertTrue(change.isOld(2))
    }

    @Test
    fun `a message deleted from the middle or the front is told`() {
        post(1, entries(1, 2, 3))
        assertEquals(listOf(2L), post(2, entries(1, 3)).deletedIds)
        assertEquals(listOf(1L), post(3, entries(3)).deletedIds)
    }

    @Test
    fun `a deletion and a new message seen at once are both told`() {
        post(1, entries(1, 2, 3))
        val change = post(2, entries(1, 3, 4))
        assertEquals(listOf(2L), change.deletedIds)
        assertFalse(change.isOld(4))
    }

    @Test
    fun `an edited message is told with both texts`() {
        post(1, entries(1, 2))
        val change = post(2, listOf(Entry(1, "text 1"), Entry(2, "changed")))
        assertEquals(listOf("text 2" to "changed"), change.edited.map { it.before.text to it.after.text })
        assertTrue(change.deleted.isEmpty())
        assertTrue(change.isOld(2))
        assertTrue("told once", post(3, listOf(Entry(1, "text 1"), Entry(2, "changed"))).edited.isEmpty())
    }

    @Test
    fun `a text KakaoTalk puts in place of a message's is no edit, and the message keeps its own`() {
        val hidden = Entry(2, "hidden", isStandIn = true)
        post(1, entries(1, 2))
        val change = post(2, entries(1) + hidden)
        assertTrue(change.edited.isEmpty())
        assertTrue("not one that just came", change.isOld(2))
        assertTrue("shown again", post(3, entries(1, 2)).edited.isEmpty())

        post(4, entries(1) + hidden)
        val edit = post(5, entries(1) + Entry(2, "changed")).edited.single()
        assertEquals("text 2" to "changed", edit.before.text to edit.after.text)

        post(6, entries(1) + hidden)
        assertEquals("changed", post(7, entries(1)).deleted.single().text)
    }

    @Test
    fun `a message first seen hidden isn't edited when its text shows`() {
        post(1, listOf(Entry(1, "hidden", isStandIn = true)))
        assertTrue(post(2, entries(1)).edited.isEmpty())
    }

    @Test
    fun `the oldest that make room in a full notification aren't deleted`() {
        val first = LongArray(25) { it + 1L }
        post(1, entries(*first))
        val change = post(2, entries(*LongArray(25) { it + 2L }), isFull = true)
        assertTrue(change.deleted.isEmpty())
        // One deleted from the middle, just as a new one came.
        assertEquals(listOf(10L), post(3, entries(*(LongArray(25) { it + 2L } + 27L).filter { it != 10L }.toLongArray()), isFull = true).deletedIds)
    }

    @Test
    fun `a notification with none of the messages is a new one`() {
        post(1, entries(1, 2))
        assertTrue(post(2, entries(3)).deleted.isEmpty())
    }

    @Test
    fun `a notification that went away says nothing of the next`() {
        post(1, entries(1, 2))
        assertEquals(2, history.forget("room"))
        assertEquals(0, history.forget("room"))
        val change = post(2, entries(1))
        assertTrue(change.deleted.isEmpty())
        assertFalse(change.isOld(1))
    }

    @Test
    fun `rooms are apart`() {
        history.update("a", 1, entries(1, 2), false)
        assertTrue(history.update("b", 2, entries(1), false).deleted.isEmpty())
    }

    @Test
    fun `what was shown before the start tells a deletion after it`() {
        history.restore("room", 1, entries(1, 2))
        val change = post(2, entries(1))
        assertEquals(listOf(2L), change.deletedIds)
        assertTrue(change.isOld(1))
    }

    @Test
    fun `a message on its way at the start is still new`() {
        history.restore("room", 2, entries(1, 2))
        assertFalse(post(2, entries(1, 2)).isOld(2))
    }

    @Test
    fun `an earlier post handled late deletes nothing`() {
        history.restore("room", 3, entries(1, 2, 3))
        val change = post(2, entries(1, 2))
        assertTrue(change.deleted.isEmpty())
        assertFalse(change.isOld(2))
        assertTrue(post(3, entries(1, 2, 3)).deleted.isEmpty())
    }

    @Test
    fun `restoring doesn't undo what came in since`() {
        post(5, entries(1, 2, 3))
        history.restore("room", 4, entries(1, 2))
        assertEquals(listOf(3L), post(6, entries(1, 2)).deletedIds)
    }
}
