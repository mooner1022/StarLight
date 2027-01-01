package dev.mooner.starlight.utils.align

import android.content.Context
import dev.mooner.starlight.ui.common.SheetGridItem

fun <T> Array<Align<T>>.toGridItems(context: Context): List<SheetGridItem> = this.map { item ->
    SheetGridItem(
        icon = item.icon,
        title = context.getString(item.label)
    )
}