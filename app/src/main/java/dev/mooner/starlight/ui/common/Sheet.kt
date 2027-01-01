package dev.mooner.starlight.ui.common

import androidx.core.view.children
import android.view.animation.DecelerateInterpolator
import android.util.TypedValue
import android.animation.ValueAnimator
import android.content.Context
import android.content.ContextWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.isNotEmpty
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.recyclerview.widget.RecyclerView
import dev.mooner.starlight.R
import dev.mooner.starlight.databinding.DialogSheetBinding
import dev.mooner.starlight.databinding.ItemSheetCheckboxBinding
import dev.mooner.starlight.databinding.ItemSheetGridBinding
import dev.mooner.starlight.utils.getTypeface
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.Markwon
import io.noties.markwon.MarkwonVisitor
import org.commonmark.node.SoftLineBreak
import dev.mooner.configdsl.R as SlR

class SheetGridItem(
    @DrawableRes val icon: Int,
    val title: String,
)

class SheetBuilder internal constructor(private val context: Context) {

    var title: CharSequence = ""
    var message: CharSequence? = null
    /** Markdown shown where the message is, as a body to read: in the first ink, where a message is in the second. */
    var markdown: String? = null
    var isMessageSelectable: Boolean = false
    var note: CharSequence? = null
    @DrawableRes
    var icon: Int = SlR.drawable.ic_sl_sparkle
    var iconLoader: (ImageView.() -> Unit)? = null
    var cancelable: Boolean = true
    var cancelOnTouchOutside: Boolean = true
    var lifecycleOwner: LifecycleOwner? = null
    /** Whether confirming does something that can't be taken back: the confirm button is then the danger one. */
    var isPositiveDestructive: Boolean = false

    internal var positive: SheetAction? = null
    internal var negative: SheetAction? = null
    internal var neutral: SheetAction? = null
    internal val checkboxes = mutableListOf<Pair<CharSequence, Boolean>>()
    internal var content: ((LayoutInflater, LinearLayout) -> Unit)? = null
    internal var isContentScrollable = true
    internal var grid: SheetGrid? = null
    internal var list: (RecyclerView.() -> Unit)? = null
    internal val onShow = mutableListOf<(Sheet) -> Unit>()
    internal val onDismiss = mutableListOf<() -> Unit>()

    fun positive(text: CharSequence, autoDismiss: Boolean = true, action: (Sheet) -> Unit = {}) {
        positive = SheetAction(text, autoDismiss, action)
    }

    fun positive(@StringRes res: Int, autoDismiss: Boolean = true, action: (Sheet) -> Unit = {}) =
        positive(context.getString(res), autoDismiss, action)

    fun negative(text: CharSequence, autoDismiss: Boolean = true, action: (Sheet) -> Unit = {}) {
        negative = SheetAction(text, autoDismiss, action)
    }

    fun negative(@StringRes res: Int, autoDismiss: Boolean = true, action: (Sheet) -> Unit = {}) =
        negative(context.getString(res), autoDismiss, action)

    fun neutral(text: CharSequence, autoDismiss: Boolean = true, action: (Sheet) -> Unit = {}) {
        neutral = SheetAction(text, autoDismiss, action)
    }

    fun neutral(@StringRes res: Int, autoDismiss: Boolean = true, action: (Sheet) -> Unit = {}) =
        neutral(context.getString(res), autoDismiss, action)

    fun checkbox(text: CharSequence, checked: Boolean = false) {
        checkboxes += text to checked
    }

    fun checkbox(@StringRes res: Int, checked: Boolean = false) =
        checkbox(context.getString(res), checked)

    fun content(scrollable: Boolean = true, block: (inflater: LayoutInflater, parent: LinearLayout) -> Unit) {
        content = block
        isContentScrollable = scrollable
    }

    fun content(view: View, scrollable: Boolean = true) =
        content(scrollable) { _, parent -> parent.addView(view) }

    fun grid(items: List<SheetGridItem>, selected: Int = -1, columns: Int = 3, onSelect: (sheet: Sheet, index: Int) -> Unit) {
        grid = SheetGrid(items, selected, columns, onSelect)
    }

    /** A list that scrolls under the header, set up by [block]. It lets go of its rows when the sheet closes. */
    fun list(block: RecyclerView.() -> Unit) {
        list = block
    }

    fun onShow(block: (Sheet) -> Unit) {
        onShow += block
    }

    fun onDismiss(block: () -> Unit) {
        onDismiss += block
    }
}

internal class SheetAction(
    val text: CharSequence,
    val autoDismiss: Boolean,
    val action: (Sheet) -> Unit,
)

internal class SheetGrid(
    val items: List<SheetGridItem>,
    val selected: Int,
    val columns: Int,
    val onSelect: (Sheet, Int) -> Unit,
)

class Sheet internal constructor(
    val dialog: SlideBottomSheetDialog,
    private val binding: DialogSheetBinding,
) {

    fun dismiss() =
        dialog.dismiss()

    fun isChecked(index: Int = 0): Boolean =
        (binding.checkboxes.getChildAt(index) as? CompoundButton)?.isChecked == true

    fun setTitle(text: CharSequence) {
        binding.title.text = text
    }

    fun setPositiveText(text: CharSequence) {
        binding.positive.text = text
    }

    fun setPositiveEnabled(enabled: Boolean) {
        binding.positive.isEnabled = enabled
        binding.positive.alpha = if (enabled) 1f else ResourcesCompat.getFloat(binding.root.resources, SlR.dimen.sl_disabled_alpha)
    }

    fun setNegativeText(text: CharSequence) {
        binding.negative.text = text
    }

    fun setNeutralText(text: CharSequence) {
        binding.neutral.text = text
    }

    /** Shows [text] below the content and scrolls to it, or hides the note when it is empty. */
    fun setNote(text: CharSequence?, isError: Boolean = false) {
        with(binding.note) {
            setTextOrHide(text)
            setNoteLook(isError)
        }
        if (!text.isNullOrEmpty())
            binding.scroll.post { binding.scroll.smoothScrollTo(0, binding.note.bottom) }
    }
}

fun Context.showSheet(block: SheetBuilder.() -> Unit): Sheet {
    val builder = SheetBuilder(this).apply(block)
    val dialog = SlideBottomSheetDialog(this)
    val inflater = LayoutInflater.from(this)
    val binding = DialogSheetBinding.inflate(inflater)
    val sheet = Sheet(dialog, binding)

    with(binding) {
        title.text = builder.title
        val loader = builder.iconLoader
        if (loader != null) {
            icon.imageTintList = null
            icon.layoutParams = icon.layoutParams.apply {
                width = ViewGroup.LayoutParams.MATCH_PARENT
                height = ViewGroup.LayoutParams.MATCH_PARENT
            }
            iconFrame.clipToOutline = true
            icon.loader()
        } else
            icon.setImageResource(builder.icon)
        val markdown = builder.markdown
        if (markdown.isNullOrEmpty())
            message.setTextOrHide(builder.message)
        else
            message.setMarkdownBody(markdown)
        if (builder.isMessageSelectable)
            message.setTextIsSelectable(true)
        note.setTextOrHide(builder.note)
        note.setNoteLook(isError = false)

        val container = if (builder.isContentScrollable) content else fixedContent
        builder.content?.invoke(inflater, container)
        builder.grid?.let { container.addGrid(inflater, it, sheet) }
        builder.list?.let { block ->
            val list = addList(block)
            builder.onDismiss { list.adapter = null }
        }
        content.isVisible = content.isNotEmpty()
        fixedContent.isVisible = fixedContent.isNotEmpty()

        for ((text, checked) in builder.checkboxes)
            ItemSheetCheckboxBinding.inflate(inflater, checkboxes, true).root.apply {
                this.text = text
                isChecked = checked
            }
        checkboxes.isVisible = builder.checkboxes.isNotEmpty()

        positive.bindAction(sheet, builder.positive)
        negative.bindAction(sheet, builder.negative)
        neutral.bindAction(sheet, builder.neutral)
        if (builder.isPositiveDestructive) {
            positive.setBackgroundResource(SlR.drawable.bg_sl_btn_danger)
            positive.setTextColor(ContextCompat.getColor(this@showSheet, SlR.color.sl_danger))
        }
        if (builder.positive == null && builder.negative == null && builder.neutral == null) {
            buttons.visibility = View.GONE
            buttonsDivider.visibility = View.GONE
            scroll.updatePadding(bottom = (4 * root.resources.displayMetrics.density).toInt())
        }
    }

    dialog.setCancelable(builder.cancelable)
    dialog.setCanceledOnTouchOutside(builder.cancelable && builder.cancelOnTouchOutside)
    dialog.setContentView(binding.root)

    val owner = builder.lifecycleOwner ?: findLifecycleOwner()
    val observer = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_DESTROY)
            dialog.dismissImmediately()
    }
    owner?.lifecycle?.addObserver(observer)

    dialog.setOnShowListener {
        binding.playEnterAnimation()
        builder.onShow.forEach { it(sheet) }
    }
    dialog.setOnDismissListener {
        owner?.lifecycle?.removeObserver(observer)
        builder.onDismiss.forEach { it() }
    }
    dialog.show()
    return sheet
}

/** What the sheet holds comes in one after another, each rising a little as the sheet itself slides up. */
private fun DialogSheetBinding.playEnterAnimation() {
    if (!ValueAnimator.areAnimatorsEnabled())
        return
    val offset = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 16f, root.resources.displayMetrics)
    val targets = listOf(message) + content.children.toList() + listOf(note, checkboxes) + fixedContent.children.toList() + listOf(buttons)
    targets.filter { it.isVisible }.forEachIndexed { i, view ->
        view.alpha = 0f
        view.translationY = offset
        view.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(120L + i * 45L)
            .setDuration(360)
            .setInterpolator(DecelerateInterpolator(2f))
            .start()
    }
}

private fun Context.findLifecycleOwner(): LifecycleOwner? =
    generateSequence(this) { (it as? ContextWrapper)?.baseContext }
        .filterIsInstance<LifecycleOwner>()
        .firstOrNull()

private fun LinearLayout.addGrid(inflater: LayoutInflater, grid: SheetGrid, sheet: Sheet) {
    grid.items.chunked(grid.columns).forEachIndexed { rowIndex, row ->
        val rowView = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        addView(rowView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        row.forEachIndexed { columnIndex, item ->
            val index = rowIndex * grid.columns + columnIndex
            ItemSheetGridBinding.inflate(inflater, rowView, true).apply {
                icon.setImageResource(item.icon)
                title.text = item.title
                root.isSelected = index == grid.selected
                root.setOnClickListener {
                    grid.onSelect(sheet, index)
                    sheet.dismiss()
                }
            }
        }
        repeat(grid.columns - row.size) {
            ItemSheetGridBinding.inflate(inflater, rowView, true).root.visibility = View.INVISIBLE
        }
    }
}

/** Adds a list that takes the room the header leaves, where the header is otherwise what gives way. */
private fun DialogSheetBinding.addList(block: RecyclerView.() -> Unit): RecyclerView {
    // The sheet is dragged by the first view in it that scrolls, which has to be the list.
    scroll.isNestedScrollingEnabled = false
    scroll.updateLayoutParams<LinearLayout.LayoutParams> { weight = 0f }
    fixedContent.updateLayoutParams<LinearLayout.LayoutParams> { weight = 1f }

    val list = RecyclerView(root.context).apply {
        clipToPadding = false
        overScrollMode = View.OVER_SCROLL_NEVER
        setPadding(fixedContent.paddingLeft, 0, fixedContent.paddingRight, fixedContent.paddingBottom)
        block()
    }
    fixedContent.setPadding(0, 0, 0, 0)
    fixedContent.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    return list
}

private fun TextView.setTextOrHide(value: CharSequence?) {
    text = value
    visibility = if (value.isNullOrEmpty()) View.GONE else View.VISIBLE
}

/** A body of Markdown in the message's place, in the first ink. A line break in it is kept as one. */
private fun TextView.setMarkdownBody(markdown: String) {
    setTextColor(ContextCompat.getColor(context, SlR.color.sl_text_1))
    Markwon.builder(context)
        .usePlugin(RoundedCodePlugin())
        .usePlugin(object : AbstractMarkwonPlugin() {
            override fun configureVisitor(builder: MarkwonVisitor.Builder) {
                builder.on(SoftLineBreak::class.java) { visitor, _ -> visitor.forceNewLine() }
            }
        })
        .build()
        .setMarkdown(this, markdown)
    visibility = View.VISIBLE
}

private fun TextView.bindAction(sheet: Sheet, action: SheetAction?) {
    if (action == null) {
        visibility = View.GONE
        return
    }
    text = action.text
    setOnClickListener {
        action.action(sheet)
        if (action.autoDismiss)
            sheet.dismiss()
    }
}

/** The note under a sheet's content: a hint with an info icon, or a refusal in the danger ink with a warning. */
internal fun TextView.setNoteLook(isError: Boolean) {
    val ink = ContextCompat.getColor(context, if (isError) SlR.color.sl_danger else SlR.color.sl_text_2)
    val iconInk = ContextCompat.getColor(context, if (isError) SlR.color.sl_danger else SlR.color.sl_text_3)
    setTextColor(ink)
    getTypeface(context, if (isError) R.font.wantedsans_medium else R.font.wantedsans_regular)?.let { typeface = it }
    val size = (NOTE_ICON_DP * resources.displayMetrics.density).toInt()
    val icon = ContextCompat.getDrawable(context, if (isError) SlR.drawable.ic_sl_warning else SlR.drawable.ic_sl_info)?.mutate()
    icon?.setBounds(0, 0, size, size)
    icon?.setTint(iconInk)
    setCompoundDrawablesRelative(icon, null, null, null)
}

private const val NOTE_ICON_DP = 14
