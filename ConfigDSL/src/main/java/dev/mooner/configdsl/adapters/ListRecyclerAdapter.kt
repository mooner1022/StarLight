/*
 * ListRecyclerAdapter.kt created by Minki Moon(mooner1022) on 2/17/24, 4:11 PM
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.configdsl.adapters

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import dev.mooner.configdsl.ConfigDSL
import dev.mooner.configdsl.ConfigOption
import dev.mooner.configdsl.R
import dev.mooner.configdsl.options.OnDrawBlock
import dev.mooner.configdsl.options.OnInflateBlock
import kotlinx.serialization.json.JsonObject
import java.util.*

/**
 * The list a form's options are shown in, over a sheet. Groups drawn in it know they are on a sheet, which is the
 * L1 surface itself, and step down a level.
 */
internal class FormRecyclerView(context: Context): RecyclerView(context) {

    init {
        overScrollMode = OVER_SCROLL_NEVER
        isNestedScrollingEnabled = false
    }
}

class ListRecyclerAdapter(
    val onDrawBlock    : OnDrawBlock,
    val onInflateBlock : OnInflateBlock,
    val structure      : List<ConfigOption<*, *>>,
    val data           : MutableList<JsonObject>,
    val onValueChangedListener: (data: MutableList<JsonObject>) -> Unit
): RecyclerView.Adapter<ListRecyclerAdapter.ListViewHolder>() {

    private var isEnabled: Boolean = true

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ListViewHolder {
        val view = LayoutInflater
            .from(parent.context)
            .inflate(R.layout.config_custom, parent, false)
        // The item's own view is the container: what the block fills, as it always has been.
        onInflateBlock(view.findViewById(R.id.container))
        return ListViewHolder(view)
    }

    override fun getItemCount(): Int =
        data.size

    override fun getItemViewType(position: Int): Int = 0

    override fun onBindViewHolder(holder: ListViewHolder, position: Int) {
        onDrawBlock(holder.container, data[position])
        holder.remove.setOnClickListener { holder.onTap(::removeData) }
        holder.container.setOnClickListener { holder.onTap { editData(holder.itemView.context, it) } }
    }

    /** Runs [action] with where the item is now: removing or moving another doesn't bind it again. */
    private inline fun ListViewHolder.onTap(action: (position: Int) -> Unit) {
        if (isEnabled)
            bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }?.let(action)
    }

    private fun editData(context: Context, position: Int) {
        val recycler = FormRecyclerView(context)
        val cloned = data[position].toMutableMap()
        val configAdapter = ConfigAdapter.Builder(context) {
            bind(recycler)
            configData(mutableMapOf("list_structure" to cloned))
            buildStruct {
                category {
                    id = "list_structure"
                    items = structure
                }
            }
            onValueUpdated { _, id, _, jsonData ->
                cloned[id] = jsonData
            }
        }.build()

        ConfigDSL.dialogProvider.form(
            context = context,
            title = context.getString(R.string.edit),
            content = recycler,
            onConfirm = {
                data[position] = JsonObject(cloned)
                notifyItemChanged(position)
                onValueChangedListener(data)
            },
            onDismiss = configAdapter::destroy,
        )
    }

    fun setEnabled(enabled: Boolean) {
        isEnabled = enabled
    }

    fun removeData(position: Int) {
        data.removeAt(position)
        notifyItemRemoved(position)
        onValueChangedListener(data)
    }

    fun swapData(fromPos: Int, toPos: Int) {
        Collections.swap(data, fromPos, toPos)
        notifyItemMoved(fromPos, toPos)
        onValueChangedListener(data)
    }

    inner class ListViewHolder(itemView: View): RecyclerView.ViewHolder(itemView) {
        var container: FrameLayout = itemView.findViewById(R.id.container)
        internal val remove: View = itemView.findViewById(R.id.remove)
    }
}