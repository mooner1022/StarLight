/*
 * ParserSpecPolicy.kt created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.listener.specs

import android.os.Build
import android.os.Bundle
import dev.mooner.starlight.PACKAGE_KAKAO_TALK
import dev.mooner.starlight.plugincore.version.Version

/** Which parser spec reads KakaoTalk's chat notifications on a device. */
object ParserSpecPolicy {

    const val DEFAULT               = "default"
    const val ANDROID_R             = "android_r"
    const val CONVERSATION_SHORTCUT = "kakao_26_7"

    /**
     * The first KakaoTalk version whose chat notifications no longer carry the room name:
     * 26.6.3 still sets it as the sub text, 26.7.0 leaves it to the conversation shortcut.
     */
    val ROOM_NAME_LEFT_NOTIFICATION = Version(26, 7, 0)

    /**
     * The ID of the spec for Android [sdkInt] and [kakaoTalkVersion], null when it is unknown.
     * An unknown version gets the newest spec, which still reads what the older one does.
     */
    fun specIdFor(sdkInt: Int, kakaoTalkVersion: Version?): String = when {
        sdkInt < Build.VERSION_CODES.R ->
            DEFAULT
        kakaoTalkVersion != null && kakaoTalkVersion < ROOM_NAME_LEFT_NOTIFICATION ->
            ANDROID_R
        else ->
            CONVERSATION_SHORTCUT
    }

    /**
     * The room ID in the [tag] of a KakaoTalk chat notification. From KakaoTalk 26.10.0 on, the tag is the receiving
     * account's ID and the room's joined by `_` (`423005562_18452224509561830` is the room `18452224509561830`); an
     * older tag is the room's ID alone, and stays as it is. The format tells them apart, so every spec reads both.
     * Rooms keep the ID they had, which is what the API2 `channelId`, rooms scripts saved and KakaoTalk's share screen
     * take.
     */
    fun roomIdOf(tag: String): String =
        ACCOUNT_TAG.matchEntire(tag)?.groupValues?.get(2) ?: tag

    /** The room ID of a chat notification from [packageName] tagged [tag]: KakaoTalk's by [roomIdOf], another's as it is. */
    fun roomIdOf(packageName: String, tag: String): String =
        if (packageName == PACKAGE_KAKAO_TALK) roomIdOf(tag) else tag

    /**
     * Whether the room [roomId] of [packageName] is a KakaoTalk open chat. KakaoTalk 26.9.1 tells its own open chats by
     * this range of IDs. The notification's flags don't do: the bit that is off for open chats is off for some other
     * messages too.
     */
    fun isOpenChat(packageName: String, roomId: String): Boolean =
        packageName == PACKAGE_KAKAO_TALK && roomId.toLongOrNull()?.let { it in OPEN_CHAT_IDS } == true

    private val OPEN_CHAT_IDS = (1L shl 54) until (1L shl 55)

    /** The extra of a KakaoTalk chat notification, and of each message in it, that holds the message's ID, a Long. */
    const val EXTRA_CHAT_LOG_ID = "chatLogId"

    /** The extra of a KakaoTalk chat notification that holds its flags, an Int. */
    const val EXTRA_FLAGS = "flags"

    /** The extra of a KakaoTalk chat notification that holds the ID of the message's thread, a Long; `0` for none. */
    const val EXTRA_THREAD_ID = "threadId"

    /**
     * The ID of the thread a reply through a chat notification from [packageName] would comment in, or `null` when it
     * would go to the chat room, from the notification's [EXTRA_FLAGS] and [EXTRA_THREAD_ID].
     *
     * The flag alone decides: KakaoTalk 26.9.1 makes it and the `is_chat_thread_notification` of the notification's
     * reply and read intents from the same value. A thread ID without the flag is a comment that shows in the chat
     * room too, whose reply goes to the room.
     */
    fun threadIdOf(packageName: String, flags: Int, threadId: Long): String? =
        if (packageName == PACKAGE_KAKAO_TALK && flags and FLAG_THREAD != 0) threadId.toString() else null

    /** Whether [extras], a chat notification's from [packageName] or those of a message in it, are a comment's. */
    fun isComment(packageName: String, extras: Bundle): Boolean =
        threadIdOf(packageName, extras.getInt(EXTRA_FLAGS), extras.getLong(EXTRA_THREAD_ID)) != null

    /** The bit of [EXTRA_FLAGS] that says the notification's actions are for a thread. */
    private const val FLAG_THREAD = 2

    private val ACCOUNT_TAG = Regex("""(\d+)_(\d+)""")

    /** The first of [candidates] that names a room, or [senderName] as a 1:1 chat is named after its sender. */
    fun pickRoomName(senderName: String, vararg candidates: CharSequence?): String =
        candidates.firstNotNullOfOrNull { it?.toString()?.takeIf(String::isNotBlank) }
            ?: senderName
}
