/*
 * CategoryConfigOption.kt created by Minki Moon(mooner1022) on 2/17/24, 2:49 AM
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.configdsl.options

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.core.view.isVisible
import dev.mooner.configdsl.*
import dev.mooner.configdsl.adapters.FormRecyclerView
import dev.mooner.configdsl.utils.hasFlag
import dev.mooner.configdsl.utils.legibleOnPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject

class CategoryConfigOption(
    override val id          : String,
    override val title       : String,
             val flags       : Int = FLAG_NONE,
             @ColorInt
             val textColor   : Int?,
    override val childOptions: List<ConfigOption<*, *>>
): RootConfigOption<CategoryConfigOption.CategoryViewHolder, MutableMap<String, JsonElement>>() {

    val isDevModeOnly get() = flags hasFlag FLAG_DEV_MODE_ONLY

    /** Whether the category belongs on the status face, see [FLAG_STATUS]. */
    val isStatus get() = flags hasFlag FLAG_STATUS

    /** This category with [items] of it only: they are handed to the copy, which is used in place of this one. */
    internal fun withItems(items: List<ConfigOption<*, *>>): CategoryConfigOption =
        CategoryConfigOption(id, title, flags, textColor, items)

    override val icon        : IconInfo = IconInfo.none()
    override val default     : MutableMap<String, JsonElement> = hashMapOf()
    override val description : String? = null
    override val dependency  : String? = null

    private val childEvents = MutableSharedFlow<EventData>(extraBufferCapacity = Channel.UNLIMITED)
    private var bindScope: CoroutineScope? = null

    private val values: MutableMap<String, JsonElement> = hashMapOf()
    private val dependencyValues: MutableMap<String, Boolean> = hashMapOf()
    private var boundData: Map<String, JsonElement>? = null
    private var boundHolder: CategoryViewHolder? = null

    init {
        childOptions.forEach { it.init(childEvents) }
    }

    override fun onCreateViewHolder(parent: ViewGroup): CategoryViewHolder {
        val view = LayoutInflater
            .from(parent.context)
            .inflate(R.layout.config_category, parent, false)
        return CategoryViewHolder(view).apply { inSheet = parent is FormRecyclerView || parent.isOnSheet() }
    }

    /** Whether the list is laid out inside a sheet, which its host marks with the [R.id.sl_sheet_surface] tag. */
    private fun View.isOnSheet(): Boolean =
        generateSequence(this) { it.parent as? View }.any { it.getTag(R.id.sl_sheet_surface) != null }

    override fun dataFromJson(jsonElement: JsonElement): MutableMap<String, JsonElement> =
        jsonElement.jsonObject.toMutableMap()

    override fun dataToJson(value: MutableMap<String, JsonElement>): JsonElement =
        JsonObject(value)

    override fun onDraw(holder: CategoryViewHolder, data: MutableMap<String, JsonElement>) {
        if (bindScope == null)
            bindScope = startBindings()
        if (data !== boundData) {
            boundData = data
            values.clear()
            values.putAll(data)
            dependencyValues.clear()
        }

        title.nullIfBlank()?.let {
            holder.title.apply {
                text = it
                visibility = View.VISIBLE
                // Whatever colour the title was given, it has to be readable on the light theme too.
                setTextColor(context.legibleOnPage(textColor ?: context.getColor(R.color.sl_text_2)))
            }
        } ?: let {
            holder.title.visibility = View.GONE
        }

        if (holder.boundOption !== this) {
            holder.boundOption?.unbind(holder)
            holder.inflateRows(childOptions)
            holder.boundOption = this
        }
        boundHolder = holder
        childOptions.forEachIndexed { index, option -> drawRow(option, holder.rows[index]) }
        applyDependencies(holder)
        applyVisibility(holder)
    }

    override fun onDestroyed() {
        bindScope?.cancel()
        bindScope = null
        boundHolder = null
        boundData = null
        for (option in childOptions) {
            option.scope = null
            option.runCatching(ConfigOption<*, *>::onDestroyed)
        }
    }

    private fun startBindings(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { scope ->
            childEvents.onEach(::onChildEvent).launchIn(scope)
            for (option in childOptions) {
                option.scope = scope
                // Each on its own: one that fails stops, and the others of the option and of the category go on.
                for (binding in option.bindings)
                    scope.launch {
                        try {
                            option.binding()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            option.reportError(ConfigDSL.CALL_BINDING, e)
                        } catch (e: LinkageError) {
                            option.reportError(ConfigDSL.CALL_BINDING, e)
                        }
                    }
            }
        }

    private fun unbind(holder: CategoryViewHolder) {
        if (boundHolder === holder)
            boundHolder = null
    }

    private fun onChildEvent(event: EventData) {
        when (event) {
            is ValueUpdateData -> {
                values[event.provider] = event.jsonData
                boundHolder?.let(::applyVisibility)
                tryEmitData(RootUpdateData(
                    rootId   = id,
                    provider = event.provider,
                    data     = event.data,
                    jsonData = event.jsonData
                ))
            }
            is DependencyUpdateData -> {
                dependencyValues[event.provider] = event.data
                boundHolder?.let(::applyDependencies)
            }
            is RedrawRequestData -> {
                val holder = boundHolder ?: return
                val index = childOptions.indexOfFirst { it.id == event.provider }
                if (index != -1)
                    drawRow(childOptions[index], holder.rows[index])
            }
        }
    }

    private fun drawRow(option: ConfigOption<*, *>, holder: BaseViewHolder) {
        @Suppress("UNCHECKED_CAST")
        option as ConfigOption<BaseViewHolder, Any>

        if (holder is DefaultViewHolder) {
            holder.title.text = option.displayTitle
            holder.description.text = option.displayDescription
            holder.description.visibility = if (option.displayDescription.isNullOrEmpty()) View.GONE else View.VISIBLE
            option.displayIcon.loadTo(holder.icon)
        }

        val value = values[option.id]
            ?.let { json -> runCatching { option.dataFromJson(json) }.getOrNull() }
            ?: option.default
        option.onDraw(holder, value)
    }

    private fun applyDependencies(holder: CategoryViewHolder) {
        childOptions.forEachIndexed { index, option ->
            val dependency = option.dependency ?: return@forEachIndexed
            val isInverted = dependency.startsWith('!')
            val dependencyId = dependency.removePrefix("!")
            val isEnabled = dependencyValueOf(dependencyId) ?: return@forEachIndexed
            val enabled = isEnabled xor isInverted
            holder.rows[index].setEnabled(enabled)
            option.setEnabled(enabled)
        }
    }

    private fun applyVisibility(holder: CategoryViewHolder) {
        var hasVisibleAbove = false
        childOptions.forEachIndexed { index, option ->
            val rule = option.visibleRule
            // A rule that fails leaves its row shown. It runs inside the loop that passes on each changed value to
            // be saved, which what it throws would end.
            val visible = rule == null || option.guarded(ConfigDSL.CALL_VISIBLE_WHEN, fallback = true, once = true) {
                rule.predicate(currentJson(rule.id))
            }
            holder.rows[index].itemView.isVisible = visible
            holder.dividers[index]?.isVisible = visible && hasVisibleAbove
            if (visible)
                hasVisibleAbove = true
        }
    }

    private fun currentJson(id: String): JsonElement? {
        values[id]?.let { return it }
        @Suppress("UNCHECKED_CAST")
        val option = childOptions.find { it.id == id } as? ConfigOption<*, Any> ?: return null
        return option.dataToJson(option.default)
    }

    private fun dependencyValueOf(id: String): Boolean? =
        dependencyValues[id]
            ?: (values[id] as? JsonPrimitive)?.booleanOrNull
            ?: (childOptions.find { it.id == id } as? ToggleConfigOption)?.default

    private fun String.nullIfBlank(): String? =
        this.ifBlank { null }

    companion object {

        const val FLAG_NONE: Int = 0x0

        const val FLAG_DEV_MODE_ONLY: Int = 0x1

        /**
         * Puts the category on the status face of a screen that has one, as a plugin's settings screen does: the
         * face for what the plugin shows and does now, apart from the settings that are saved.
         *
         * Only the items that keep no value go there: info, progress, text list and button. The others, and an
         * option a plugin makes itself unless it says otherwise ([ConfigOption.storesValue]), stay with the
         * settings under the same title, as nothing is saved on the status face. A category split this way is two
         * groups: a `dependency` or `visibleWhen` in one that names an item of the other sees the value there was
         * when its group was drawn, not a change made since.
         *
         * A host that doesn't know this flag, as StarLight before 1.3.0, shows the category among the settings as
         * it always did. The value is compiled into the plugin, so using it doesn't need a newer host.
         *
         * @since 1.3.0
         */
        const val FLAG_STATUS: Int = 0x2
    }

    class CategoryViewHolder(itemView: View): BaseViewHolder(itemView) {

        val title    : TextView     = itemView.findViewById(R.id.title)
        val container: LinearLayout = itemView.findViewById(R.id.itemContainer)

        init {
            // The group is a card; its rows' presses stop at the card's rounded corners.
            container.clipToOutline = true
        }

        /** Whether the group sits on a sheet. A sheet is the L1 surface itself, so a group on it steps down to L2. */
        internal var inSheet: Boolean = false
            set(value) {
                field = value
                if (value)
                    container.setBackgroundResource(R.drawable.bg_sl_fill_md)
            }

        internal var boundOption: CategoryConfigOption? = null
        internal val rows: MutableList<BaseViewHolder> = arrayListOf()
        internal val dividers: MutableList<View?> = arrayListOf()

        internal fun inflateRows(options: List<ConfigOption<*, *>>) {
            container.removeAllViews()
            rows.clear()
            dividers.clear()
            // The hairline between two rows runs from where their text starts to the row's padding at the end.
            val dividerInset = container.resources.getDimensionPixelSize(R.dimen.sl_divider_inset)
            val dividerEndInset = container.resources.getDimensionPixelSize(R.dimen.sl_row_pad)
            val dividerHeight = container.resources.getDimensionPixelSize(R.dimen.sl_stroke)
            options.forEachIndexed { index, option ->
                dividers += if (index > 0)
                    View(container.context).apply {
                        setBackgroundResource(R.color.sl_line)
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dividerHeight).apply {
                            marginStart = dividerInset
                            marginEnd = dividerEndInset
                        }
                    }.also(container::addView)
                else
                    null
                val row = option.onCreateViewHolder(container)
                if (inSheet)
                    row.stepDownForSheet()
                container.addView(row.itemView)
                rows += row
            }
        }

        /** A group on a sheet is L2 itself, so what a row of it draws on L2 moves one step further on. */
        private fun BaseViewHolder.stepDownForSheet() {
            if (this is StringConfigOption.StringViewHolder)
                editTextString.setBackgroundResource(R.drawable.configdsl_input_in_sheet)
            itemView.findViewById<View>(R.id.spinner)?.setBackgroundResource(R.drawable.configdsl_spinner_in_sheet)
            itemView.findViewById<View>(R.id.index)?.setBackgroundResource(R.drawable.bg_sl_fill_2_xs)
            itemView.findViewById<View>(R.id.listBlock)?.setBackgroundResource(R.drawable.bg_sl_fill_2)
            itemView.findViewById<View>(R.id.lines)?.setBackgroundResource(R.drawable.bg_sl_fill_2)
        }

        override fun setEnabled(enabled: Boolean) {}
    }
}
