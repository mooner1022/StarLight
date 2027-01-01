package dev.mooner.starlight.listener

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageDeduperTest {

    private val deduper = MessageDeduper()

    @Test
    fun aChatLogIdSeenLastIsARepeat() {
        assertFalse(deduper.isRepeat(100, "kakao|1", 10))
        assertTrue(deduper.isRepeat(100, "kakao|1", 11))
        assertFalse(deduper.isRepeat(101, "kakao|1", 12))
        assertEquals(101, deduper.lastChatLogId)
    }

    @Test
    fun messagesWithoutAnIdAreNewWhenPostedAgain() {
        assertFalse(deduper.isRepeat(MessageDeduper.NO_ID, "other|1", 10))
        // Before, every message after the first one read as the same id and was dropped.
        assertFalse(deduper.isRepeat(MessageDeduper.NO_ID, "other|1", 20))
        assertFalse(deduper.isRepeat(MessageDeduper.NO_ID, "other|2", 20))
    }

    @Test
    fun theSameNotificationWithoutAnIdHandedOverTwiceIsARepeat() {
        assertFalse(deduper.isRepeat(MessageDeduper.NO_ID, "other|1", 10))
        assertTrue(deduper.isRepeat(MessageDeduper.NO_ID, "other|1", 10))
    }

    @Test
    fun aMessageWithoutAnIdDoesNotMatchOneWithAnId() {
        assertFalse(deduper.isRepeat(100, "kakao|1", 10))
        assertFalse(deduper.isRepeat(MessageDeduper.NO_ID, "kakao|1", 10))
    }

    @Test
    fun anEarlierMessageThatComesBackIsARepeat() {
        assertFalse(deduper.isRepeat(100, "kakao|1", 10))
        assertFalse(deduper.isRepeat(101, "kakao|1", 11))
        // 101 was deleted: KakaoTalk posts the notification again for 100.
        assertTrue(deduper.isRepeat(100, "kakao|1", 12))
        assertEquals(101, deduper.lastChatLogId)
    }

    @Test
    fun messagesOfOtherRoomsBetweenDontMakeOneNew() {
        assertFalse(deduper.isRepeat(100, "kakao|1", 10))
        for (room in 2L..50L)
            assertFalse(deduper.isRepeat(1000 + room, "kakao|$room", 10))
        assertTrue(deduper.isRepeat(100, "kakao|1", 11))
    }

    @Test
    fun afterAResetNoMessageIsTheLastButTakenOnesStayKnown() {
        assertFalse(deduper.isRepeat(100, "kakao|1", 10))
        deduper.reset()
        assertEquals(-1, deduper.lastChatLogId)
        // Before, a message edited after a bot had sent anywhere was handled once more.
        assertTrue(deduper.isRepeat(100, "kakao|1", 11))
        assertEquals(-1, deduper.lastChatLogId)

        assertFalse(deduper.isRepeat(MessageDeduper.NO_ID, "other|1", 10))
        deduper.reset()
        assertFalse(deduper.isRepeat(MessageDeduper.NO_ID, "other|1", 10))
    }

    @Test
    fun aSkippedMessageIsARepeat() {
        deduper.skip(100, "kakao|1")
        assertTrue(deduper.isRepeat(100, "kakao|1", 10))
    }

    @Test
    fun theMessageBeforeADeletedLastOneBecomesTheLast() {
        deduper.isRepeat(100, "kakao|1", 10)
        deduper.isRepeat(101, "kakao|1", 11)
        deduper.replaceLast(99, 98)
        assertEquals(101, deduper.lastChatLogId)
        deduper.replaceLast(101, 100)
        assertEquals(100, deduper.lastChatLogId)
    }

    @Test
    fun onlyTheLatestIdsAreKept() {
        for (id in 1L..1000L)
            assertFalse(deduper.isRepeat(id, "kakao|1", id))
        for (id in 976L..1000L)
            assertTrue(deduper.isRepeat(id, "kakao|1", id))
    }
}
