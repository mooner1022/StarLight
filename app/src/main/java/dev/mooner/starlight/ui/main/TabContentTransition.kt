package dev.mooner.starlight.ui.main

import android.view.View
import dev.mooner.starlight.R
import dev.mooner.configdsl.R as SlR

/**
 * How the content of a tab appears when a tab other than the next one is picked: the page is shown at once
 * and fades in as it rises a little into its place. With the system's animations off it only fades, more
 * quickly.
 */
class TabContentTransition(private val content: View) {

    /** Call right after the page has been changed; [content] is faded out and brought back in. */
    fun play() {
        val resources = content.resources
        val motion = NavMotion.isMotionEnabled
        content.animate().cancel()
        content.alpha = 0f
        content.translationY = if (motion) resources.getDimension(R.dimen.shell_content_rise) else 0f
        content.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(resources.getInteger(if (motion) R.integer.shell_dur_content else SlR.integer.sl_dur_reduced).toLong())
            .setInterpolator(NavMotion.easeOut)
            .start()
    }
}
