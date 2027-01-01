package dev.mooner.starlight.stats

import dev.mooner.starlight.plugincore.project.ProjectInfo
import kotlinx.coroutines.flow.Flow

/** What the app and each project's code use: now, and by the minute for the last [WINDOW_MINUTES]. */
interface ResourceReadings {

    /** Told at every new reading. */
    val updates: Flow<Unit>

    /** What the app uses as of the last reading. */
    val load: Load

    /** The projects that used any CPU time in the window, the heaviest first. */
    fun usages(): List<Usage>

    /** The CPU time of the whole app, in milliseconds by the minute, oldest first. */
    fun cpuHistory(): LongArray

    /** The heap in use at the end of each minute, in bytes, oldest first; null for a minute without a reading. */
    fun heapHistory(): List<Long?>

    /** The CPU time that [project] used, in milliseconds by the minute, oldest first. */
    class Usage(val project: ProjectInfo, val minutes: LongArray) {
        val total: Long = minutes.sum()
    }

    /**
     * What the app uses at a reading.
     *
     * @property cpu The part of the time of every core that it was on the CPU since the reading before.
     */
    class Load(val cpu: Float, val heapBytes: Long, val heapLimitBytes: Long, val queuedEvents: Int) {
        val heap: Float = heapBytes.toFloat() / heapLimitBytes
    }

    companion object {
        const val WINDOW_MINUTES = 60
    }
}
