package dev.mooner.starlight.listener.chat

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import dev.mooner.starlight.plugincore.chat.ChatRoom
import dev.mooner.starlight.plugincore.chat.ChatThread
import dev.mooner.starlight.plugincore.logger.LoggerFactory

private val LOG = LoggerFactory.logger {  }

data class ChatRoomImpl(
    override val id: String,
    override val name: String,
    override val isGroupChat: Boolean,
    override val isDebugRoom: Boolean = false,
    val sendSession: Notification.Action,
    val readSession: Notification.Action,
    internal val context: Context,
    override val isOpenChat: Boolean = false,
    override val image: Bitmap? = null,
): ChatRoom {

    private var lastReceivedId: Long = 0

    /**
     * The Android user the room's notification belongs to: `0` for the device's owner, another for a dual messenger,
     * secure folder or work profile copy of the app. Set once the notification is parsed.
     */
    @Volatile
    var userId: Int = 0

    /** Whether the room's notification came from another Android user than the owner, as API2's `isMultiChat` says. */
    val isMultiChat: Boolean
        get() = userId != 0

    /**
     * The thread [sendSession] and [readSession] are for, when the room came from a comment's notification; `null` when
     * they are for the room itself. Set once the notification is parsed, whichever spec parsed it.
     *
     * A room with one is never a session: what is sent to it goes through the room's session, if there is one.
     * Internal, as scripts see this class's public members: a thread is the message's, `event.thread`.
     */
    @Volatile
    internal var thread: ChatThread? = null
        private set

    /** Makes this the room of a comment in the thread [threadId]: its actions become the [thread]'s. */
    internal fun bindThread(threadId: String) {
        thread = NotificationThread(threadId, id, sendSession, readSession, context)
    }

    /** The room's own session, as the latest ordinary message left it. */
    private fun ownSession(): ChatRoom? =
        ChatSessions.registry.chatRoomByRawId(id)

    fun setLastReceivedId(id: Long) {
        lastReceivedId = id
    }

    override fun send(message: String): Boolean {
        if (thread != null)
            return ownSession()?.send(message) ?: false
        return try {
            SessionSend.text(context, sendSession, message)
            LOG.verbose { "send() success: $message" }
            true
        } catch (e: PendingIntent.CanceledException) {
            e.printStackTrace()
            false
        }
    }

    override fun markAsRead(): Boolean {
        if (thread != null)
            return ownSession()?.markAsRead() ?: false
        try {
            SessionSend.read(context, readSession, id)
        } catch (_: PendingIntent.CanceledException) {
            return false
        }
        return true
    }
}

/** Whether [this] room's notification came from another Android user than the owner; `false` for any other room. */
fun ChatRoom.isMultiChat(): Boolean =
    (this as? ChatRoomImpl)?.isMultiChat == true
