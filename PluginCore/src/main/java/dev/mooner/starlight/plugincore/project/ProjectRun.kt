/*
 * ProjectRun.kt created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.plugincore.project

/**
 * One stretch of a project's code on one of its workers: an event function, a timer's callback, what runs after an
 * `await`. What [Project.recentRuns] lists for the app's widgets; not for plugins.
 *
 * @property label The called function's name, or what the run is for, as `setTimeout`; null when not known.
 * @property isRunning Whether it still holds its worker, so that [durationMillis] is how long it has so far.
 * @property isSlow Whether it ran past the time after which the project's settings have StarLight warn about it.
 * @since 1.3.0
 * @suppress
 */
class ProjectRun internal constructor(
    val label: String?,
    val startMillis: Long,
    val durationMillis: Long,
    val isRunning: Boolean,
    val isSlow: Boolean,
)
