/*
 * NotificationHistory.kt created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.listener

/**
 * The messages each shown chat notification held last, to tell what changed when it is posted again.
 *
 * KakaoTalk keeps a room's unread messages in one notification. When one of several is deleted, it posts the
 * notification again without it, now for the message before; when one is edited, again with its new text. Neither is a
 * new message, though each looks like one by itself.
 */
internal class NotificationHistory {

    data class Entry(
        val chatLogId: Long,
        /** The text as the notification has it, marks included. */
        val text     : String,
        val sender   : String = "",
        val isComment: Boolean = false,
        /** Whether [text] is KakaoTalk's, in place of the message's own: one its Safebot hid, or whose new text isn't known yet. */
        val isStandIn: Boolean = false,
    )

    data class Edit(val before: Entry, val after: Entry)

    /**
     * What a notification posted again says of the messages it held before: [deleted] and [edited], the oldest first.
     *
     * @param changed The messages it held before, if there was any change to them, one [edited] doesn't tell included.
     */
    class Change(val deleted: List<Entry>, val edited: List<Edit>, private val changed: Set<Long>) {

        /** Whether [chatLogId] was there before a change to the notification's messages: not a message that just came. */
        fun isOld(chatLogId: Long): Boolean =
            chatLogId in changed
    }

    /** @property known The messages with the last text of their own, by ID: one that has only had a stand-in isn't in it. */
    private class Shown(val postTime: Long, val entries: List<Entry>, val known: Map<Long, Entry>)

    private val shown = HashMap<String, Shown>()

    /**
     * Notes that the notification [key], posted at [postTime], holds [entries], the oldest first, and gives what changed.
     *
     * @param isFull Whether it holds as many messages as a notification can, so that the oldest make room for new ones.
     */
    @Synchronized
    fun update(key: String, postTime: Long, entries: List<Entry>, isFull: Boolean): Change {
        val before = shown[key]
        // Noted out of order, as when the listener read the shown notifications while this one was on its way.
        if (before != null && postTime < before.postTime)
            return NOTHING
        val known = known(entries, before)
        if (entries.isEmpty())
            shown.remove(key)
        else
            shown[key] = Shown(postTime, entries, known)
        if (before == null)
            return NOTHING

        val now = entries.associateBy { it.chatLogId }
        val firstKept = before.entries.indexOfFirst { it.chatLogId in now }
        // None is left: a new notification, not the old one with messages gone.
        if (firstKept < 0)
            return NOTHING
        val deleted = before.entries.filterIndexed { index, entry ->
            entry.chatLogId !in now && !(isFull && index < firstKept)
        }
        val hasNewText = before.entries.any { entry -> now[entry.chatLogId].let { it != null && it.text != entry.text } }
        return Change(
            deleted = deleted.map { before.known[it.chatLogId] ?: it },
            edited = before.known.values.mapNotNull { entry ->
                known[entry.chatLogId]?.takeIf { it.text != entry.text }?.let { Edit(entry, it) }
            },
            changed = if (deleted.isNotEmpty() || hasNewText)
                before.entries.mapTo(hashSetOf()) { it.chatLogId }
            else
                emptySet(),
        )
    }

    /** What is known of [entries]: of one that a stand-in hides now, what was known [before]. */
    private fun known(entries: List<Entry>, before: Shown? = null): Map<Long, Entry> =
        entries
            .mapNotNull { if (it.isStandIn) before?.known?.get(it.chatLogId) else it }
            .associateBy { it.chatLogId }

    /** Notes a notification that was already shown when the listener started, unless a post of it came in since. */
    @Synchronized
    fun restore(key: String, postTime: Long, entries: List<Entry>) {
        if (entries.isNotEmpty())
            shown.putIfAbsent(key, Shown(postTime, entries, known(entries)))
    }

    /** The notification [key] is gone. Returns how many messages it held, `0` when that isn't known. */
    @Synchronized
    fun forget(key: String): Int =
        shown.remove(key)?.entries?.size ?: 0

    companion object {

        /** How many messages Android keeps in a conversation's notification. */
        const val MAX_MESSAGES = 25

        private val NOTHING = Change(emptyList(), emptyList(), emptySet())
    }
}
