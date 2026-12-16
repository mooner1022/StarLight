package dev.mooner.starlight.ui.common

import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.RecyclerView

/**
 * A page that stays where it was scrolled to while a field on it has focus.
 *
 * A list that is laid out again takes its rows off and puts them back, and the row that holds the focused view asks,
 * as it is put back, for the focus it has already. [NestedScrollView] answers every such request by scrolling to the
 * focused view. So on a page with a row that changes by itself, as a status row does every second, the page went back
 * to the field being typed in each time it was scrolled away from it.
 *
 * A request made while a list is being laid out, by the view this page has as its focused one already, is left
 * unanswered. One made when the focus does move is answered as before.
 */
class SteadyScrollView : NestedScrollView {

    constructor(context: Context) : super(context)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(context, attrs, defStyleAttr)

    override fun requestChildFocus(child: View, focused: View) {
        // Nothing is lost by not passing it on: the focus is where it was, and everything above knows it is. A row
        // that takes the focus as it is drawn is another matter: the way down to it isn't known here yet.
        if (focused === findFocus() && isPutBackByAList(focused))
            return
        super.requestChildFocus(child, focused)
    }

    private fun isPutBackByAList(focused: View): Boolean {
        var parent = focused.parent
        while (parent != null && parent !== this) {
            if (parent is RecyclerView && parent.isComputingLayout)
                return true
            parent = parent.parent
        }
        return false
    }
}
