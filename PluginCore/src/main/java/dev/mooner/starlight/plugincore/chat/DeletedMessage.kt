package dev.mooner.starlight.plugincore.chat

/**
 * A message that was deleted, as `onMessageDeleted(event)` receives it.
 *
 * StarLight notices a deletion when KakaoTalk takes the message out of its notification, so only while the message is
 * still there. It may be an earlier message than the room's latest. Unlike [Message], the sender is only a name.
 *
 * @see guide:events#edited-and-deleted-messages
 */
data class DeletedMessage(
    /** The deleted message's text, from its notification. */
    val message: String,
    /** The name of the sender, as plain text rather than a [ChatSender]. */
    val sender: String,
    /**
     * The room the message was in, or `null` if StarLight doesn't know the room.
     *
     * StarLight learns rooms from the messages it receives while it runs. A known room can be sent to, as in
     * `onMessage`.
     */
    val room: ChatRoom?,
    /** The package name of the messenger: `com.kakao.talk`, as StarLight only watches KakaoTalk for deletions. */
    val packageName: String,
    /** The deleted message's ID, the same `chatLogId` its `onMessage` event had. */
    val chatLogId: Long
)