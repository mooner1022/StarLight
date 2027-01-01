/*
 * MessageDeduper.kt created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.listener

/**
 * Tells a message that was delivered again from a new one. KakaoTalk gives each message a chat log id, and a message
 * may come back after later ones, as when those are deleted; so the ids of each notification's latest messages are
 * kept. Other messengers have none, which reads as [NO_ID] for every message, so theirs are told apart by the
 * notification's key and the time it was posted: the same notification handed over twice has both, a new message has a
 * new time.
 */
internal class MessageDeduper {

    /**
     * The chat log id of the last message taken, [NO_ID] if it had none, [NONE] before any or after [reset]. Its
     * notification going away may mean that the message was deleted.
     */
    var lastChatLogId: Long = NONE
        private set
    private var lastKey: String? = null
    private var lastPostTime: Long = NONE

    /** The ids taken from each notification, by its key; the one used longest ago is first, and goes first. */
    private val taken = object : LinkedHashMap<String, LinkedHashSet<Long>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LinkedHashSet<Long>>) = size > MAX_KEYS
    }

    /** Whether this message was taken before. If not, it is remembered as the last. */
    @Synchronized
    fun isRepeat(chatLogId: Long, key: String, postTime: Long): Boolean {
        val repeat = if (chatLogId != NO_ID)
            !take(chatLogId, key)
        else
            lastChatLogId == NO_ID && key == lastKey && postTime == lastPostTime
        if (!repeat) {
            lastChatLogId = chatLogId
            lastKey = key
            lastPostTime = postTime
        }
        return repeat
    }

    /** Remembers a message that isn't new though it wasn't taken here, so that it doesn't count as new later. */
    @Synchronized
    fun skip(chatLogId: Long, key: String) {
        if (chatLogId != NO_ID)
            take(chatLogId, key)
    }

    /** The message [deleted] is gone, which leaves [chatLogId] as the last one if it was the last. */
    @Synchronized
    fun replaceLast(deleted: Long, chatLogId: Long) {
        if (lastChatLogId == deleted)
            lastChatLogId = chatLogId
    }

    /** Forgets which message was the last. Messages with an id that were taken stay known. */
    @Synchronized
    fun reset() {
        lastChatLogId = NONE
        lastKey = null
        lastPostTime = NONE
    }

    /** Whether [chatLogId] is new to [key], which knows it from now on. */
    private fun take(chatLogId: Long, key: String): Boolean {
        val ids = taken.getOrPut(key, ::LinkedHashSet)
        if (!ids.add(chatLogId)) return false
        if (ids.size > MAX_IDS)
            ids.remove(ids.first())
        return true
    }

    companion object {
        /** What a notification without a chat log id gives. */
        const val NO_ID = 0L
        private const val NONE = -1L

        /** More than a notification holds, as only those it holds can come back. */
        private const val MAX_IDS = 64
        private const val MAX_KEYS = 512
    }
}
