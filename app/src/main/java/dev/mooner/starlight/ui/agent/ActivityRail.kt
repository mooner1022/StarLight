package dev.mooner.starlight.ui.agent

import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import dev.mooner.starlight.R
import dev.mooner.configdsl.R as SlR

/**
 * The thin rail that joins the dots of the steps the agent took, one under another, into a timeline. It is drawn
 * over the list, not in the rows: whether a step has one above or below it changes as steps are folded and added,
 * without that row being bound again.
 */
internal class ActivityRail(private val adapter: ChatAdapter) : RecyclerView.ItemDecoration() {

    private val paint = Paint()
    private val location = IntArray(2)
    private val origin = IntArray(2)

    override fun onDraw(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        val density = parent.resources.displayMetrics.density
        paint.color = ContextCompat.getColor(parent.context, SlR.color.sl_line)
        val half = density / 2f
        val gap = GAP_DP * density
        parent.getLocationInWindow(origin)
        for (index in 0 until parent.childCount) {
            val child = parent.getChildAt(index)
            val position = parent.getChildAdapterPosition(child)
            if (position == RecyclerView.NO_POSITION || !adapter.isStep(position))
                continue
            val dot = child.findViewById<View>(R.id.dot) ?: continue
            dot.getLocationInWindow(location)
            val x = location[0] - origin[0] + dot.width / 2f
            val top = (location[1] - origin[1]).toFloat()
            if (adapter.isStep(position - 1))
                canvas.drawRect(x - half, child.top.toFloat(), x + half, top - gap, paint)
            if (adapter.isStep(position + 1))
                canvas.drawRect(x - half, top + dot.height + gap, x + half, child.bottom.toFloat(), paint)
        }
    }

    private companion object {
        /** Between a dot and the rail that leaves it. */
        const val GAP_DP = 4
    }
}
