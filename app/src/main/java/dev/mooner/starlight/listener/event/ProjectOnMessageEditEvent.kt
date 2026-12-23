/*
 * ProjectOnMessageEditEvent.kt created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.listener.event

import dev.mooner.starlight.plugincore.chat.EditedMessage
import dev.mooner.starlight.plugincore.language.CodeGenerator
import dev.mooner.starlight.plugincore.project.event.ProjectEvent
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate

/**
 * A KakaoTalk message was edited; calls the script's `onMessageEdited(event)`.
 *
 * `onMessage` isn't called again for it. StarLight notices an edit only while the message is still in the room's
 * notification: not after the room was read or a bot replied to it. Called on the project's workers, in projects that
 * are compiled and on.
 *
 * @param event The edited message: its new and previous text, sender, room and chat log ID. Its `room` is
 *   `null` when no message from that room has arrived since StarLight started.
 * @see guide:events#edited-and-deleted-messages
 * @since 1.3.0
 */
class ProjectOnMessageEditEvent: ProjectEvent() {

    override val id: String = "edit"

    override val name: String = "기본 메세지 수정 이벤트"

    override val description: String = translate {
        Locale.ENGLISH { "When a KakaoTalk message that is still in its notification is edited" }
        Locale.KOREAN  { "카카오톡에서 아직 알림에 있는 메시지가 수정됐을 때" }
    }

    override val functionName: String = "onMessageEdited"

    override val argTypes: Array<CodeGenerator.Argument<*>> =
        arrayOf("event" typedAs EditedMessage::class)
}
