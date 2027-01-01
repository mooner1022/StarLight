package dev.mooner.starlight.ui.main

import android.graphics.Canvas
import android.view.View
import dev.mooner.starlight.R
import dev.mooner.starlight.ui.presets.CountBadge
import kotlin.math.roundToInt

/** How many things in the tab of [item] wait for the user, on the corner of the icon that [tab] draws. */
internal class NavBadge(private val tab: View, private val item: NavItem) {

    private val badge = CountBadge(tab.context)

    var count: Int by badge::count
        private set

    fun show(count: Int) {
        if (count == this.count)
            return
        this.count = count
        tab.contentDescription = if (count == 0)
            item.title
        else
            "${item.title}, ${tab.resources.getQuantityString(R.plurals.logs_problems, count, count)}"
        tab.invalidate()
    }

    /**
     * Draws it on the icon that is [iconSize] wide, from [iconLeft] and centered on [centerY]. It fades with
     * [selection], how much of the tab is the open one: the tab itself tells of what waits in it.
     */
    fun draw(canvas: Canvas, iconLeft: Float, centerY: Float, iconSize: Float, selection: Float) {
        if (count == 0 || selection >= 1f)
            return
        badge.alpha = (0xFF * (1f - selection.coerceAtLeast(0f))).roundToInt()
        val left = (iconLeft + iconSize * OVERLAP).roundToInt()
        val bottom = (centerY - iconSize / 2f + iconSize * (1f - OVERLAP)).roundToInt()
        badge.setBounds(left, bottom - badge.intrinsicHeight, left + badge.intrinsicWidth, bottom)
        badge.draw(canvas)
    }

    private companion object {
        /** How far into the icon it starts: it covers only the icon's corner. */
        const val OVERLAP = 0.58f
    }
}
