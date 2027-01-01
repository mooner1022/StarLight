package dev.mooner.starlight.ui.widget

import android.content.Context
import android.content.res.ColorStateList
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.FontRes
import androidx.annotation.StringRes
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import dev.mooner.starlight.R
import dev.mooner.starlight.databinding.WidgetPanelBinding
import dev.mooner.starlight.plugincore.widget.WidgetScope
import dev.mooner.starlight.utils.getColorCompat
import kotlin.math.roundToInt
import dev.mooner.configdsl.R as SlR

internal val WidgetScope.isCompact: Boolean
    get() = span.y < 2

/** Whether the widget is half as wide as a phone, which leaves its title and summary a word each. */
internal val WidgetScope.isNarrow: Boolean
    get() = span.x < 4

/** The faces a widget's text is set in: Wanted Sans for words, Maple Mono for figures. */
internal enum class Face(@FontRes val font: Int) {
    REGULAR(R.font.wantedsans_regular),
    MEDIUM(R.font.wantedsans_medium),
    BOLD(R.font.wantedsans_bold),
    MONO(R.font.maple_mono_nl_regular),
}

/** How a state reads: the ink it is written in and, as a pill, the soft surface behind it. */
internal enum class Tone(@ColorRes val ink: Int, @DrawableRes val pill: Int?) {
    OK(SlR.color.sl_ok, SlR.drawable.bg_sl_pill_ok),
    WARN(SlR.color.sl_attn, SlR.drawable.bg_sl_pill_warn),
    ERROR(SlR.color.sl_danger, SlR.drawable.bg_sl_pill_err),
    INFO(SlR.color.sl_info, SlR.drawable.bg_sl_pill_info),
    GOLD(SlR.color.sl_text_gold, SlR.drawable.bg_sl_pill_gold),
    NEUTRAL(SlR.color.sl_text_2, null),
    MUTED(SlR.color.sl_text_3, null),
}

internal fun WidgetScope.panel(@DrawableRes icon: Int, @StringRes title: Int): WidgetPanelBinding =
    inflate(WidgetPanelBinding::inflate).apply {
        panelIcon.setImageResource(icon)
        panelTitle.setText(title)
        panelContent.isVisible = !isCompact
        root.gravity = if (isCompact) Gravity.CENTER_VERTICAL else Gravity.NO_GRAVITY
    }

/** Sets the state at the header's end: a pill when [pill] is set and [tone] has a surface, else plain text. */
internal fun WidgetPanelBinding.setSummary(text: String, tone: Tone, pill: Boolean = tone.pill != null) {
    val context = root.context
    val surface = if (pill) tone.pill else null
    summaryView?.let(panelHeader::removeView)
    panelSummary.apply {
        this.text = text
        isVisible = text.isNotEmpty()
        setTextColor(context.getColorCompat(tone.ink))
        setCompoundDrawablesRelative(null, null, null, null)
        if (surface != null) {
            setBackgroundResource(surface)
            setPadding(context.dp(8), context.dp(3), context.dp(8), context.dp(3))
            textSize = PILL_TEXT_SP
            applyFace(Face.BOLD)
        } else {
            background = null
            setPadding(0, 0, 0, 0)
            textSize = BODY_TEXT_SP
            applyFace(Face.MEDIUM)
        }
    }
}

/** Sets what the header's end tells about the thing drawn in [color]: [text], led by a dot of it. */
internal fun WidgetPanelBinding.setLegend(text: String, @ColorRes color: Int) {
    setSummary(text, Tone.NEUTRAL)
    panelSummary.setLegendDot(color)
}

/** Puts [view] at the header's end in place of the summary, as a chart that takes [weight] times the title's width does. */
internal fun WidgetPanelBinding.setSummaryView(view: View, weight: Float = SUMMARY_VIEW_WEIGHT, height: Int = SUMMARY_VIEW_HEIGHT) {
    panelSummary.isVisible = false
    if (view === summaryView)
        return
    val context = root.context
    summaryView?.let(panelHeader::removeView)
    panelHeader.addView(view, LinearLayout.LayoutParams(0, context.dp(height), weight).apply {
        if (panelTitle.isVisible)
            marginStart = context.dp(8)
    })
}

/** What [setSummaryView] put in place of the summary. */
private val WidgetPanelBinding.summaryView: View?
    get() = panelHeader.getChildAt(panelHeader.indexOfChild(panelSummary) + 1)

internal fun TextView.setLegendDot(@ColorRes color: Int) {
    setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.bg_home_dot, 0, 0, 0)
    compoundDrawablePadding = context.dp(5)
    compoundDrawableTintList = ColorStateList.valueOf(context.getColorCompat(color))
}

/** Fills the panel with [views], a gap apart along the panel's direction. Each that it shows already stays as it is. */
internal fun WidgetPanelBinding.setContent(views: List<View>) {
    panelContent.children.toList()
        .filterNot(views::contains)
        .forEach(panelContent::removeView)
    val horizontal = panelContent.orientation == LinearLayout.HORIZONTAL
    val gap = root.context.dp(if (horizontal) TILE_GAP else CONTENT_GAP)
    views.forEachIndexed { index, view ->
        if (index > 0)
            (view.layoutParams as? LinearLayout.LayoutParams)?.apply {
                if (horizontal) marginStart = gap else topMargin = gap
            }
        if (panelContent.getChildAt(index) !== view) {
            panelContent.removeView(view)
            panelContent.addView(view, index)
        }
    }
}

internal fun WidgetScope.createIcon(@DrawableRes icon: Int, @ColorRes tintRes: Int, size: Int): ImageView =
    ImageView(context).apply {
        layoutParams = LinearLayout.LayoutParams(context.dp(size), context.dp(size))
        setImageResource(icon)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(context.getColorCompat(tintRes)))
    }

internal fun WidgetScope.createText(text: String, sizeSp: Float, @ColorRes colorRes: Int, face: Face = Face.REGULAR): TextView =
    TextView(context).apply {
        this.text = text
        textSize = sizeSp
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        applyFace(face)
        setTextColor(context.getColorCompat(colorRes))
    }

/** A state written as a small pill, led by a 6dp dot when [dot] is set. */
internal fun WidgetScope.createPill(text: String, tone: Tone, dot: Boolean = true): TextView =
    createText(text, PILL_TEXT_SP, tone.ink, Face.BOLD).apply {
        gravity = Gravity.CENTER_VERTICAL
        tone.pill?.let { setBackgroundResource(it) }
        setPadding(context.dp(8), context.dp(3), context.dp(8), context.dp(3))
        if (dot)
            setLegendDot(tone.ink)
    }

/**
 * A row of a list: an L2 block with an optional icon, a [title] and a [value] at its end.
 * The value is written in [tone]'s ink, or as a state pill when [pill] is set, or in Maple Mono when it is a figure.
 */
internal fun WidgetScope.createRow(
    title: String,
    value: String,
    tone: Tone = Tone.NEUTRAL,
    @DrawableRes icon: Int? = null,
    @ColorRes iconTint: Int = SlR.color.sl_text_2,
    @ColorRes titleColor: Int = SlR.color.sl_text_2,
    @ColorRes valueColor: Int = tone.ink,
    fill: Boolean = true,
    pill: Boolean = false,
    mono: Boolean = false,
): LinearLayout =
    LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundResource(SlR.drawable.bg_sl_fill)
        setPadding(context.dp(ROW_PAD), 0, context.dp(ROW_PAD), 0)
        layoutParams = if (fill)
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        else
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, context.dp(ROW_HEIGHT))
        if (icon != null)
            addView(createIcon(icon, iconTint, size = 16))
        addView(createText(title, BODY_TEXT_SP, titleColor).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (icon != null)
                    marginStart = context.dp(8)
            }
        })
        val valueView = when {
            pill && tone.pill != null -> createPill(value, tone)
            mono -> createText(value, MONO_TEXT_SP, valueColor, Face.MONO)
            else -> createText(value, BODY_TEXT_SP, valueColor, Face.MEDIUM)
        }
        addView(valueView.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = context.dp(8)
            }
        })
    }

/** A tile of a row of tiles: an L2 block with an [icon] in [tone]'s ink over a [label] when one is given. */
internal fun WidgetScope.createTile(@DrawableRes icon: Int, tone: Tone, label: String?): LinearLayout =
    LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setBackgroundResource(SlR.drawable.bg_sl_fill)
        // A tile with no label is as narrow as a quarter of a small widget: its icon takes the width.
        val sidePad = if (label == null) 0 else context.dp(4)
        setPadding(sidePad, context.dp(9), sidePad, context.dp(9))
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        addView(createIcon(icon, tone.ink, size = 20))
        if (label != null)
            addView(createText(label, LABEL_TEXT_SP, SlR.color.sl_text_2, Face.MEDIUM).apply {
                gravity = Gravity.CENTER
                setPadding(0, context.dp(4), 0, 0)
            })
    }

internal fun WidgetScope.createMessage(text: String): TextView =
    createText(text, BODY_TEXT_SP, SlR.color.sl_text_3).apply {
        gravity = Gravity.CENTER
        maxLines = 2
        setPadding(context.dp(ROW_PAD), 0, context.dp(ROW_PAD), 0)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
    }

/** What the two ends of a chart stand for, written under it; it begins [indent] px in, as the chart's own plot does. */
internal fun WidgetScope.createAxis(start: String, end: String, indent: Int = 0): LinearLayout =
    LinearLayout(context).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        setPadding(indent, 0, 0, 0)
        addView(createText(start, LABEL_TEXT_SP, SlR.color.sl_text_3).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        addView(createText(end, LABEL_TEXT_SP, SlR.color.sl_text_3))
    }

/** Has the chart take what height the panel has left. */
internal fun <T : View> T.filling(): T = apply {
    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
}

/** Makes the view tap to [action] with a ripple of its own, or plain again when [action] is null. */
internal fun View.setClickAction(action: ((View) -> Unit)?) {
    if (action == null) {
        setOnClickListener(null)
        isClickable = false
        background = null
        return
    }
    val outValue = TypedValue()
    context.theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)
    setBackgroundResource(outValue.resourceId)
    setOnClickListener(action)
}

/** The same for an L2 block, which keeps its surface and takes a pressed state when it can be tapped. */
internal fun View.setTileClickAction(action: ((View) -> Unit)?) {
    if (action == null) {
        setOnClickListener(null)
        isClickable = false
        setBackgroundResource(SlR.drawable.bg_sl_fill)
        return
    }
    setBackgroundResource(SlR.drawable.bg_sl_fill_press)
    setOnClickListener(action)
}

/** How many rows of [rowHeight] dp the panel has room for, beside [reserved] dp for what else it shows. */
internal fun WidgetScope.rowCapacity(rowHeight: Int = ROW_HEIGHT, reserved: Int = 0): Int {
    val rowGap = context.dp(CONTENT_GAP)
    return ((contentHeight - context.dp(reserved) + rowGap) / (context.dp(rowHeight) + rowGap)).coerceAtLeast(1)
}

/** Has a chart of [rows] rows take the height the panel has beside [reserved] dp, as long as no row gets above [maxRowHeight] dp. */
internal fun WidgetScope.fitRows(chart: View, rows: Int, maxRowHeight: Int, reserved: Int) {
    val height = rows * context.dp(maxRowHeight) + (rows - 1) * context.dp(CONTENT_GAP)
    chart.layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, minOf(height, contentHeight - context.dp(reserved)))
}

private val WidgetScope.contentHeight: Int
    get() {
        val resources = context.resources
        val cellHeight = resources.getDimensionPixelSize(R.dimen.widget_cell_height)
        val gap = resources.getDimensionPixelSize(R.dimen.widget_spacing)
        return span.y * cellHeight + (span.y - 1) * gap - context.dp(PANEL_CHROME)
    }

internal fun Context.dp(value: Int): Int =
    (value * resources.displayMetrics.density).roundToInt()

private fun TextView.applyFace(face: Face) {
    typeface = ResourcesCompat.getFont(context, face.font)
    fontFeatureSettings = if (face == Face.MONO) "tnum" else null
}

private const val SUMMARY_VIEW_HEIGHT = 32
private const val SUMMARY_VIEW_WEIGHT = 1.5f
private const val ROW_HEIGHT = 28
private const val ROW_PAD = 10
private const val CONTENT_GAP = 4
private const val TILE_GAP = 6

/** The panel's own height beyond its content, in dp: its vertical padding, header and the margin under it. */
private const val PANEL_CHROME = 52

private const val BODY_TEXT_SP = 12.5f
private const val MONO_TEXT_SP = 12f
private const val PILL_TEXT_SP = 11f
private const val LABEL_TEXT_SP = 11f
