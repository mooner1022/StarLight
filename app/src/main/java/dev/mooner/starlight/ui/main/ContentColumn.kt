package dev.mooner.starlight.ui.main

import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2

/**
 * Keeps the content of the pages in a column no wider than [maxWidth], centered, when the window is wider.
 *
 * It is done at the pages' own containers, which are the children of the pager's list: each is padded at its
 * sides by the room that is left over, so the pager and the fragments are not touched, and a page slides as wide
 * as it is. The page [fullWidthPage] is left as wide as the window.
 *
 * [onChanged] is called when the room at the sides may have changed, which it does with the window and with the
 * width of the pager (a rail that opens takes some of it).
 */
class ContentColumn(
    private val pager: ViewPager2,
    private val maxWidth: Int,
    private val fullWidthPage: Int,
    private val onChanged: () -> Unit,
) {

    private val pages = pager.getChildAt(0) as RecyclerView

    /** The room at each side of the column on [page], in px: none when the page is as wide as the window. */
    fun insetFor(page: Int): Int =
        if (page == fullWidthPage) 0 else ((pages.width - maxWidth) / 2).coerceAtLeast(0)

    fun attach() {
        pages.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) = fit(view)
            override fun onChildViewDetachedFromWindow(view: View) = Unit
        })
        pager.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left != oldRight - oldLeft)
                refit()
        }
    }

    private fun refit() {
        for (index in 0 until pages.childCount)
            fit(pages.getChildAt(index))
        onChanged()
    }

    private fun fit(page: View) {
        val position = pages.getChildAdapterPosition(page)
        val inset = if (position == RecyclerView.NO_POSITION) 0 else insetFor(position)
        if (page.paddingLeft != inset || page.paddingRight != inset)
            page.setPadding(inset, page.paddingTop, inset, page.paddingBottom)
    }
}
