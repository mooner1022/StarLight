package dev.mooner.starlight.ui.widget.resource

import dev.mooner.starlight.plugincore.project.ProjectInfo
import dev.mooner.starlight.stats.ResourceReadings
import dev.mooner.starlight.stats.ResourceReadings.Companion.WINDOW_MINUTES
import dev.mooner.starlight.stats.ResourceReadings.Load
import dev.mooner.starlight.stats.ResourceReadings.Usage
import dev.mooner.starlight.ui.widget.SampleProjects
import dev.mooner.starlight.ui.widget.chart.RunTimelineView.Lane
import dev.mooner.starlight.ui.widget.chart.RunTimelineView.Mark
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.math.exp
import kotlin.random.Random

/** Made-up readings, which show what a widget looks like where it is picked. */
internal object SampleReadings : ResourceReadings {

    /** Some [base] ms of CPU time a minute, and more around each of [peaks]: a minute and the ms on top. */
    private class Sample(val project: ProjectInfo, val base: Int, vararg val peaks: Pair<Int, Int>)

    private const val SEED = 7
    private const val MEGABYTE = 1024L * 1024
    private const val LONG_RUN_MILLIS = 14_000L

    private val samples: List<Sample>
        get() = listOf(
            Sample(SampleProjects.attendance, base = 50, 23 to 620, 50 to 300),
            Sample(SampleProjects.translator, base = 50, 14 to 60, 52 to 130),
            Sample(SampleProjects.weather, base = 24, 8 to 110, 38 to 90, 58 to 80),
            Sample(SampleProjects.wordChain, base = 10, 32 to 150, 41 to 170),
            Sample(SampleProjects.notices, base = 6, 20 to 20),
        )

    override val updates: Flow<Unit> = emptyFlow()

    override val load: Load =
        Load(cpu = 0.38f, heapBytes = 142 * MEGABYTE, heapLimitBytes = 256 * MEGABYTE, queuedEvents = 12)

    override fun usages(): List<Usage> =
        samples.map { Usage(it.project, minutesOf(it)) }.sortedByDescending(Usage::total)

    override fun cpuHistory(): LongArray =
        usages().sumByMinute()

    /** A heap that fills up and is collected now and then. */
    override fun heapHistory(): List<Long?> =
        List(WINDOW_MINUTES) { minute -> (122 + minute * 7 % 97 * 0.3f).toLong() * MEGABYTE }

    /** What the projects ran in the minute before [now], the last of them still busy with one run. */
    fun lanes(now: Long): List<Lane> {
        val random = Random(SEED)
        return samples.take(4).mapIndexed { index, sample ->
            val runs = List(4 + index) {
                Mark(now - random.nextLong(20_000, 58_000), random.nextLong(200, 2_400), isSlow = false, label = null)
            }
            val longRun = Mark(now - LONG_RUN_MILLIS, LONG_RUN_MILLIS, isSlow = true, label = runningFor(LONG_RUN_MILLIS))
            Lane(sample.project.name, if (index == 3) runs + longRun else runs)
        }
    }

    private fun minutesOf(sample: Sample): LongArray {
        val random = Random(SEED + sample.base)
        return LongArray(WINDOW_MINUTES) { minute ->
            val peaks = sample.peaks.sumOf { (at, height) -> height * exp(-(minute - at) * (minute - at) / 5.0) }
            (sample.base * random.nextDouble(0.5, 1.5) + peaks).toLong()
        }
    }
}
