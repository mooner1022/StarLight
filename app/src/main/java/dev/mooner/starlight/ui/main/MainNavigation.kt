package dev.mooner.starlight.ui.main

import android.content.Context
import android.graphics.drawable.Drawable
import android.view.MenuInflater
import android.view.View
import android.widget.PopupMenu
import androidx.annotation.MenuRes

/**
 * What the main screen asks of its navigation, whether that is the bottom bar of a narrow window or the rail
 * of a wide one.
 */
interface MainNavigation {

    /** The id of the open tab, or [android.view.View.NO_ID] while none is. */
    val selectedItemId: Int

    /**
     * Called with the id of a tab the user picks. Picking the open tab again is not a change and doesn't call it,
     * and nor does [selectItem].
     */
    var onItemSelected: ((id: Int) -> Unit)?

    /** Opens the tab with this [id]. The bar or the rail moves to it at once when it isn't on screen yet. */
    fun selectItem(id: Int)

    /** Shows on the tab with this [id] that [count] things in it wait for the user; 0 for none. */
    fun setBadge(id: Int, count: Int)
}

/**
 * A tab as its menu gives it: its [id], its full [title] (read aloud, and the rail's label) and the shorter
 * [label] that the bottom bar shows, which is the same unless the menu has a condensed title.
 */
internal class NavItem(
    val id: Int,
    val title: CharSequence,
    val label: CharSequence,
    val icon: Drawable,
)

/** The visible items of the menu [menuRes] that have an icon, in order. */
internal fun Context.loadNavItems(@MenuRes menuRes: Int): List<NavItem> {
    val menu = PopupMenu(this, View(this)).menu
    MenuInflater(this).inflate(menuRes, menu)
    val items = ArrayList<NavItem>(menu.size())
    for (index in 0 until menu.size()) {
        val entry = menu.getItem(index)
        val icon = entry.icon ?: continue
        if (!entry.isVisible)
            continue
        val title = entry.title ?: ""
        items += NavItem(entry.itemId, title, entry.titleCondensed ?: title, icon.mutate())
    }
    return items
}
