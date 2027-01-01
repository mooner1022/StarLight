/*
 * AndroidRParserSpec.kt created by Minki Moon(mooner1022) on 6/27/23, 12:18 AM
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.listener.specs

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.text.SpannableString
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import dev.mooner.starlight.PACKAGE_KAKAO_TALK
import dev.mooner.starlight.listener.chat.ChatRoomImpl
import dev.mooner.starlight.listener.chat.threadId
import dev.mooner.starlight.plugincore.chat.ChatSender
import dev.mooner.starlight.plugincore.chat.Message
import dev.mooner.starlight.plugincore.chat.MessageParserSpec
import kotlin.reflect.full.declaredFunctions

open class AndroidRParserSpec: MessageParserSpec {

    private val createBitmap = Icon::class.declaredFunctions.find { it.name == "getBitmap" }!!

    override val id: String = "android_r"

    override val name: String = "안드로이드 11 이상, 카카오톡 9.7.0 ~ 26.6.x 메세지 분석 스펙"

    @RequiresApi(Build.VERSION_CODES.P)
    override fun parse(
        userId : Int,
        context: Context,
        sbn    : StatusBarNotification,
        actions: Array<Notification.Action>
    ): Message? =
        parse(userId, context, sbn, actions, null)

    @RequiresApi(Build.VERSION_CODES.P)
    override fun parse(
        userId    : Int,
        context   : Context,
        sbn       : StatusBarNotification,
        actions   : Array<Notification.Action>,
        rankingMap: NotificationListenerService.RankingMap?
    ): Message? {
        val notification = sbn.notification
        val extras = notification.extras
            ?: return null

        val rawMessage = extras.getCharSequence(NotificationCompat.EXTRA_TEXT).toString()
        val marked = NotificationMessage.unmark(context, sbn.packageName, rawMessage, ParserSpecPolicy.isComment(sbn.packageName, extras))
        val senderName = extras.getString(NotificationCompat.EXTRA_TITLE).toString()

        val current = NotificationMessage.currentOf(extras)!!
        val sender = current.sender!!
        val senderId = sender.key

        val roomId = ParserSpecPolicy.roomIdOf(sbn.packageName, sbn.tag)
        val (room, isGroupChat) = resolveRoom(sbn, extras, senderName, rankingMap)

        //val image = extras.getBundle("android.wearable.EXTENSIONS")?.getParcelable("background")
        val profileBitmap = createBitmap.call(sender.icon!!) as Bitmap
        // An older KakaoTalk styles the mention in the text; 26.9.1 marks it before the text.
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

        // KakaoTalk gives a one-to-one chat none, as its picture is the sender's.
        val isKakaoTalk = sbn.packageName == PACKAGE_KAKAO_TALK
        val roomImage = notification.getLargeIcon()
            ?.takeIf { isKakaoTalk && isGroupChat && it.type == Icon.TYPE_BITMAP }
            ?.let { createBitmap.call(it) as Bitmap }

        val readAction = sbn.notification.actions[0]
        val sendAction = sbn.notification.actions[1]
        val chatRoom = ChatRoomImpl(
            id = roomId,
            name = room,
            isGroupChat = isGroupChat,
            sendSession = sendAction,
            readSession = readAction,
            context = context,
            isOpenChat = ParserSpecPolicy.isOpenChat(sbn.packageName, roomId),
            image = roomImage
        )

        sbn.threadId()?.let(chatRoom::bindThread)

        return Message(
            message = marked.text,
            image = current.loadImage(context) ?: background,
            sender = ChatSender(
                name = senderName,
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
            unreadCount = if (isKakaoTalk) notification.number else 0,
            thread = chatRoom.thread,
        )
    }

    /** The name of the room the notification is for, and whether it is a group chat. */
    protected open fun resolveRoom(
        sbn       : StatusBarNotification,
        extras    : Bundle,
        senderName: String,
        rankingMap: NotificationListenerService.RankingMap?
    ): Pair<String, Boolean> {
        val room = extras.getString(NotificationCompat.EXTRA_SUB_TEXT)
            ?: extras.getString(NotificationCompat.EXTRA_SUMMARY_TEXT)
            ?: senderName
        return room to (room != senderName)
    }
}
