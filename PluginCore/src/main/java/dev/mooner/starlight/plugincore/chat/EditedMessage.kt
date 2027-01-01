package dev.mooner.starlight.plugincore.chat

/**
 * A message that was edited, as `onMessageEdited(event)` receives it.
 *
 * StarLight notices an edit when KakaoTalk changes the message in its notification, so only while the message is still
 * there: once the room is read or a bot has replied to it, edits aren't seen. It may be an earlier message than the
 * room's latest, and one that came before StarLight started, which no `onMessage` was called for.
 *
 * @see guide:events#edited-and-deleted-messages
 * @since 1.3.0
 */
class EditedMessage(
    /** The message's new text. */
    val message: String,
    /** The text it had before. */
    val previousMessage: String,
    /** Who sent the message, and edited it: name, ID and profile picture, as in `onMessage`. */
    val sender: ChatSender,
    /**
     * The room the message is in, or `null` if StarLight doesn't know the room.
     *
     * StarLight learns rooms from the messages it receives while it runs. A known room can be sent to, as in
     * `onMessage`.
     */
    val room: ChatRoom?,
    /** The package name of the messenger: `com.kakao.talk`, as StarLight only watches KakaoTalk for edits. */
    val packageName: String,
    /** The message's ID, the same `chatLogId` its `onMessage` event had; an edit doesn't change it. */
    val chatLogId: Long,
) {

    override fun toString(): String =
        "EditedMessage(message=$message, previousMessage=$previousMessage, sender=${sender.name}, room=$room, chatLogId=$chatLogId)"
}
