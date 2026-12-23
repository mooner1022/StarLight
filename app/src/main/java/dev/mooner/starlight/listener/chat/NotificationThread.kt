/*
 * NotificationThread.kt created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.listener.chat

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.service.notification.StatusBarNotification
import dev.mooner.starlight.listener.specs.ParserSpecPolicy
import dev.mooner.starlight.plugincore.chat.ChatThread
import dev.mooner.starlight.plugincore.logger.LoggerFactory

private val LOG = LoggerFactory.logger {  }

/** A thread reached through the actions of a comment's notification, which reply to and read the thread, not its room. */
internal class NotificationThread(
    override val id: String,
    private val roomId: String,
    private val replyAction: Notification.Action,
    private val readAction: Notification.Action,
    private val context: Context,
): ChatThread {

    override fun send(message: String): Boolean =
        try {
            SessionSend.text(context, replyAction, message)
            true
        } catch (e: PendingIntent.CanceledException) {
            LOG.debug { "The reply action of thread $id was cancelled: $e" }
            false
        }

    override fun markAsRead(): Boolean =
        try {
            // KakaoTalk takes the room's notification away for a thread too.
            SessionSend.read(context, readAction, roomId)
            true
        } catch (_: PendingIntent.CanceledException) {
            false
        }

    override fun toString(): String = "ChatThread(id=$id)"
}

/** The ID of the thread this notification's actions are for, or `null` when they are for the chat room. */
internal fun StatusBarNotification.threadId(): String? {
    val extras = notification.extras ?: return null
    return ParserSpecPolicy.threadIdOf(
        packageName,
        extras.getInt(ParserSpecPolicy.EXTRA_FLAGS),
        extras.getLong(ParserSpecPolicy.EXTRA_THREAD_ID),
    )
}
