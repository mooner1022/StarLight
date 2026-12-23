package dev.mooner.starlight.plugincore.chat

import android.graphics.Bitmap

/**
 * A chat message that arrived, as `onMessage(event)` receives it: its text, sender and room.
 *
 * Reply in the same room with `event.room.send(text)`:
 *
 * ```js
 * export function onMessage(event) {
 *     if (event.message === "!ping")
 *         event.room.send("pong");
 * }
 * ```
 *
 * In Rhino the function is declared without `export`. Messages typed in the debug room arrive as this class too, with
 * `event.room.isDebugRoom()` true and a few values that differ from a messenger's. MessengerBot API2 listeners get the
 * same message, wrapped, as their `msg`.
 *
 * @see guide:testing#how-debug-messages-differ
 */
data class Message(
    /**
     * The message's text.
     *
     * KakaoTalk's notifications put marks before a comment or a mention, such as `[나를 멘션]`; they are not part of this
     * text, and [rawMessage] has them.
     */
    val message     : String,
    /**
     * The image the message's notification carries, such as a photo or an emoticon that was sent; `null` when there is
     * none.
     *
     * KakaoTalk puts a photo there only if it has it by the time it notifies, so a photo may come without it. A large
     * one is made smaller. Always `null` in the debug room. It can be passed as it is to `room.sendMedia` or `MediaSharer.send`.
     */
    val image       : Bitmap?,
    /** Who sent the message: name, ID and profile picture. */
    val sender      : ChatSender,
    /**
     * The room the message came from, and the one to reply to with `event.room.send(text)`.
     *
     * In the debug room, a room whose replies go back to the debug room.
     */
    val room        : ChatRoom,
    /**
     * The package name of the messenger app the message came from, such as `com.kakao.talk` for KakaoTalk.
     *
     * In the debug room, the app package set in its settings, `com.kakao.talk` by default. A plugin that brings
     * another messenger sets its own value.
     */
    val packageName : String,
    /**
     * Whether the message mentions the bot's account or everyone, as far as the messenger's notification shows.
     *
     * KakaoTalk only marks it in the text, so someone who types the same mark gets it too: don't grant anything by it.
     *
     * In the debug room screen, a message typed with `<@name>` counts as a mention and arrives with `@name` in its
     * text; messages from `send_debug_message` never do.
     */
    val hasMention  : Boolean,
    /**
     * The messenger's ID for this message, such as KakaoTalk's chat log ID; `0` when the notification has none.
     *
     * `-1` in the debug room. The deleted message given to `onMessageDeleted` carries the same ID. In NeonJS it is a
     * number, or a BigInt beyond 2^53; `String(event.chatLogId)` gives its digits either way.
     */
    val chatLogId   : Long,
) {

    /**
     * As the primary constructor, with what only some notifications tell.
     *
     * @since 1.3.0
     */
    constructor(
        message     : String,
        image       : Bitmap?,
        sender      : ChatSender,
        room        : ChatRoom,
        packageName : String,
        hasMention  : Boolean,
        chatLogId   : Long,
        rawMessage  : String,
        mentionsMe  : Boolean = false,
        mentionsAll : Boolean = false,
        unreadCount : Int = 0,
        thread      : ChatThread? = null,
    ): this(message, image, sender, room, packageName, hasMention, chatLogId) {
        this.rawMessage = rawMessage
        this.mentionsMe = mentionsMe
        this.mentionsAll = mentionsAll
        this.unreadCount = unreadCount
        this.thread = thread
    }

    /**
     * The text as the messenger's notification shows it, with the marks KakaoTalk puts before a comment or a mention:
     * `[댓글]`, `[모두를 멘션]`, `[나를 멘션]`, in KakaoTalk's language. The same as [message] for any other message.
     *
     * API2's `msg.content` and the `msg` of the legacy `response` are this text.
     *
     * @since 1.3.0
     */
    var rawMessage: String = message
        private set

    /**
     * Whether the message mentions the bot's account by name, as KakaoTalk marks it; `hasMention` is true then too.
     *
     * Someone who types the same mark, `[나를 멘션] `, gets it too: don't grant anything by it. In the debug room screen, a
     * message typed with `<@name>` has it, whatever the name.
     *
     * @since 1.3.0
     */
    var mentionsMe: Boolean = false
        private set

    /**
     * Whether the message mentions everyone in the room, as KakaoTalk marks it; `hasMention` is true then too.
     *
     * As with [mentionsMe], typing the mark gives it too. Always `false` in the debug room.
     *
     * @since 1.3.0
     */
    var mentionsAll: Boolean = false
        private set

    /**
     * How many unread messages the room had when this one arrived, this one included, as KakaoTalk counts them; `0` in
     * the debug room and for another messenger.
     *
     * @since 1.3.0
     */
    var unreadCount: Int = 0
        private set

    /**
     * The thread the message was written in when it is a comment, or `null` for an ordinary message.
     *
     * `event.thread.send(text)` comments there, while `event.room.send(text)` sends to the chat room. KakaoTalk only
     * notifies of comments in threads the bot's account takes part in, or that mention or answer it or hold one of its
     * keywords. Always `null` in the debug room.
     *
     * @since 1.3.0
     */
    var thread: ChatThread? = null
        private set
}