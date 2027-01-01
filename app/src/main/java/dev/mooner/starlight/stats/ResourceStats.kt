package dev.mooner.starlight.stats

import android.os.Process
import android.os.SystemClock
import dev.mooner.starlight.plugincore.Session
import dev.mooner.starlight.plugincore.project.Project
import dev.mooner.starlight.plugincore.project.ProjectID
import dev.mooner.starlight.stats.ResourceReadings.Companion.WINDOW_MINUTES
import dev.mooner.starlight.stats.ResourceReadings.Load
import dev.mooner.starlight.stats.ResourceReadings.Usage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.seconds

/** The readings of this app, taken now and then, and often while something collects [updates], as a widget does on screen. */
object ResourceStats : ResourceReadings {

    private const val MINUTE_MILLIS = 60_000L

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val isStarted = AtomicBoolean(false)

    private val cpuLedger = MinuteLedger<ProjectID>(WINDOW_MINUTES)
    private val appCpuLedger = MinuteLedger<Unit>(WINDOW_MINUTES)
    private val heapMinutes: ConcurrentHashMap<Long, Long> = ConcurrentHashMap()

    private val watchedInterval = 2.seconds
    private val idleInterval = 15.seconds

    private var lastReadMillis = Process.getStartElapsedRealtime()
    private var lastCpuMillis = 0L

    private val _updates = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    override val updates: SharedFlow<Unit>
        get() = _updates

    @Volatile
    override var load: Load = readLoad(emptyList())
        private set

    private val projects: List<Project>
        get() = if (Session.isInitComplete) Session.projectManager.getProjects() else emptyList()

    fun start() {
        if (!isStarted.compareAndSet(false, true))
            return
        scope.launch {
            _updates.subscriptionCount
                .map { if (it > 0) watchedInterval else idleInterval }
                .distinctUntilChanged()
                .collectLatest { interval ->
                    while (true) {
                        read()
                        delay(interval)
                    }
                }
        }
    }

    private val currentMinute: Long
        get() = System.currentTimeMillis() / MINUTE_MILLIS

    override fun usages(): List<Usage> {
        val minute = currentMinute
        return projects
            .map { Usage(it.info, cpuLedger.minutes(it.info.id, minute)) }
            .filter { it.total > 0 }
            .sortedByDescending(Usage::total)
    }

    override fun cpuHistory(): LongArray =
        appCpuLedger.minutes(Unit, currentMinute)

    override fun heapHistory(): List<Long?> {
        val minute = currentMinute
        return List(WINDOW_MINUTES) { index -> heapMinutes[minute - (WINDOW_MINUTES - 1 - index)] }
    }

    private fun read() {
        val minute = currentMinute
        val projects = projects
        for (project in projects)
            cpuLedger.read(project.info.id, project.cpuMillis(), minute)
        cpuLedger.retain(projects.mapTo(hashSetOf()) { it.info.id })
        appCpuLedger.read(Unit, Process.getElapsedCpuTime(), minute)

        load = readLoad(projects)
        heapMinutes[minute] = load.heapBytes
        heapMinutes.keys.removeAll { it <= minute - WINDOW_MINUTES }
        _updates.tryEmit(Unit)
    }

    private fun readLoad(projects: List<Project>): Load {
        val runtime = Runtime.getRuntime()
        val now = SystemClock.elapsedRealtime()
        val cpuMillis = Process.getElapsedCpuTime()
        val coreMillis = (now - lastReadMillis).coerceAtLeast(1) * runtime.availableProcessors()
        val cpu = (cpuMillis - lastCpuMillis).toFloat() / coreMillis
        lastReadMillis = now
        lastCpuMillis = cpuMillis
        return Load(
            cpu = cpu.coerceIn(0f, 1f),
            heapBytes = runtime.totalMemory() - runtime.freeMemory(),
            heapLimitBytes = runtime.maxMemory(),
            queuedEvents = projects.sumOf(Project::queuedEvents),
        )
    }
}
