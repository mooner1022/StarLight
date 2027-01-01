package dev.mooner.starlight.stats

/** Splits totals that only grow, one for each key, into what each of the last [window] minutes added to them. */
internal class MinuteLedger<K : Any>(private val window: Int) {

    private class Entry(var total: Long = 0) {
        val added: MutableMap<Long, Long> = hashMapOf()
    }

    private val entries: MutableMap<K, Entry> = hashMapOf()

    /** Takes in that the total of [key] is [total] at [minute]; one below the last started over, from nothing. */
    @Synchronized
    fun read(key: K, total: Long, minute: Long) {
        val entry = entries.getOrPut(key, ::Entry)
        val added = if (total < entry.total) total else total - entry.total
        entry.total = total
        entry.added.keys.removeAll { it <= minute - window }
        if (added > 0)
            entry.added.merge(minute, added, Long::plus)
    }

    /** What the minutes up to [minute] added for [key], oldest first. */
    @Synchronized
    fun minutes(key: K, minute: Long): LongArray {
        val added = entries[key]?.added
        return LongArray(window) { index -> added?.get(minute - (window - 1 - index)) ?: 0 }
    }

    /** Forgets every key that is not one of [keys]. */
    @Synchronized
    fun retain(keys: Set<K>) {
        entries.keys.retainAll(keys)
    }
}
