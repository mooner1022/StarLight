package dev.mooner.starlight.ui.plugins.store

import android.content.Context
import android.text.format.DateUtils
import android.text.format.Formatter
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.dispose
import coil.load
import dev.mooner.starlight.R
import dev.mooner.starlight.databinding.ItemStoreCategoryHeaderBinding
import dev.mooner.starlight.databinding.ItemStoreFeaturedBinding
import dev.mooner.starlight.databinding.ItemStorePluginBinding
import dev.mooner.starlight.databinding.ItemStoreScreenshotBinding
import dev.mooner.starlight.plugincore.plugin.PluginDependency
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun Context.formatSize(bytes: Long): String =
    Formatter.formatShortFileSize(this, bytes)

internal fun relativeTime(millis: Long): String =
    DateUtils.getRelativeTimeSpanString(millis, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()

internal fun compactDate(millis: Long): String =
    if (System.currentTimeMillis() - millis < DateUtils.WEEK_IN_MILLIS) relativeTime(millis)
    else SimpleDateFormat("yy.MM.dd", Locale.getDefault()).format(Date(millis))

internal fun StoreIndex.categoryName(id: String): String =
    categories.find { it.id == id }?.name?.get() ?: id

internal fun ImageView.loadStoreImage(path: String?, @DrawableRes placeholder: Int = R.drawable.ic_store_icon_placeholder) {
    if (path == null) {
        dispose()
        setImageResource(placeholder)
        return
    }
    load(StoreSource.resolve(path)) {
        placeholder(placeholder)
        error(placeholder)
        crossfade(true)
    }
}

internal fun Context.dependencyRange(dependency: PluginDependency): String =
    if (dependency.supportedVersion == PluginDependency.VERSION_ANY)
        getString(R.string.plugin_store_dep_any)
    else
        getString(R.string.plugin_store_dep_min, dependency.supportedVersion)

internal fun StorePlugin.authorNames(): String =
    authors.joinToString { it.name }

private fun View.dp(value: Int): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

sealed interface StoreListItem {
    data class Header(val id: String, val name: String, val count: Int) : StoreListItem
    /** [place] is where the row sits in its list card, which gives it the card's edges. */
    data class Row(val plugin: StorePlugin, val place: Place = Place.SINGLE) : StoreListItem

    /** A row's place among the rows that share its list card. */
    enum class Place(@DrawableRes val background: Int, val isLast: Boolean) {
        SINGLE(R.drawable.bg_store_row_single, true),
        TOP(R.drawable.bg_store_row_top, false),
        MIDDLE(R.drawable.bg_store_row_middle, false),
        BOTTOM(R.drawable.bg_store_row_bottom, true);

        companion object {
            fun of(index: Int, count: Int): Place = when {
                count == 1         -> SINGLE
                index == 0         -> TOP
                index == count - 1 -> BOTTOM
                else               -> MIDDLE
            }
        }
    }
}

/** Rows that form one list card, each with its place in it. */
internal fun List<StorePlugin>.toRows(): List<StoreListItem.Row> =
    mapIndexed { index, plugin -> StoreListItem.Row(plugin, StoreListItem.Place.of(index, size)) }

class StorePluginAdapter(
    private val onClick: (StorePlugin, View) -> Unit,
    private val onInstall: (StorePlugin) -> Unit,
    private val onCompleted: (View) -> Unit,
) : ListAdapter<StoreListItem, RecyclerView.ViewHolder>(DIFF) {

    class Holder(val binding: ItemStorePluginBinding) : RecyclerView.ViewHolder(binding.root)

    class HeaderHolder(val binding: ItemStoreCategoryHeaderBinding) : RecyclerView.ViewHolder(binding.root)

    var installStates: Map<String, StoreInstallState> = emptyMap()
        set(value) {
            val old = field
            field = value
            currentList.forEachIndexed { position, item ->
                if (item is StoreListItem.Row && old[item.plugin.id] != value[item.plugin.id])
                    notifyItemChanged(position, PAYLOAD_STATE)
            }
        }

    override fun getItemViewType(position: Int): Int =
        when (getItem(position)) {
            is StoreListItem.Header -> TYPE_HEADER
            is StoreListItem.Row    -> TYPE_ROW
        }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        if (viewType == TYPE_HEADER)
            return HeaderHolder(ItemStoreCategoryHeaderBinding.inflate(inflater, parent, false))
        return Holder(ItemStorePluginBinding.inflate(inflater, parent, false)).apply {
            binding.install.compact = true
            binding.iconFrame.clipToOutline = true
            binding.install.onCompleted = onCompleted
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int, payloads: MutableList<Any>) {
        val item = getItem(position)
        if (PAYLOAD_STATE in payloads && holder is Holder && item is StoreListItem.Row)
            holder.bindState(item.plugin, animate = true)
        else
            super.onBindViewHolder(holder, position, payloads)
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is StoreListItem.Header -> (holder as HeaderHolder).bind(item, position)
            is StoreListItem.Row    -> (holder as Holder).bind(item.plugin, item.place)
        }
    }

    private fun HeaderHolder.bind(header: StoreListItem.Header, position: Int) {
        with(binding) {
            name.text = header.name
            count.text = header.count.toString()
            root.updatePadding(top = root.dp(if (position == 0) 4 else 18))
        }
    }

    private fun Holder.bind(plugin: StorePlugin, place: StoreListItem.Place) {
        val context = itemView.context
        with(binding) {
            card.setBackgroundResource(place.background)
            divider.visibility = if (place.isLast) View.INVISIBLE else View.VISIBLE
            icon.loadStoreImage(plugin.icon)
            name.text = plugin.name
            verified.visibility = if (plugin.isVerified) View.VISIBLE else View.GONE
            summary.text = plugin.summary
            meta.text = listOf(
                plugin.authors.first().name,
                "v${plugin.latest.version}",
                context.formatSize(plugin.latest.size),
            ).joinToString(" · ")
            card.setOnClickListener { onClick(plugin, card) }
            install.setOnClickListener { onInstall(plugin) }
        }
        bindState(plugin, animate = false)
    }

    private fun Holder.bindState(plugin: StorePlugin, animate: Boolean) {
        val state = installStates[plugin.id] ?: return
        binding.install.setState(state, animate)
    }

    companion object {
        private const val PAYLOAD_STATE = "state"
        private const val TYPE_HEADER = 0
        private const val TYPE_ROW = 1

        private val DIFF = object : DiffUtil.ItemCallback<StoreListItem>() {
            override fun areItemsTheSame(oldItem: StoreListItem, newItem: StoreListItem): Boolean =
                when (oldItem) {
                    is StoreListItem.Header -> newItem is StoreListItem.Header && oldItem.id == newItem.id
                    is StoreListItem.Row    -> newItem is StoreListItem.Row && oldItem.plugin.id == newItem.plugin.id
                }

            override fun areContentsTheSame(oldItem: StoreListItem, newItem: StoreListItem): Boolean =
                oldItem == newItem
        }
    }
}

class StoreFeaturedAdapter(
    private val onClick: (StorePlugin, View) -> Unit,
    private val onInstall: (StorePlugin) -> Unit,
    private val onCompleted: (View) -> Unit,
) : RecyclerView.Adapter<StoreFeaturedAdapter.Holder>() {

    class Holder(val binding: ItemStoreFeaturedBinding) : RecyclerView.ViewHolder(binding.root)

    private var items: List<Pair<StoreFeature, StorePlugin>> = emptyList()
    private var index: StoreIndex? = null

    var installStates: Map<String, StoreInstallState> = emptyMap()
        set(value) {
            val old = field
            field = value
            items.forEachIndexed { position, (_, plugin) ->
                if (old[plugin.id] != value[plugin.id])
                    notifyItemChanged(position, PAYLOAD_STATE)
            }
        }

    fun submit(index: StoreIndex) {
        if (this.index === index)
            return
        this.index = index
        items = index.featured.mapNotNull { feature -> index.find(feature.pluginId)?.let { feature to it } }
        @Suppress("NotifyDataSetChanged")
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int =
        items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemStoreFeaturedBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        binding.iconFrame.clipToOutline = true
        binding.install.compact = true
        binding.install.onCompleted = onCompleted
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int, payloads: MutableList<Any>) {
        if (PAYLOAD_STATE in payloads)
            holder.bindState(items[position].second, animate = true)
        else
            super.onBindViewHolder(holder, position, payloads)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val (feature, plugin) = items[position]
        with(holder.binding) {
            icon.loadStoreImage(plugin.icon)
            category.text = index?.categoryName(plugin.category)
            headline.text = feature.headline.get()
            caption.text = "${plugin.name} · ${plugin.authorNames()}"
            mask.setOnClickListener { onClick(plugin, mask) }
            install.setOnClickListener { onInstall(plugin) }
        }
        holder.bindState(plugin, animate = false)
    }

    private fun Holder.bindState(plugin: StorePlugin, animate: Boolean) {
        val state = installStates[plugin.id]
        binding.install.visibility = if (state == null) View.GONE else View.VISIBLE
        if (state != null)
            binding.install.setState(state, animate)
    }

    private companion object {
        const val PAYLOAD_STATE = "state"
    }
}

class StoreScreenshotAdapter(
    private val plugin: StorePlugin,
    private val onClick: (View) -> Unit,
) : RecyclerView.Adapter<StoreScreenshotAdapter.Holder>() {

    class Holder(val binding: ItemStoreScreenshotBinding) : RecyclerView.ViewHolder(binding.root)

    override fun getItemCount(): Int =
        plugin.screenshots.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemStoreScreenshotBinding.inflate(LayoutInflater.from(parent.context), parent, false)).apply {
            binding.frame.clipToOutline = true
        }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val screenshot = plugin.screenshots[position]
        with(holder.binding) {
            image.loadStoreImage(screenshot.image, R.drawable.ic_store_screenshot_placeholder)
            caption.text = screenshot.caption
            caption.visibility = if (screenshot.caption.isEmpty()) View.GONE else View.VISIBLE
            frame.setOnClickListener(onClick)
        }
    }
}
