package dev.mooner.configdsl.options

import android.content.Context
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.isVisible
import dev.mooner.configdsl.*
import dev.mooner.configdsl.utils.copyToClipboard
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull

class TextListConfigOption(
    override val id          : String,
    override val title       : String,
    override val description : String?,
             initialLines    : List<String>,
             val monospace   : Boolean,
             val copyable    : Boolean,
             val maxVisible  : Int,
             val emptyText   : String?,
    override val icon        : IconInfo,
    override val dependency  : String? = null,
): ConfigOption<TextListConfigOption.TextListViewHolder, Unit>() {

    override val default: Unit = Unit
    override val hasError: Boolean = false
    override val storesValue: Boolean
        get() = false

    @Volatile
    var lines: List<String> = initialLines
        private set

    private var isExpanded = false

    fun update(lines: List<String>): Boolean {
        this.lines = lines
        return requestViewUpdate()
    }

    override fun onCreateViewHolder(parent: ViewGroup): TextListViewHolder {
        val view = LayoutInflater
            .from(parent.context)
            .inflate(R.layout.config_text_list, parent, false)
        return TextListViewHolder(view)
    }

    override fun dataToJson(value: Unit): JsonElement =
        JsonNull

    override fun dataFromJson(jsonElement: JsonElement) =
        Unit

    override fun onDraw(holder: TextListViewHolder, data: Unit) {
        val context = holder.context
        val lines = lines
        val isCollapsible = lines.size > maxVisible
        val visible = if (isCollapsible && !isExpanded) lines.take(maxVisible) else lines

        val isEnabled = holder.itemView.isEnabled
        holder.count.text = context.getString(R.string.configdsl_item_count, lines.size)
        holder.lines.removeAllViews()
        if (lines.isEmpty())
            holder.lines.addView(lineView(context, emptyText ?: context.getString(R.string.configdsl_list_empty), isPlaceholder = true, enabled = isEnabled))
        for (line in visible)
            holder.lines.addView(lineView(context, line, isPlaceholder = false, enabled = isEnabled))

        holder.more.isVisible = isCollapsible
        holder.more.text = if (isExpanded)
            context.getString(R.string.configdsl_show_less)
        else
            context.getString(R.string.configdsl_show_more, lines.size - visible.size)
        holder.more.setOnClickListener {
            isExpanded = !isExpanded
            requestViewUpdate()
        }
    }

    private fun lineView(context: Context, text: String, isPlaceholder: Boolean, enabled: Boolean): TextView =
        TextView(context).apply {
            this.text = text
            isEnabled = enabled
            if (monospace && !isPlaceholder) {
                // Code and figures: Maple Mono, a step smaller and in the secondary ink.
                typeface = ResourcesCompat.getFont(context, R.font.maple_mono_nl_regular)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(context.getColor(R.color.sl_text_2))
            } else {
                typeface = ResourcesCompat.getFont(context, R.font.wantedsans_regular)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(context.getColor(if (isPlaceholder) R.color.sl_text_3 else R.color.sl_text_1))
            }
            includeFontPadding = false
            setLineSpacing(0f, 1.4f)
            val horizontal = (11 * resources.displayMetrics.density).toInt()
            val vertical = (3 * resources.displayMetrics.density).toInt()
            setPadding(horizontal, vertical, horizontal, vertical)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            if (copyable && !isPlaceholder) {
                setBackgroundResource(R.drawable.bg_sl_row)
                setOnLongClickListener {
                    context.copyToClipboard(displayTitle, text)
                    true
                }
            }
        }

    class TextListViewHolder(itemView: View): DefaultViewHolder(itemView) {

        val count: TextView     = itemView.findViewById(R.id.count)
        val lines: LinearLayout = itemView.findViewById(R.id.lines)
        val more : TextView     = itemView.findViewById(R.id.more)

        init {
            // The lines' presses stop at the block's rounded corners.
            lines.clipToOutline = true
        }

        override fun setEnabled(enabled: Boolean) {
            super.setEnabled(enabled)
            more.isEnabled = enabled
            for (index in 0 until lines.childCount)
                lines.getChildAt(index).isEnabled = enabled
        }
    }
}

class TextListConfigBuilder: ConfigBuilderBase<TextListConfigOption.TextListViewHolder, Unit>() {

    var lines: List<String> = emptyList()
    var monospace: Boolean = false
    var copyable: Boolean = false
    var maxVisible: Int = 5
    var emptyText: String? = null

    fun bind(flow: Flow<List<String>>) =
        addBinding { flow.collect { (this as TextListConfigOption).update(it) } }

    override fun build(): TextListConfigOption {
        requiredField("title", title)
        require(maxVisible > 0) { "Text list '$id' must show at least one line" }

        return TextListConfigOption(
            id           = id,
            title        = title!!,
            description  = description,
            initialLines = lines,
            monospace    = monospace,
            copyable     = copyable,
            maxVisible   = maxVisible,
            emptyText    = emptyText,
            icon         = IconInfo.auto(icon, iconFile, iconResId, iconTintColor),
            dependency   = dependency,
        )
    }
}

fun ConfigItemBuilder.textList(block: TextListConfigBuilder.() -> Unit) {
    add(TextListConfigBuilder().apply(block))
}
