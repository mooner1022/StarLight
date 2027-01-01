/*
 * RoundedRectDrawable.kt created by Minki Moon(mooner1022) on 25. 1. 17. 오후 11:33
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.ui.presets

import android.graphics.Outline
import android.graphics.drawable.PaintDrawable
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.widget.TextViewCompat
import dev.mooner.starlight.R
import dev.mooner.configdsl.R as SlR

class RoundedRectDrawable(color: Int, radius: Float) : PaintDrawable(color) {
  init {
    setCornerRadius(radius)
  }
}

/**
 * Where a row sits in a list card. The rows of one group are one card, but each is a view of its own in the
 * list, so every row takes the part of the card's shape that is its own: the first has the top corners, the last
 * the bottom ones, and one on its own has all four.
 */
enum class ListRowPosition {
    SINGLE, TOP, MIDDLE, BOTTOM;

    /** Whether the card's top edge, with its rounded corners, is this row's. */
    val hasTopEdge: Boolean
        get() = this == SINGLE || this == TOP

    /** Whether the card's bottom edge, with its rounded corners, is this row's. */
    val hasBottomEdge: Boolean
        get() = this == SINGLE || this == BOTTOM

    /** Whether another row follows this one in its card, so a hairline goes under it. */
    val hasNext: Boolean
        get() = !hasBottomEdge

    companion object {
        /** The position of the row at [index] in a card of [count] rows. */
        fun of(index: Int, count: Int): ListRowPosition = when {
            count <= 1         -> SINGLE
            index <= 0         -> TOP
            index >= count - 1 -> BOTTOM
            else               -> MIDDLE
        }
    }
}

/**
 * Gives the row its part of the card: the surface and the hairline of [position], and a clip to the card's rounded
 * corners, so a ripple or an open tray never spills past them.
 *
 * The hairline is a foreground, over the tray, and the clip is a rounded rectangle pushed past the flat edges of the
 * row, which works below API 33, where a clip to an arbitrary path doesn't.
 */
fun View.applyListRowPosition(position: ListRowPosition) {
    setBackgroundResource(when (position) {
        ListRowPosition.SINGLE -> R.drawable.bg_lists_row_single
        ListRowPosition.TOP    -> R.drawable.bg_lists_row_top
        ListRowPosition.MIDDLE -> R.drawable.bg_lists_row_middle
        ListRowPosition.BOTTOM -> R.drawable.bg_lists_row_bottom
    })
    foreground = AppCompatResources.getDrawable(context, when (position) {
        ListRowPosition.SINGLE -> R.drawable.bg_lists_stroke_single
        ListRowPosition.TOP    -> R.drawable.bg_lists_stroke_top
        ListRowPosition.MIDDLE -> R.drawable.bg_lists_stroke_middle
        ListRowPosition.BOTTOM -> R.drawable.bg_lists_stroke_bottom
    })
    val radius = resources.getDimension(SlR.dimen.sl_radius_md)
    outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            val top = if (position.hasTopEdge) 0f else -radius
            val bottom = view.height + if (position.hasBottomEdge) 0f else radius
            outline.setRoundRect(0, top.toInt(), view.width, bottom.toInt(), radius)
        }
    }
    clipToOutline = true
    invalidateOutline()
}

/**
 * Puts [icon] at the start of the text at [size] pixels (a button's icon is 18dp, not the 24dp of the drawable).
 * It takes the tint the text view's style gives its drawables.
 */
fun TextView.setStartIcon(@DrawableRes icon: Int, size: Int = resources.getDimensionPixelSize(SlR.dimen.sl_btn_icon)) {
    val drawable = AppCompatResources.getDrawable(context, icon)?.mutate()?.apply { setBounds(0, 0, size, size) }
    TextViewCompat.setCompoundDrawablesRelative(this, drawable, null, null, null)
}
