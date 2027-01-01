/*
 * ProjectOnMessageDeleteEvent.kt created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.listener.event

import dev.mooner.starlight.plugincore.chat.DeletedMessage
import dev.mooner.starlight.plugincore.language.CodeGenerator
import dev.mooner.starlight.plugincore.project.event.ProjectEvent
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate

/**
 * A KakaoTalk message was deleted, or hidden by an open chat's manager; calls the script's `onMessageDeleted(event)`.
 *
 * StarLight notices a deletion only while the message is still in the room's notification: not after the room was read
 * or a bot replied to it. One of several messages is taken out of the notification, which is certain. When it was the
 * only one, KakaoTalk removes the whole notification, and someone reading the room on this device looks the same. That
 * counts only for the latest message StarLight received from any room, not after a bot has sent to any KakaoTalk room
 * since, and not for a few seconds after StarLight had the room read, by "mark as read" or by a share that opens it.
 * Called on the project's workers, in projects that are compiled and on.
 *
 * @param event The deleted message: its text, sender's name, room and chat log ID. Its `room` is `null` when no
 *   message from that room has arrived since StarLight started.
 * @see guide:events#edited-and-deleted-messages
 */
class ProjectOnMessageDeleteEvent: ProjectEvent() {

    override val id: String = "delete"

    override val name: String = "기본 메세지 삭제 이벤트"

    override val description: String = translate {
        Locale.ENGLISH { "When a KakaoTalk message that is still in its notification is deleted" }
        Locale.KOREAN  { "카카오톡에서 아직 알림에 있는 메시지가 삭제됐을 때" }
    }

    override val functionName: String = "onMessageDeleted"

    override val argTypes: Array<CodeGenerator.Argument<*>> =
        arrayOf("event" typedAs DeletedMessage::class)
}