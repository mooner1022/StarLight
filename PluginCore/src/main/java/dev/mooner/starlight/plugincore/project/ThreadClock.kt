/*
 * ThreadClock.kt created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.plugincore.project

import android.os.Debug
import android.os.Process
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.util.concurrent.TimeUnit

/** How long the app's threads have been on the CPU, in nanoseconds. */
internal interface ThreadClock {

    /** The id of the calling thread, for [nanosOf]. */
    fun currentId(): Int

    /** The time of the calling thread. */
    fun currentNanos(): Long

    /** The time of the thread [id], whichever thread asks; null when it has ended or can't be read. */
    fun nanosOf(id: Int): Long?

    /** Measures nothing, as where there is no Android. */
    object None : ThreadClock {
        override fun currentId(): Int = 0
        override fun currentNanos(): Long = 0
        override fun nanosOf(id: Int): Long? = null
    }

    object System : ThreadClock {

        private val tickNanos: Long by lazy {
            TimeUnit.SECONDS.toNanos(1) / Os.sysconf(OsConstants._SC_CLK_TCK)
        }

        override fun currentId(): Int =
            Process.myTid()

        override fun currentNanos(): Long =
            Debug.threadCpuTimeNanos()

        /** Android tells only a thread's own time, so another's is read from the kernel: coarser, in ticks of 10ms. */
        override fun nanosOf(id: Int): Long? =
            try {
                // The fields after the thread's name, which is in parentheses and may hold spaces.
                val fields = File("/proc/self/task/$id/stat").readText().substringAfterLast(") ").split(' ')
                (fields[USER_TICKS].toLong() + fields[SYSTEM_TICKS].toLong()) * tickNanos
            } catch (_: Exception) {
                null
            }

        private const val USER_TICKS = 11
        private const val SYSTEM_TICKS = 12
    }
}
