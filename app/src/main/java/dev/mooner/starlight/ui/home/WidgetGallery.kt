package dev.mooner.starlight.ui.home

import android.util.Size
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.StringRes
import androidx.core.view.isEmpty
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import dev.mooner.starlight.R
import dev.mooner.starlight.databinding.ItemWidgetGalleryBinding
import dev.mooner.starlight.databinding.ItemWidgetGalleryHeaderBinding
import dev.mooner.starlight.databinding.WidgetErrorBinding
import dev.mooner.starlight.plugincore.logger.LoggerFactory
import dev.mooner.starlight.plugincore.widget.WidgetController
import dev.mooner.starlight.plugincore.widget.WidgetDefinition
import dev.mooner.starlight.plugincore.widget.x
import dev.mooner.starlight.utils.callPlugin

private val logger = LoggerFactory.logger { }

private const val COLUMNS = 2
/** How many cells of the home screen take the width of a tile. */
private const val TILE_CELLS = 4

/**
 * Lists [widgets], grouped by the name of the plugin they come from, each as it will look on [home].
 *
 * @param lifecycle What the widgets live by while the list shows them.
 */
internal fun RecyclerView.showWidgetGallery(
    widgets: Map<String, List<WidgetDefinition>>,
    home: WidgetGridLayout,
    lifecycle: Lifecycle,
    onPick: (WidgetDefinition) -> Unit,
) {
    val items = widgets.flatMap { (plugin, definitions) ->
        // The name of the only group there is tells nothing.
        listOfNotNull(GalleryItem.Header(plugin).takeIf { widgets.size > 1 }) + definitions.map(GalleryItem::Widget)
    }
    // Each side of a tile gets half of the gap, which the list takes off its own edges.
    val halfGap = resources.getDimensionPixelSize(R.dimen.widget_spacing) / 2
    updatePadding(left = paddingLeft - halfGap, right = paddingRight - halfGap)
    layoutManager = StaggeredGridLayoutManager(COLUMNS, RecyclerView.VERTICAL)
    // A widget is made as it first comes into view, and kept from then on.
    setItemViewCacheSize(items.size)
    adapter = WidgetGalleryAdapter(items, halfGap, home, lifecycle, onPick)
}

private sealed interface GalleryItem {
    class Header(val title: String) : GalleryItem
    class Widget(val definition: WidgetDefinition) : GalleryItem
}

private class WidgetGalleryAdapter(
    private val items: List<GalleryItem>,
    private val halfGap: Int,
    private val home: WidgetGridLayout,
    private val lifecycle: Lifecycle,
    private val onPick: (WidgetDefinition) -> Unit,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private class HeaderHolder(val binding: ItemWidgetGalleryHeaderBinding) : RecyclerView.ViewHolder(binding.root)

    override fun getItemCount(): Int =
        items.size

    override fun getItemViewType(position: Int): Int =
        when (items[position]) {
            is GalleryItem.Header -> R.layout.item_widget_gallery_header
            is GalleryItem.Widget -> R.layout.item_widget_gallery
        }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        val holder = if (viewType == R.layout.item_widget_gallery_header)
            HeaderHolder(ItemWidgetGalleryHeaderBinding.inflate(inflater, parent, false))
        else
            WidgetHolder(ItemWidgetGalleryBinding.inflate(inflater, parent, false))
        holder.itemView.updateLayoutParams<StaggeredGridLayoutManager.LayoutParams> {
            marginStart = halfGap
            marginEnd = halfGap
            isFullSpan = holder is HeaderHolder
        }
        return holder
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) =
        when (val item = items[position]) {
            is GalleryItem.Header -> (holder as HeaderHolder).binding.root.text = item.title
            is GalleryItem.Widget -> (holder as WidgetHolder).bind(item.definition)
        }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        (holder as? WidgetHolder)?.release()
    }

    private inner class WidgetHolder(val binding: ItemWidgetGalleryBinding) : RecyclerView.ViewHolder(binding.root) {

        private val inflater = LayoutInflater.from(itemView.context)
        private var controller: WidgetController? = null

        fun bind(definition: WidgetDefinition) {
            val span = definition.spanSpec.resolve(null, home.columns)
            binding.name.text = definition.name
            binding.size.text = itemView.context.getString(R.string.home_widget_size, span.x, span.y)
            // One that is as tall as what it holds takes the cells it turns out to need.
            binding.size.isVisible = !definition.isAutoHeight
            itemView.setOnClickListener { onPick(definition) }

            val controller = callPlugin({ showFailure(definition, it) }) { definition.newController() } ?: return
            this.controller = controller
            val card = inflater.inflate(R.layout.card_widget_grid, binding.preview, false)
            val container = card.findViewById<FrameLayout>(R.id.view)
            binding.preview.addView(card)
            binding.preview.showAtHomeSize(
                home.sizeOf(span).let { if (definition.isAutoHeight) Size(it.width, 0) else it },
                widest = home.sizeOf(TILE_CELLS x 1).width,
            )
            controller.onError = { e -> itemView.post { onWidgetError(definition, controller, e) } }
            controller.create(container, span, isPreview = true)
            controller.attach(lifecycle)
            if (container.isEmpty())
                showMessage(R.string.home_widget_no_preview, isError = false)
        }

        fun release() {
            controller?.destroy()
            controller = null
            binding.preview.removeAllViews()
        }

        private fun onWidgetError(definition: WidgetDefinition, source: WidgetController, throwable: Throwable) {
            if (controller !== source)
                return
            showFailure(definition, throwable)
        }

        private fun showFailure(definition: WidgetDefinition, throwable: Throwable) {
            logger.error(throwable) { "Failed to preview widget '${definition.id}'" }
            release()
            showMessage(R.string.widget_load_failed, isError = true)
        }

        /** Puts [text] where the picture would be. */
        private fun showMessage(@StringRes text: Int, isError: Boolean) {
            binding.preview.removeAllViews()
            WidgetErrorBinding.inflate(inflater, binding.preview, true).apply {
                textViewWidgetError.setText(text)
                iconWidgetError.isVisible = isError
            }
            binding.preview.showAsIs()
        }
    }
}
