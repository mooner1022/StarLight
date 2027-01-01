/*
 * KakaoText.kt created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.listener.specs

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import dev.mooner.starlight.PACKAGE_KAKAO_TALK
import dev.mooner.starlight.plugincore.logger.LoggerFactory
import java.util.Locale

private val LOG = LoggerFactory.logger {  }

/** A message's text without what KakaoTalk put before it, and what that said. */
internal data class MarkedText(
    val text       : String,
    val mentionsMe : Boolean = false,
    val mentionsAll: Boolean = false,
)

/** What KakaoTalk itself writes into a chat notification, in one language. */
internal data class KakaoText(
    /** Marks a comment, in brackets KakaoTalk adds: `댓글`. */
    val comment   : String?,
    /** Marks a message that mentions everyone, in brackets KakaoTalk adds: `모두를 멘션`. */
    val mentionAll: String?,
    /** Marks a message that mentions the account, brackets included: `[나를 멘션]`. */
    val mentionMe : String?,
    /** Stands in for every message when KakaoTalk is set to keep their text out of notifications: `새로운 메시지가 있습니다.` */
    val hidden    : String? = null,
    /** Stand in for the new text of a message KakaoTalk changed: hidden by its Safebot, or not known yet. */
    val changed   : Set<String> = emptySet(),
) {

    /**
     * Takes the marks off [text], or `null` when it doesn't start as KakaoTalk 26.9.1 writes them: the comment's, then
     * everyone's, each with a space after it, then the account's without one, and a space after them all.
     */
    private fun unmark(text: String, isComment: Boolean): MarkedText? {
        var at = 0
        fun take(mark: String?): Boolean {
            if (mark.isNullOrEmpty() || !text.startsWith(mark, at)) return false
            at += mark.length
            return true
        }
        // Whether it is a comment is known from the notification, so one that lacks the mark is in another language.
        if (isComment && !take(comment?.let { "[$it] " })) return null
        val mentionsAll = take(mentionAll?.let { "[$it] " })
        val mentionsMe = take(mentionMe)
        if (at == 0 || !take(" ")) return null
        return MarkedText(text.substring(at), mentionsMe, mentionsAll)
    }

    companion object {

        /** [text] without the marks of whichever of [languages] it has, or as it is when it has none. */
        fun unmark(text: String, isComment: Boolean, languages: List<KakaoText>): MarkedText =
            languages.firstNotNullOfOrNull { it.unmark(text, isComment) } ?: MarkedText(text)

        /** Whether [text] is what KakaoTalk shows for a message it is set to keep the text of to itself. */
        fun isHidden(text: String, languages: List<KakaoText>): Boolean =
            languages.any { it.hidden == text }

        /** Whether [text], the new one of a changed message, is KakaoTalk's rather than what someone edited it to. */
        fun isStandIn(text: String, languages: List<KakaoText>): Boolean =
            languages.any { text == it.hidden || text in it.changed }

        private var loadedFor: Any? = null
        private var loaded: List<KakaoText> = emptyList()

        /**
         * KakaoTalk's own strings, in the languages it may be showing: the device's, and Korean and English, for one set
         * to another language than the device. Read again when KakaoTalk is updated or the device's languages change.
         * Empty when KakaoTalk isn't installed or no longer has them.
         */
        @Synchronized
        fun of(context: Context): List<KakaoText> {
            val source = try {
                context.packageManager.getApplicationInfo(PACKAGE_KAKAO_TALK, 0).sourceDir
            } catch (_: Exception) {
                return emptyList()
            }
            val locales = LinkedHashSet<Locale>()
            for (list in listOf(Resources.getSystem().configuration.locales, LocaleList.getDefault()))
                for (i in 0 until list.size())
                    locales += list[i]
            locales += Locale.KOREAN
            locales += Locale.ENGLISH

            val key = source to locales
            if (key == loadedFor) return loaded
            loaded = try {
                val kakao = context.createPackageContext(PACKAGE_KAKAO_TALK, 0)
                locales.map { read(kakao, it) }.distinct()
            } catch (e: Exception) {
                LOG.debug { "Couldn't read KakaoTalk's strings, so its marks stay in the messages: $e" }
                emptyList()
            }
            loadedFor = key
            return loaded
        }

        private fun read(kakao: Context, locale: Locale): KakaoText {
            val resources = kakao.createConfigurationContext(Configuration().apply { setLocale(locale) }).resources
            fun string(name: String): String? =
                resources.getIdentifier(name, "string", PACKAGE_KAKAO_TALK)
                    .takeIf { it != 0 }
                    ?.let(resources::getString)
                    ?.takeIf(String::isNotBlank)
            return KakaoText(
                comment = string("thread_reply"),
                mentionAll = string("all_mention_notification_message"),
                mentionMe = string("my_mention_notification_message"),
                hidden = string("message_for_notification_new_message_without_message"),
                changed = setOfNotNull(
                    string("fcm_notification_for_modify"),
                    string("safe_bot_blind_message"),
                ),
            )
        }
    }
}
