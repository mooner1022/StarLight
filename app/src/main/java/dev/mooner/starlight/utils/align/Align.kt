package dev.mooner.starlight.utils.align

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

/** @property name what the choice is saved under, the same in every language. */
data class Align <T>(
    val name: String,
    @StringRes
    val label: Int,
    @StringRes
    val reversedLabel: Int,
    @DrawableRes
    val icon: Int,
    val comparator: Comparator<in T>
)