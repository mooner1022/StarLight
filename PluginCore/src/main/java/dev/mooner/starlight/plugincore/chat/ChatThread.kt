package dev.mooner.starlight.plugincore.chat

/**
 * The comments of one message in a chat room, which KakaoTalk calls a thread, as `event.thread` gives it.
 *
 * A message has one when a reply through its notification would become a comment. A script may keep it and send to it
 * later, as it may a room.
 *
 * ```js
 * export function onMessage(event) {
 *     if (event.message === "!ping")
 *         (event.thread ?? event.room).send("pong");
 * }
 * ```
 *
 * @since 1.3.0
 */
interface ChatThread {

    /** The thread's ID, as the messenger gives it: for KakaoTalk, a number as a string. */
    val id: String

    /**
     * Sends [message] as a comment in the thread. It doesn't show in the chat room itself.
     *
     * @param message The text to send. In NeonJS it must be a string: convert other values with `String(x)`, or the
     *   call throws a TypeError.
     * @return `true` when the comment was handed to the messenger, not that it was delivered; `false` when the
     *   messenger no longer takes comments through the notification.
     */
    fun send(message: String): Boolean

    /**
     * Marks the thread's comments as read in the messenger; the chat room's messages stay as they are.
     *
     * @return Whether the messenger took the request; `false` when its action is no longer available.
     */
    fun markAsRead(): Boolean
}
