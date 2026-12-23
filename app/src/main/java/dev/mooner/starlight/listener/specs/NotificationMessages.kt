/*
 * NotificationMessages.kt created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.listener.specs

import android.app.Person
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import dev.mooner.starlight.PACKAGE_KAKAO_TALK

/**
 * One of the messages a chat notification holds. Unread messages of a room pile up in one notification, the oldest
 * first, so what belongs to the message that just came has to be read from that message.
 */
internal class NotificationMessage(private val bundle: Bundle) {

    /** What the messenger put beside this one message; KakaoTalk puts the same keys here as in the notification. */
    private val extras: Bundle? = bundle.getBundle(KEY_EXTRAS)

    /** The message's chat log ID, `0` when it has none. */
    val chatLogId: Long
        get() = extras?.getLong(ParserSpecPolicy.EXTRA_CHAT_LOG_ID) ?: 0L

    val hasSender: Boolean
        get() = bundle.containsKey(KEY_SENDER)

    @get:RequiresApi(Build.VERSION_CODES.P)
    val sender: Person?
        get() = bundle.parcelable(KEY_SENDER)

    companion object {

        // The keys of Notification.MessagingStyle.Message, which the platform keeps to itself.
        private const val KEY_SENDER    = "sender_person"
        private const val KEY_EXTRAS    = "extras"

        /** The messages in a notification's [extras], the oldest first; empty for one that isn't a conversation. */
        @Suppress("DEPRECATION")
        fun of(extras: Bundle): List<NotificationMessage> =
            extras.getParcelableArray(NotificationCompat.EXTRA_MESSAGES)
                ?.mapNotNull { (it as? Bundle)?.let(::NotificationMessage) }
                .orEmpty()

        /** The message a notification with these [extras] is for, or `null` when it holds none. */
        fun currentOf(extras: Bundle): NotificationMessage? {
            val messages = of(extras)
            val index = indexFor(
                messages.map { it.chatLogId }, messages.map { it.hasSender },
                extras.getLong(ParserSpecPolicy.EXTRA_CHAT_LOG_ID)
            )
            return messages.getOrNull(index)
        }

        /**
         * Which message a notification is for: the one with its [chatLogId]; when none has it or it is `0`, the latest
         * that came from someone, as Android takes the notification's text from; `-1` when there are no messages.
         *
         * @param hasSender Whether each has a sender. One the device's user sent from the notification has none.
         */
        fun indexFor(chatLogIds: List<Long>, hasSender: List<Boolean>, chatLogId: Long): Int {
            if (chatLogId != 0L)
                chatLogIds.lastIndexOf(chatLogId).takeIf { it >= 0 }?.let { return it }
            return hasSender.lastIndexOf(true).takeIf { it >= 0 } ?: chatLogIds.lastIndex
        }

        /** [text] of [packageName] without KakaoTalk's marks; another messenger's as it is. */
        fun unmark(context: Context, packageName: String, text: String, isComment: Boolean): MarkedText =
            // Every mark starts with a bracket: most messages need no look at KakaoTalk's strings.
            if (packageName != PACKAGE_KAKAO_TALK || !text.startsWith("["))
                MarkedText(text)
            else
                KakaoText.unmark(text, isComment, KakaoText.of(context))

        @Suppress("DEPRECATION")
        private inline fun <reified T> Bundle.parcelable(key: String): T? =
            get(key) as? T
    }
}
