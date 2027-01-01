/*
 * NotificationMessages.kt created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.listener.specs

import android.app.Person
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import dev.mooner.starlight.PACKAGE_KAKAO_TALK
import dev.mooner.starlight.plugincore.chat.ChatSender
import dev.mooner.starlight.plugincore.logger.LoggerFactory

private val LOG = LoggerFactory.logger {  }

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

    /** The text as the notification has it, marks included. */
    val text: String
        get() = bundle.getCharSequence(KEY_TEXT)?.toString().orEmpty()

    /** Whether the message is a comment in a thread. */
    fun isComment(packageName: String): Boolean =
        extras?.let { ParserSpecPolicy.isComment(packageName, it) } == true

    val hasSender: Boolean
        get() = bundle.containsKey(KEY_SENDER)

    @get:RequiresApi(Build.VERSION_CODES.P)
    val sender: Person?
        get() = bundle.parcelable(KEY_SENDER)

    /** Who sent the message, or `null` when it lacks the name or the profile picture. */
    @RequiresApi(Build.VERSION_CODES.P)
    fun loadSender(context: Context): ChatSender? {
        val person = sender ?: return null
        return ChatSender(
            name = person.name?.toString() ?: return null,
            id = person.key,
            profileBitmap = (person.icon?.loadDrawable(context) as? BitmapDrawable)?.bitmap ?: return null,
        )
    }

    /** The picture sent with the message, made smaller when it is large; `null` when there is none to read. */
    fun loadImage(context: Context): Bitmap? {
        if (bundle.getString(KEY_DATA_TYPE)?.startsWith("image/") != true) return null
        val uri = bundle.parcelable<Uri>(KEY_DATA_URI) ?: return null
        return try {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            options.inSampleSize = sampleSizeFor(options.outWidth, options.outHeight)
            options.inJustDecodeBounds = false
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        } catch (e: Exception) {
            // The system lets a listener read it while the notification is shown.
            LOG.debug { "Couldn't read the picture of a message: $e" }
            null
        }
    }

    companion object {

        // The keys of Notification.MessagingStyle.Message, which the platform keeps to itself.
        private const val KEY_TEXT      = "text"
        private const val KEY_SENDER    = "sender_person"
        private const val KEY_DATA_TYPE = "type"
        private const val KEY_DATA_URI  = "uri"
        private const val KEY_EXTRAS    = "extras"

        /** The longest side of a picture given to scripts; 2048 × 2048 takes 16 MB. */
        private const val MAX_IMAGE_SIDE = 2048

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

        /** The power of two to shrink a picture of [width] by [height] by, so that neither side is over the limit. */
        fun sampleSizeFor(width: Int, height: Int): Int {
            var size = 1
            while (maxOf(width, height) / size > MAX_IMAGE_SIDE)
                size *= 2
            return size
        }

        /** [text] of [packageName] without KakaoTalk's marks; another messenger's as it is. */
        fun unmark(context: Context, packageName: String, text: String, isComment: Boolean): MarkedText =
            // Every mark starts with a bracket: most messages need no look at KakaoTalk's strings.
            if (packageName != PACKAGE_KAKAO_TALK || !text.startsWith("["))
                MarkedText(text)
            else
                KakaoText.unmark(text, isComment, KakaoText.of(context))

        /** Whether [text], a message's in a notification of [packageName], is KakaoTalk's rather than the message's own. */
        fun isStandIn(context: Context, packageName: String, text: String, isComment: Boolean): Boolean =
            packageName == PACKAGE_KAKAO_TALK &&
                KakaoText.isStandIn(unmark(context, packageName, text, isComment).text, KakaoText.of(context))

        @Suppress("DEPRECATION")
        private inline fun <reified T> Bundle.parcelable(key: String): T? =
            get(key) as? T
    }
}
