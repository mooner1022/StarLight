package dev.mooner.starlight.ui.common

import android.graphics.Color
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.google.android.material.card.MaterialCardView
import dev.mooner.starlight.R
import dev.mooner.starlight.utils.getTypeface
import dev.mooner.configdsl.R as SlR

/**
 * Shows whether a choice card is picked, the way the app's selection sheets do: the soft gold with its hairline, and
 * a check at the end of a card that has one (the card of item_sheet_option does).
 */
internal fun MaterialCardView.setOptionSelected(selected: Boolean) {
    strokeWidth = resources.getDimensionPixelSize(SlR.dimen.sl_stroke)
    if (selected) {
        strokeColor = ContextCompat.getColor(context, SlR.color.sl_border_gold)
        setCardBackgroundColor(ContextCompat.getColor(context, SlR.color.sl_gold_soft))
    } else {
        strokeColor = Color.TRANSPARENT
        setCardBackgroundColor(ContextCompat.getColor(context, SlR.color.sl_fill_1))
    }
    findViewById<View>(R.id.optionCheck)?.isVisible = selected
}

/**
 * Shows whether an option of a segmented control (see SheetSegmentOption) is the picked one: the gold pill with bold
 * ink, or the track showing through with the medium ink of the others.
 */
internal fun TextView.setSegmentPicked(picked: Boolean) {
    setBackgroundResource(if (picked) SlR.drawable.bg_sl_segment_selected else 0)
    getTypeface(context, if (picked) R.font.wantedsans_bold else R.font.wantedsans_medium)?.let { typeface = it }
    isSelected = picked
}
