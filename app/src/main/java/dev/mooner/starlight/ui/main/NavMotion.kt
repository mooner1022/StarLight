package dev.mooner.starlight.ui.main

import android.animation.ValueAnimator
import android.view.animation.Interpolator
import android.view.animation.PathInterpolator

/** The curves, and the one switch for motion, that the bar, the rail and the page change share. */
internal object NavMotion {

    /** cubic-bezier(0.22, 1, 0.36, 1): quick off the mark, with a long settle. The pill, the glide and the rail's width. */
    val decelerate: Interpolator = PathInterpolator(0.22f, 1f, 0.36f, 1f)

    /** cubic-bezier(0.2, 0.8, 0.2, 1): the quicker curve of a press and of a fade. */
    val easeOut: Interpolator = PathInterpolator(0.2f, 0.8f, 0.2f, 1f)

    /** False when the system has animations turned off: nothing moves or changes size then, a change only fades. */
    val isMotionEnabled: Boolean
        get() = ValueAnimator.areAnimatorsEnabled()
}

internal fun lerp(from: Float, to: Float, fraction: Float): Float =
    from + (to - from) * fraction
