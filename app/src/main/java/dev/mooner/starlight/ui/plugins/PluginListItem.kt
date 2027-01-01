package dev.mooner.starlight.ui.plugins

import android.content.Intent
import android.content.res.ColorStateList
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.transition.TransitionSet
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.updateLayoutParams
import coil.load
import coil.size.Scale
import com.mikepenz.fastadapter.binding.AbstractBindingItem
import dev.mooner.starlight.ID_VIEW_ITEM_PLUGIN
import dev.mooner.starlight.R
import dev.mooner.starlight.databinding.ItemPluginActionsBinding
import dev.mooner.starlight.databinding.ItemPluginBinding
import dev.mooner.starlight.plugincore.Session.pluginManager
import dev.mooner.starlight.plugincore.plugin.InstalledPlugin
import dev.mooner.starlight.plugincore.plugin.PluginCategory
import dev.mooner.starlight.plugincore.plugin.PluginChange
import dev.mooner.starlight.plugincore.plugin.PluginInfo
import dev.mooner.starlight.plugincore.plugin.PluginState
import dev.mooner.starlight.plugincore.plugin.StarlightPlugin
import dev.mooner.starlight.ui.plugins.config.PluginConfigActivity
import dev.mooner.starlight.ui.plugins.info.startPluginInfoActivity
import dev.mooner.starlight.ui.plugins.setup.hasSetup
import dev.mooner.starlight.ui.presets.ListRowPosition
import dev.mooner.starlight.ui.presets.applyListRowPosition
import dev.mooner.configdsl.R as SlR

class PluginListItem(
    private val key: String,
    private val callback: Callback,
): AbstractBindingItem<ItemPluginBinding>() {

    interface Callback {
        fun onToggle(item: PluginListItem, info: PluginInfo, enabled: Boolean)
        fun onRemove(item: PluginListItem, key: String)
        fun onSetup(item: PluginListItem, plugin: StarlightPlugin)
    }

    override var identifier: Long
        get() = key.hashCode().toLong()
        set(_) {}

    override val type: Int
        get() = ID_VIEW_ITEM_PLUGIN

    var entry: InstalledPlugin? = null
        private set
    var change: PluginChange? = null
        private set

    val info: PluginInfo?
        get() = change?.info ?: entry?.info

    val name: String
        get() = info?.takeUnless { entry?.isDuplicate == true }?.name ?: entry?.file?.name ?: key

    val category: PluginCategory
        get() = info?.category ?: PluginCategory.DEFAULT

    /** The row's place in its category's card, which the list sets before it hands the rows to the adapter. */
    var rowPosition: ListRowPosition = ListRowPosition.SINGLE

    private var binding: ItemPluginBinding? = null
    private var isExpanded: Boolean = false

    fun with(entry: InstalledPlugin?, change: PluginChange?): PluginListItem {
        this.entry = entry
        this.change = change
        return this
    }

    override fun bindView(binding: ItemPluginBinding, payloads: List<Any>) {
        this.binding = binding
        binding.root.tag = this
        binding.root.applyListRowPosition(rowPosition)
        binding.header.setOnClickListener {
            if (!isExpandable())
                return@setOnClickListener
            isExpanded = !isExpanded
            binding.setExpanded(isExpanded, animate = true)
        }
        binding.updateState()
        binding.setExpanded(isExpanded, animate = false)
    }

    override fun unbindView(binding: ItemPluginBinding) {
        if (binding.root.tag === this)
            binding.root.tag = null
        if (this.binding === binding)
            this.binding = null
    }

    fun tryUpdateView() {
        val binding = binding?.takeIf { it.root.tag === this } ?: return
        binding.updateState()
        binding.setExpanded(isExpanded, animate = false)
    }

    private fun isExpandable(): Boolean =
        change !is PluginChange.Removed

    private fun canToggle(): Boolean =
        info != null && change !is PluginChange.Removed &&
                entry?.state !is PluginState.Invalid && entry?.isDuplicate != true

    private fun ItemPluginBinding.updateState() {
        val context = root.context
        val info = info
        title.text = name

        val status = context.pluginStatus(entry, change)
        subtitle.text = status.text
        subtitle.setTextColor(context.getColor(if (status.isProblem) status.color else SlR.color.sl_text_2))
        this.status.backgroundTintList = ColorStateList.valueOf(context.getColor(status.dot))

        // The plugin's own icon fills the icon box; without one, a line icon in gold sits in it.
        val iconFile = info?.id?.let(context::pluginIconFile)?.takeIf { it.isFile }
        // The box's rounded corners clip what is in it; set here, as the XML attribute is read only from API 31.
        icon.clipToOutline = true
        if (iconFile != null) {
            icon.setPadding(0, 0, 0, 0)
            icon.imageTintList = null
            icon.load(iconFile) { scale(Scale.FIT) }
        } else {
            val padding = (context.resources.getDimensionPixelSize(SlR.dimen.sl_entity_icon) -
                    context.resources.getDimensionPixelSize(SlR.dimen.sl_icon_20)) / 2
            icon.setPadding(padding, padding, padding, padding)
            icon.imageTintList = ColorStateList.valueOf(context.getColor(SlR.color.sl_text_gold))
            icon.load(SlR.drawable.ic_sl_plugins)
        }

        toggle.contentDescription = name
        toggle.setOnCheckedChangeListener(null)
        if (canToggle()) {
            toggle.isChecked = pluginManager.isPluginEnabled(info!!.id)
            toggle.setOnCheckedChangeListener { _, isChecked ->
                callback.onToggle(this@PluginListItem, info, isChecked)
            }
        }
        arrow.visibility = if (isExpandable()) View.VISIBLE else View.INVISIBLE
        header.alpha = if (change is PluginChange.Removed) 0.5f else 1f
    }

    private fun ItemPluginBinding.findActions(inflate: Boolean): ItemPluginActionsBinding? {
        root.findViewById<View>(R.id.actions)?.let { return ItemPluginActionsBinding.bind(it) }
        if (!inflate)
            return null
        return ItemPluginActionsBinding.bind(actionsStub.inflate())
    }

    private fun ItemPluginBinding.setExpanded(expanded: Boolean, animate: Boolean) {
        val expanded = expanded && isExpandable()
        val animMillis = ANIM_DURATION
        if (animate)
            (root.parent?.parent as? ViewGroup)?.let {
                TransitionManager.beginDelayedTransition(it, AutoTransition().apply {
                    ordering = TransitionSet.ORDERING_TOGETHER
                    duration = animMillis
                })
            }
        toggle.visibility = if (expanded && canToggle()) View.VISIBLE else View.GONE
        subtitle.requestLayout()
        val actions = findActions(inflate = expanded)
        if (actions != null) {
            actions.root.visibility = if (expanded) View.VISIBLE else View.GONE
            if (expanded)
                actions.bind()
        }
        updateDivider(expanded)
        val rotation = if (expanded) 180f else 0f
        if (animate)
            arrow.animate().rotation(rotation).setDuration(animMillis).start()
        else {
            arrow.animate().cancel()
            arrow.rotation = rotation
        }
    }

    /** The hairline under the row: under the text, or across the whole card while the row's tray is open. */
    private fun ItemPluginBinding.updateDivider(expanded: Boolean) {
        val resources = root.resources
        divider.visibility = if (rowPosition.hasNext) View.VISIBLE else View.GONE
        divider.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            marginStart = if (expanded) 0 else resources.getDimensionPixelSize(SlR.dimen.sl_divider_inset_entity)
            marginEnd = if (expanded) 0 else resources.getDimensionPixelSize(SlR.dimen.sl_entity_pad)
        }
    }

    private fun ItemPluginActionsBinding.bind() {
        val entry = entry
        val loaded = (entry?.state as? PluginState.Loaded)?.plugin
        val hasConfig = loaded != null && runCatching { loaded.getConfigStructure().isNotEmpty() }.getOrDefault(false)
        buttonPluginConfig.setActionEnabled(hasConfig && change == null)
        val setupPlugin = loaded?.takeIf { change == null && it.hasSetup() }
        buttonPluginSetup.visibility = if (setupPlugin != null) View.VISIBLE else View.GONE
        buttonPluginSetup.setOnClickListener {
            callback.onSetup(this@PluginListItem, setupPlugin ?: return@setOnClickListener)
        }
        buttonPluginInfo.setActionEnabled(entry != null)
        buttonPluginRemove.setActionEnabled(true)

        buttonPluginConfig.setOnClickListener { view ->
            val plugin = loaded?.takeIf { hasConfig } ?: return@setOnClickListener
            view.context.startActivity(
                Intent(view.context, PluginConfigActivity::class.java)
                    .putExtra(PluginConfigActivity.EXTRA_PLUGIN_NAME, plugin.info.name)
                    .putExtra(PluginConfigActivity.EXTRA_PLUGIN_ID, plugin.info.id)
            )
        }
        buttonPluginInfo.setOnClickListener { view ->
            view.context.startPluginInfoActivity(entry ?: return@setOnClickListener)
        }
        buttonPluginRemove.setOnClickListener {
            callback.onRemove(this@PluginListItem, key)
        }
    }

    private fun View.setActionEnabled(enabled: Boolean) {
        isEnabled = enabled
        alpha = if (enabled) 1f else resources.disabledAlpha()
    }

    private fun android.content.res.Resources.disabledAlpha(): Float =
        TypedValue().also { getValue(SlR.dimen.sl_disabled_alpha, it, true) }.float

    override fun createBinding(inflater: LayoutInflater, parent: ViewGroup?): ItemPluginBinding =
        ItemPluginBinding.inflate(inflater, parent, false)
}

private const val ANIM_DURATION = 200L
