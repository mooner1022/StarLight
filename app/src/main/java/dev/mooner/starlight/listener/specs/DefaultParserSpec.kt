/*
 * DefaultParserSpec.kt created by Minki Moon(mooner1022) on 6/27/23, 12:18 AM
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.listener.specs

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.service.notification.StatusBarNotification
import android.text.SpannableString
import androidx.core.app.NotificationCompat
import dev.mooner.starlight.PACKAGE_KAKAO_TALK
import dev.mooner.starlight.listener.chat.ChatRoomImpl
import dev.mooner.starlight.listener.chat.threadId
import dev.mooner.starlight.plugincore.chat.ChatSender
import dev.mooner.starlight.plugincore.chat.Message
import dev.mooner.starlight.plugincore.chat.MessageParserSpec

class DefaultParserSpec: MessageParserSpec {

    override val id: String = "default"

    override val name: String = "기본 메세지 분석 스펙"

    @Suppress("DEPRECATION")
    override fun parse(
        userId: Int,
        context: Context,
        sbn: StatusBarNotification,
        actions: Array<Notification.Action>
    ): Message? {
        val notification = sbn.notification
        val extras = notification.extras
            ?: return null

        val rawMessage = extras.getCharSequence(NotificationCompat.EXTRA_TEXT).toString()
        val marked = NotificationMessage.unmark(context, sbn.packageName, rawMessage, ParserSpecPolicy.isComment(sbn.packageName, extras))
        val sender = (extras.getString(NotificationCompat.EXTRA_TITLE)
            ?: extras.getString(NotificationCompat.EXTRA_TITLE_BIG)).toString()

        val current = NotificationMessage.currentOf(extras)
        val senderId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) current?.sender?.key else null
        val roomId = ParserSpecPolicy.roomIdOf(sbn.packageName, sbn.tag)
        val room = extras.getString(NotificationCompat.EXTRA_SUMMARY_TEXT, sender)

        val profileBitmap = (notification.getLargeIcon().loadDrawable(context) as BitmapDrawable).bitmap
        val isGroupChat = extras.containsKey(NotificationCompat.EXTRA_SUMMARY_TEXT)
        val hasMention = marked.mentionsMe || marked.mentionsAll
                || extras.getCharSequence(NotificationCompat.EXTRA_TEXT) is SpannableString
        val chatLogId = extras.getLong(ParserSpecPolicy.EXTRA_CHAT_LOG_ID)

        val background: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getBundle("android.wearable.EXTENSIONS")
                ?.getParcelable("background", Bitmap::class.java)
        } else {
            extras.getBundle("android.wearable.EXTENSIONS")
                ?.getParcelable("background")
        }

        val readAction = actions[0]
        val sendAction = actions[1]
        val chatRoom = ChatRoomImpl(
            id = roomId,
            name = room,
            isGroupChat = isGroupChat,
            sendSession = sendAction,
            readSession = readAction,
            context = context,
            isOpenChat = ParserSpecPolicy.isOpenChat(sbn.packageName, roomId)
        )
        sbn.threadId()?.let(chatRoom::bindThread)

        return Message(
            message = marked.text,
            image = current?.loadImage(context) ?: background,
            sender = ChatSender(
                name = sender,
                id = senderId,
                profileBitmap = profileBitmap
            ),
            room = chatRoom,
            packageName = sbn.packageName,
            hasMention = hasMention,
            chatLogId = chatLogId,
            rawMessage = rawMessage,
            mentionsMe = marked.mentionsMe,
            mentionsAll = marked.mentionsAll,
            unreadCount = if (sbn.packageName == PACKAGE_KAKAO_TALK) notification.number else 0,
            thread = chatRoom.thread,
        )
    }
}