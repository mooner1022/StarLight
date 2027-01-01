package dev.mooner.starlight.ui.projects

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.annotation.ColorInt
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import coil.dispose
import dev.mooner.starlight.R
import dev.mooner.starlight.plugincore.project.ProjectInfo
import dev.mooner.starlight.ui.common.showColorPickerSheet
import dev.mooner.starlight.utils.dp
import java.util.Locale
import dev.mooner.configdsl.R as SlR

/**
 * What a project shows as in the list: an icon the user chose, or the first letter of its name, in a color the user
 * chose. `project.json` holds the two as keys (`ProjectInfo.icon`, `ProjectInfo.iconColor`); the drawables and the
 * colors are here. The color is one of the [tones] by its key, or any color as `#RRGGBB`. A key that isn't here shows
 * as none was chosen.
 */
internal object ProjectIcons {

    class Glyph(val key: String, @DrawableRes val drawable: Int)

    /** A color of an icon: the ink of the icon, the surface under it, and the dot that stands for it in the picker. */
    class Tone(
        val key: String,
        @ColorRes val ink: Int,
        @ColorRes val soft: Int,
        @ColorRes val swatch: Int,
        @StringRes val label: Int,
    )

    val glyphs: List<Glyph> = listOf(
        Glyph("chat", SlR.drawable.ic_sl_chat),
        Glyph("reply", SlR.drawable.ic_sl_reply),
        Glyph("mail", SlR.drawable.ic_sl_mail),
        Glyph("bell", SlR.drawable.ic_sl_bell),
        Glyph("users", SlR.drawable.ic_sl_users),
        Glyph("user", SlR.drawable.ic_sl_user),
        Glyph("heart", SlR.drawable.ic_sl_heart),
        Glyph("star", SlR.drawable.ic_sl_star),
        Glyph("sparkle", SlR.drawable.ic_sl_sparkle),
        Glyph("thinking", SlR.drawable.ic_sl_thinking),
        Glyph("bookmark", SlR.drawable.ic_sl_bookmark),
        Glyph("code", SlR.drawable.ic_sl_code),
        Glyph("tools", SlR.drawable.ic_sl_tools),
        Glyph("server", SlR.drawable.ic_sl_server),
        Glyph("cloud", SlR.drawable.ic_sl_cloud),
        Glyph("link", SlR.drawable.ic_sl_link),
        Glyph("key", SlR.drawable.ic_sl_key),
        Glyph("shield", SlR.drawable.ic_sl_shield),
        Glyph("calendar", SlR.drawable.ic_sl_calendar),
        Glyph("clock", SlR.drawable.ic_sl_clock),
        Glyph("pulse", SlR.drawable.ic_sl_pulse),
        Glyph("image", SlR.drawable.ic_sl_image),
        Glyph("eco", SlR.drawable.ic_sl_eco),
    )

    /**
     * Gold first: the color of a project that has none chosen. Not red or amber, which the status dot speaks in, and
     * not teal (sl_log_verbose), which by night is the blue.
     */
    val tones: List<Tone> = listOf(
        Tone("gold", SlR.color.sl_text_gold, SlR.color.sl_gold_soft, SlR.color.sl_gold_deep, R.string.project_icon_color_gold),
        Tone("green", SlR.color.sl_ok, SlR.color.sl_ok_soft, SlR.color.sl_ok_dot, R.string.project_icon_color_green),
        Tone("blue", SlR.color.sl_info, SlR.color.sl_info_soft, SlR.color.sl_info_dot, R.string.project_icon_color_blue),
        Tone("purple", SlR.color.sl_log_debug, R.color.project_icon_purple_soft, SlR.color.sl_log_debug, R.string.project_icon_color_purple),
        Tone("gray", SlR.color.sl_text_2, SlR.color.sl_fill_2, SlR.color.sl_text_3, R.string.project_icon_color_gray),
    )

    fun glyph(key: String?): Glyph? =
        glyphs.find { it.key == key }

    fun tone(key: String?): Tone =
        tones.find { it.key == key } ?: tones.first()

    /** The ink of an icon and the surface under it, as they are drawn. */
    class Colors(@ColorInt val ink: Int, @ColorInt val soft: Int)

    /** What [key] draws with: one of the [tones], or the color it spells, made readable on the surface it is on. */
    fun colors(context: Context, key: String?): Colors {
        val custom = parseColor(key)
        if (custom == null) {
            val tone = tone(key)
            return Colors(context.getColor(tone.ink), context.getColor(tone.soft))
        }
        val surface = context.getColor(SlR.color.sl_surface)
        val isDark = ColorUtils.calculateLuminance(surface) < 0.5
        val ink = readableOn(surface, custom, isDark)
        // The share of their ink the soft surfaces of the tones have: sl_ok_soft, sl_info_soft.
        return Colors(ink, ColorUtils.setAlphaComponent(ink, if (isDark) 0x24 else 0x1C))
    }

    /** The color `#RRGGBB` spells; `null` for a tone's key and for anything else. */
    fun parseColor(key: String?): Int? {
        if (key == null || key.length != 7 || key[0] != '#' || !key.drop(1).all { it.isDigit() || it.lowercaseChar() in 'a'..'f' })
            return null
        return key.substring(1).toIntOrNull(16)?.let { it or 0xFF000000.toInt() }
    }

    fun colorKey(@ColorInt color: Int): String =
        String.format(Locale.ROOT, "#%06X", color and 0xFFFFFF)

    /** Whether [text] names a color: the key of one of the [tones], or `#RRGGBB`. */
    fun isColor(text: String): Boolean =
        tones.any { it.key == text } || parseColor(text) != null

    /** A color [isColor] took, as `project.json` holds it: nothing for the first tone, which is what none means. */
    fun storedColor(text: String): String? =
        parseColor(text)?.let(::colorKey) ?: text.takeIf { it != tones.first().key }

    /**
     * [color] with its lightness moved until it reads on [surface] as the tones' ink does (4.5:1): darker by day,
     * lighter by night. Its hue stays.
     */
    private fun readableOn(@ColorInt surface: Int, @ColorInt color: Int, isDark: Boolean): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color, hsl)
        var ink = color
        while (ColorUtils.calculateContrast(ink, surface) < MIN_CONTRAST && hsl[2] > 0f && hsl[2] < 1f) {
            hsl[2] = (hsl[2] + if (isDark) LIGHTNESS_STEP else -LIGHTNESS_STEP).coerceIn(0f, 1f)
            ink = ColorUtils.HSLToColor(hsl)
        }
        return ink
    }

    /** The colors the palette offers before the wheel. */
    val palette: IntArray = intArrayOf(
        0xFFE5484D.toInt(), 0xFFF0803A.toInt(), 0xFFE0A100.toInt(), 0xFF8FB82E.toInt(),
        0xFF38B874.toInt(), 0xFF1FA89A.toInt(), 0xFF23A6C9.toInt(), 0xFF3B82E6.toInt(),
        0xFF5B63E0.toInt(), 0xFF8B5CF0.toInt(), 0xFFC657D6.toInt(), 0xFFE05C9E.toInt(),
        0xFF9A7355.toInt(), 0xFF7A808A.toInt(),
    )

    private const val MIN_CONTRAST = 4.5
    private const val LIGHTNESS_STEP = 0.02f

    /** The first letter of a project's name, as it stands in for an icon. */
    fun letter(name: String): String {
        val trimmed = name.trim()
        if (trimmed.isEmpty())
            return "?"
        return String(Character.toChars(trimmed.codePointAt(0))).uppercase()
    }
}

/** Shows [info]'s icon in this view, and its color on [box]: the view that has the icon box as its background. */
internal fun ImageView.loadProjectIcon(info: ProjectInfo, box: View = this) =
    loadProjectIcon(info.name, info.icon, info.iconColor, box)

internal fun ImageView.loadProjectIcon(name: String, iconKey: String?, colorKey: String?, box: View = this) {
    val colors = ProjectIcons.colors(context, colorKey)
    // An image this view was still loading would come in over the icon.
    dispose()
    box.backgroundTintList = ColorStateList.valueOf(colors.soft)
    val glyph = ProjectIcons.glyph(iconKey)
    if (glyph != null) {
        imageTintList = ColorStateList.valueOf(colors.ink)
        setImageResource(glyph.drawable)
    } else {
        imageTintList = null
        setImageDrawable(LetterDrawable(context, ProjectIcons.letter(name), colors.ink))
    }
}

/** A letter in the middle of its bounds, at one size whatever the bounds are: it may reach past them. */
internal class LetterDrawable(context: Context, private val letter: String, @ColorInt ink: Int) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        color = ink
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, LETTER_SIZE_DP, context.resources.displayMetrics)
        typeface = ResourcesCompat.getFont(context, R.font.wantedsans_bold)
    }
    private val inkBounds = Rect().also { paint.getTextBounds(letter, 0, letter.length, it) }

    override fun draw(canvas: Canvas) {
        val bounds = bounds
        canvas.drawText(letter, bounds.exactCenterX(), bounds.exactCenterY() - inkBounds.exactCenterY(), paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int =
        PixelFormat.TRANSLUCENT

    private companion object {
        const val LETTER_SIZE_DP = 17f
    }
}

/**
 * The colors in a row over the icons in a grid: the tones, then one that opens the palette for any color. The icon
 * chosen stands in its box in the color chosen, as the project will in the list; the others are bare. The first of the icons is the letter of [name],
 * which is what a project has when no icon is chosen.
 */
internal class ProjectIconPicker(
    private val context: Context,
    private val name: () -> String,
    icon: String?,
    color: String?,
) {
    /** The key of the icon chosen; `null` for the letter. */
    var icon: String? = ProjectIcons.glyph(icon)?.key
        private set

    /** The key of the color chosen, or the color itself as `#RRGGBB`; `null` for the first tone, gold. */
    var color: String? = ProjectIcons.parseColor(color)?.let(ProjectIcons::colorKey)
        ?: ProjectIcons.tone(color).key.takeIf { it != ProjectIcons.tones.first().key }
        private set

    private val swatches = ArrayList<Pair<FrameLayout, ProjectIcons.Tone>>()
    private lateinit var paletteRing: FrameLayout
    private lateinit var paletteDot: View
    private val tiles = ArrayList<Pair<ImageView, ProjectIcons.Glyph?>>()

    val view: LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        addView(row().apply {
            for (tone in ProjectIcons.tones)
                addView(swatch(tone), cellParams(dp(SWATCH_ROW_DP)))
            addView(paletteSwatch(), cellParams(dp(SWATCH_ROW_DP)))
        })
        val keys: List<ProjectIcons.Glyph?> = listOf<ProjectIcons.Glyph?>(null) + ProjectIcons.glyphs
        for ((index, rowKeys) in keys.chunked(COLUMNS).withIndex())
            addView(row().apply {
                for (glyph in rowKeys)
                    addView(tile(glyph), cellParams(dp(TILE_ROW_DP)))
                // A last row that is short keeps its columns.
                repeat(COLUMNS - rowKeys.size) { addView(View(context), cellParams(dp(TILE_ROW_DP))) }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = if (index == 0) dp(8) else 0
            })
    }

    init {
        refresh()
    }

    /** Shows what is chosen, and the letter of the name as it is now. */
    fun refresh() {
        val custom = ProjectIcons.parseColor(color)
        val tone = ProjectIcons.tone(color)
        val colors = ProjectIcons.colors(context, color)
        val plain = context.getColor(SlR.color.sl_text_2)
        for ((swatch, swatchTone) in swatches) {
            val selected = custom == null && swatchTone.key == tone.key
            swatch.isSelected = selected
            swatch.background = if (selected) ring(context.getColor(swatchTone.swatch)) else null
        }
        // The palette's dot is the color made there while that is the one chosen, and every color otherwise.
        paletteRing.isSelected = custom != null
        paletteRing.background = custom?.let(::ring)
        paletteDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            if (custom != null)
                setColor(custom)
            else {
                gradientType = GradientDrawable.SWEEP_GRADIENT
                setColors(RAINBOW)
            }
        }
        for ((tile, glyph) in tiles) {
            val selected = glyph?.key == icon
            tile.isSelected = selected
            tile.backgroundTintList = ColorStateList.valueOf(if (selected) colors.soft else 0)
            val color = if (selected) colors.ink else plain
            if (glyph != null)
                tile.imageTintList = ColorStateList.valueOf(color)
            else
                tile.setImageDrawable(LetterDrawable(context, ProjectIcons.letter(name()), color))
        }
    }

    private fun row(): LinearLayout =
        LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }

    private fun cellParams(height: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, height, 1f)

    /** A cell as wide as its column, pressed anywhere in it, with [content] in its middle. */
    private fun cell(content: View, size: Int, description: CharSequence, onClick: () -> Unit): FrameLayout =
        FrameLayout(context).apply {
            addView(content, FrameLayout.LayoutParams(size, size, Gravity.CENTER))
            contentDescription = description
            isClickable = true
            isFocusable = true
            setOnClickListener {
                onClick()
                refresh()
            }
        }

    private fun swatch(tone: ProjectIcons.Tone): FrameLayout {
        val holder = FrameLayout(context)
        val dot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(context.getColor(tone.swatch))
            }
        }
        holder.addView(dot, FrameLayout.LayoutParams(dp(SWATCH_DOT_DP), dp(SWATCH_DOT_DP), Gravity.CENTER))
        swatches += holder to tone
        return cell(holder, dp(SWATCH_RING_DP), context.getString(tone.label)) {
            color = tone.key.takeIf { it != ProjectIcons.tones.first().key }
        }
    }

    /** Opens the palette: its colors, or any color from the wheel. What is picked there is the color chosen. */
    private fun paletteSwatch(): FrameLayout {
        paletteRing = FrameLayout(context)
        paletteDot = View(context)
        paletteRing.addView(paletteDot, FrameLayout.LayoutParams(dp(SWATCH_DOT_DP), dp(SWATCH_DOT_DP), Gravity.CENTER))
        return cell(paletteRing, dp(SWATCH_RING_DP), context.getString(R.string.project_icon_color_custom)) {
            context.showColorPickerSheet(
                title = context.getString(R.string.project_icon_color_title),
                colors = ProjectIcons.palette.associateWith { IntArray(0) },
                selected = ProjectIcons.parseColor(color),
                allowCustom = true,
                allowAlpha = false,
            ) { picked ->
                if (picked != null) {
                    color = ProjectIcons.colorKey(picked)
                    refresh()
                }
            }
        }
    }

    private fun tile(glyph: ProjectIcons.Glyph?): FrameLayout {
        val box = ImageView(context).apply {
            setBackgroundResource(SlR.drawable.bg_sl_entity_icon)
            val padding = (resources.getDimensionPixelSize(SlR.dimen.sl_entity_icon) -
                    resources.getDimensionPixelSize(SlR.dimen.sl_icon_22)) / 2
            setPadding(padding, padding, padding, padding)
            scaleType = ImageView.ScaleType.FIT_CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            if (glyph != null)
                setImageResource(glyph.drawable)
        }
        tiles += box to glyph
        val description = glyph?.key ?: context.getString(R.string.project_icon_letter)
        return cell(box, context.resources.getDimensionPixelSize(SlR.dimen.sl_entity_icon), description) {
            icon = glyph?.key
        }
    }

    /** The ring around the color chosen, in that color. */
    private fun ring(@ColorInt color: Int): Drawable =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0)
            setStroke(dp(2), color)
        }

    private companion object {
        const val COLUMNS = 6
        const val SWATCH_ROW_DP = 44
        const val SWATCH_RING_DP = 34
        const val SWATCH_DOT_DP = 22
        const val TILE_ROW_DP = 50
        val RAINBOW = intArrayOf(
            0xFFE5484D.toInt(), 0xFFE0A100.toInt(), 0xFF38B874.toInt(), 0xFF23A6C9.toInt(),
            0xFF5B63E0.toInt(), 0xFFC657D6.toInt(), 0xFFE5484D.toInt(),
        )
    }
}
