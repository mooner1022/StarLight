package dev.mooner.starlight.listener.chat

import android.app.Notification
import android.content.Context
import android.content.ContextWrapper
import dev.mooner.starlight.plugincore.chat.ChatRoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** A comment's notification replies to a thread: neither the room's session nor anything sent to the room may use it. */
class CommentRoomTest {

    private val pkg = "com.kakao.talk"

    /** The room as an ordinary message left it, noting what goes through its session. */
    private class OwnRoom(override val id: String, override val name: String) : ChatRoom {
        val sent = mutableListOf<String>()
        var reads = 0
        override val isGroupChat = true
        override val isDebugRoom = false
        override fun send(message: String) = sent.add(message)
        override fun markAsRead(): Boolean {
            reads++
            return true
        }
    }

    private fun comment(id: String) =
        ChatRoomImpl(id, "room $id", true, sendSession = blank(), readSession = blank(), context = CONTEXT)
            .apply { bindThread("7") }

    private fun knowRoom(id: String) = OwnRoom(id, "room $id").also { room ->
        ChatSessions.registry.put(RoomSession(pkg, RoomKey.of(room), room, null, null))
    }

    @Test
    fun `a comment leaves the room's session as it is`() {
        val own = knowRoom("910001")
        val comment = comment("910001")
        ChatSessions.register(pkg, comment)
        assertFalse(ChatSessions.registerIfAbsent(pkg, comment))
        assertSame(own, ChatSessions.registry.chatRoomByRawId("910001"))
        assertSame(own, ChatSessions.registry.chatRoom(RoomKey.of(comment)))
    }

    @Test
    fun `a comment doesn't make its room known`() {
        val comment = comment("910002")
        ChatSessions.register(pkg, comment)
        assertFalse(ChatSessions.registerIfAbsent(pkg, comment))
        assertFalse(ChatSessions.registry.hasRawId("910002"))
        assertFalse(ChatSessions.hasSession(RoomKey.of(comment)))
    }

    @Test
    fun `an ordinary message is registered`() {
        val room = ChatRoomImpl("910003", "room 910003", true, sendSession = blank(), readSession = blank(), context = CONTEXT)
        assertNull(room.thread)
        ChatSessions.register(pkg, room)
        assertSame(room, ChatSessions.registry.chatRoomByRawId("910003"))
    }

    @Test
    fun `what is sent to a comment's room goes through the room's own session`() {
        val own = knowRoom("910004")
        val comment = comment("910004")
        assertTrue(comment.send("hi"))
        assertTrue(comment.markAsRead())
        assertEquals(listOf("hi"), own.sent)
        assertEquals(1, own.reads)
    }

    @Test
    fun `without a session of its own a comment's room refuses, until an ordinary message comes`() {
        val comment = comment("910005")
        assertFalse(comment.send("hi"))
        assertFalse(comment.markAsRead())
        val own = knowRoom("910005")
        assertTrue(comment.send("again"))
        assertEquals(listOf("again"), own.sent)
    }

    private companion object {

        val CONTEXT: Context = instance(ContextWrapper::class.java)

        fun blank(): Notification.Action = instance(Notification.Action::class.java)

        /** An Android object without Android: these tests only carry it. */
        fun <T> instance(type: Class<T>): T {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val unsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            return type.cast(unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(unsafe, type))!!
        }
    }
}
