package dev.mooner.starlight.listener.specs

import dev.mooner.starlight.media.room.RoomRegistry
import dev.mooner.starlight.plugincore.version.Version
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger

/** Which spec a device gets, and which of a notification's fields names the room. */
class ParserSpecPolicyTest {

    private val androidQ = 29
    private val androidR = 30

    @Test
    fun `below Android 11 every KakaoTalk reads with the default spec`() {
        assertEquals(ParserSpecPolicy.DEFAULT, ParserSpecPolicy.specIdFor(androidQ, Version(26, 9, 1)))
        assertEquals(ParserSpecPolicy.DEFAULT, ParserSpecPolicy.specIdFor(androidQ, Version(26, 6, 3)))
        assertEquals(ParserSpecPolicy.DEFAULT, ParserSpecPolicy.specIdFor(androidQ, null))
    }

    @Test
    fun `the last KakaoTalk with the room name in the notification keeps the old spec`() {
        assertEquals(ParserSpecPolicy.ANDROID_R, ParserSpecPolicy.specIdFor(androidR, Version(26, 6, 3)))
        assertEquals(ParserSpecPolicy.ANDROID_R, ParserSpecPolicy.specIdFor(androidR, Version(25, 11, 0)))
    }

    @Test
    fun `KakaoTalk reads from the conversation shortcut from 26_7_0 on`() {
        assertEquals(ParserSpecPolicy.CONVERSATION_SHORTCUT, ParserSpecPolicy.specIdFor(androidR, Version(26, 7, 0)))
        assertEquals(ParserSpecPolicy.CONVERSATION_SHORTCUT, ParserSpecPolicy.specIdFor(androidR, Version(26, 9, 1)))
        assertEquals(ParserSpecPolicy.CONVERSATION_SHORTCUT, ParserSpecPolicy.specIdFor(androidR, Version(26, 9, 99)))
        assertEquals(ParserSpecPolicy.CONVERSATION_SHORTCUT, ParserSpecPolicy.specIdFor(androidR, Version(27, 0, 0)))
    }

    @Test
    fun `KakaoTalk 26_10_0, whose tag also names the account, keeps the spec of 26_7_0`() {
        // The tag's format tells which it is: no spec is picked by it.
        assertEquals(ParserSpecPolicy.CONVERSATION_SHORTCUT, ParserSpecPolicy.specIdFor(androidR, Version(26, 10, 0)))
        assertEquals(ParserSpecPolicy.DEFAULT, ParserSpecPolicy.specIdFor(androidQ, Version(26, 10, 0)))
    }

    @Test
    fun `an unknown KakaoTalk version gets the newest spec`() {
        assertEquals(ParserSpecPolicy.CONVERSATION_SHORTCUT, ParserSpecPolicy.specIdFor(androidR, null))
    }

    @Test
    fun `KakaoTalk's open chats are told by their IDs`() {
        for (id in listOf("18452224509561830", "18478608147447180", "18014398509481984", "36028797018963967"))
            assertTrue(id, ParserSpecPolicy.isOpenChat("com.kakao.talk", id))
        for (id in listOf("423005562018452", "9007199254740993", "18014398509481983", "36028797018963968"))
            assertFalse(id, ParserSpecPolicy.isOpenChat("com.kakao.talk", id))
    }

    @Test
    fun `an ID that is no KakaoTalk room's is no open chat`() {
        for (id in listOf("0", "-18452224509561830", "", "room", "99999999999999999999"))
            assertFalse(id, ParserSpecPolicy.isOpenChat("com.kakao.talk", id))
        assertFalse(ParserSpecPolicy.isOpenChat("com.example.chat", "18452224509561830"))
    }

    @Test
    fun `a notification whose flag says so replies to a thread`() {
        assertEquals("345", ParserSpecPolicy.threadIdOf("com.kakao.talk", 2, 345L))
        assertEquals("345", ParserSpecPolicy.threadIdOf("com.kakao.talk", 3, 345L))
        // Its reply still becomes a comment, so it must not pass for the room's.
        assertEquals("0", ParserSpecPolicy.threadIdOf("com.kakao.talk", 2, 0L))
    }

    @Test
    fun `without the flag a notification replies to the room, thread ID or not`() {
        assertNull(ParserSpecPolicy.threadIdOf("com.kakao.talk", 0, 0L))
        assertNull(ParserSpecPolicy.threadIdOf("com.kakao.talk", 1, 0L))
        assertNull(ParserSpecPolicy.threadIdOf("com.kakao.talk", 1, 345L))
    }

    @Test
    fun `another messenger's extras of the same names mean nothing`() {
        assertNull(ParserSpecPolicy.threadIdOf("com.example.chat", 2, 345L))
    }

    @Test
    fun `a tag of KakaoTalk 26_10_0 or later gives the room's ID, after the account's`() {
        val roomId = ParserSpecPolicy.roomIdOf("423005562_18452224509561830")
        assertEquals("18452224509561830", roomId)
        // What the room's ID is for: the API2 channelId and the channel KakaoTalk's share screen takes.
        assertTrue(RoomRegistry.isChannelId(roomId))
        assertEquals(BigInteger("18452224509561830"), roomId.toBigIntegerOrNull())
        assertFalse(RoomRegistry.isChannelId("423005562_18452224509561830"))
    }

    @Test
    fun `an older tag, or one that isn't an account's and a room's ID, stays as it is`() {
        assertEquals("18452224509561830", ParserSpecPolicy.roomIdOf("18452224509561830"))
        for (tag in listOf("", "_18452224509561830", "423005562_", "a_1", "1_a", "1_2_3", "423005562-18452224509561830"))
            assertEquals(tag, ParserSpecPolicy.roomIdOf(tag))
    }

    @Test
    fun `only KakaoTalk's tags are read for an account's ID`() {
        assertEquals("18452224509561830", ParserSpecPolicy.roomIdOf("com.kakao.talk", "423005562_18452224509561830"))
        assertEquals("18452224509561830", ParserSpecPolicy.roomIdOf("com.kakao.talk", "18452224509561830"))
        // A rule may apply a spec to another messenger, whose tags mean what they mean there.
        assertEquals("423005562_18452224509561830", ParserSpecPolicy.roomIdOf("com.example.chat", "423005562_18452224509561830"))
    }

    @Test
    fun `the room is the first field that has a name`() {
        assertEquals("room", ParserSpecPolicy.pickRoomName("sender", null, "room", "other"))
        assertEquals("room", ParserSpecPolicy.pickRoomName("sender", "", "  ", "room"))
    }

    @Test
    fun `a notification without a room name is a chat named after its sender`() {
        assertEquals("sender", ParserSpecPolicy.pickRoomName("sender", null, null))
        assertEquals("sender", ParserSpecPolicy.pickRoomName("sender"))
    }
}
