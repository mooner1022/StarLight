package dev.mooner.starlight.ui.plugins

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.updateLayoutParams
import com.mikepenz.fastadapter.binding.AbstractBindingItem
import dev.mooner.starlight.ID_VIEW_ITEM_PLUGIN_CATEGORY
import dev.mooner.starlight.databinding.ItemPluginCategoryHeaderBinding
import dev.mooner.starlight.plugincore.plugin.PluginCategory
import dev.mooner.starlight.ui.presets.ListRowPosition
import dev.mooner.starlight.ui.presets.applyListRowPosition
import dev.mooner.configdsl.R as SlR

/**
 * A category's name and size, at the top of its card: the plugins that follow it, down to the next header, are the
 * rest of the card.
 */
class PluginCategoryHeaderItem(
    private val category: PluginCategory,
    private val name: String,
    private val count: Int,
    private val isFirst: Boolean,
): AbstractBindingItem<ItemPluginCategoryHeaderBinding>() {

    override var identifier: Long
        get() = "category:${category.id}".hashCode().toLong()
        set(_) {}

    override val type: Int
        get() = ID_VIEW_ITEM_PLUGIN_CATEGORY

    override fun bindView(binding: ItemPluginCategoryHeaderBinding, payloads: List<Any>) {
        binding.name.text = name
        binding.count.text = count.toString()
        binding.root.applyListRowPosition(ListRowPosition.TOP)
        // The gap between one card and the one above it.
        val gap = if (isFirst) 0 else binding.root.resources.getDimensionPixelSize(SlR.dimen.sl_gutter)
        binding.root.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin = gap }
    }

    override fun createBinding(inflater: LayoutInflater, parent: ViewGroup?): ItemPluginCategoryHeaderBinding =
        ItemPluginCategoryHeaderBinding.inflate(inflater, parent, false)
}
