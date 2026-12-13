package dev.mooner.configdsl

import dev.mooner.configdsl.options.CategoryConfigOption

/**
 * A structure as the two faces of one screen: [status] holds what its owner shows and does now, and [settings] what
 * is saved. See [toFaces].
 *
 * @since 1.3.0
 */
class ConfigFaces internal constructor(
    val status   : ConfigStructure,
    val settings : ConfigStructure,
) {

    /** Whether the status face has anything on it, which one made of developer mode's categories hasn't outside it. */
    val hasStatus: Boolean
        get() = status.any(::isShown)

    /** Whether there is a setting to show. */
    val hasSettings: Boolean
        get() = settings.any(::isShown)

    private fun isShown(option: RootConfigOption<*, *>): Boolean =
        option !is CategoryConfigOption || !option.isDevModeOnly || ConfigDSL.isDevMode()
}

/**
 * Sorts a structure into its two faces by [CategoryConfigOption.FLAG_STATUS].
 *
 * A category with the flag goes to the status face with its items that keep no value
 * ([ConfigOption.storesValue]); those that keep one stay with the settings, in a category of the same id and title.
 * Everything else is a setting. The order within each face is the structure's.
 *
 * The items of a category that is split are handed to its two halves, so use the faces in place of this structure,
 * not next to it.
 *
 * @since 1.3.0
 */
fun ConfigStructure.toFaces(): ConfigFaces {
    val status: MutableList<RootConfigOption<*, *>> = arrayListOf()
    val settings: MutableList<RootConfigOption<*, *>> = arrayListOf()
    for (root in this) {
        if (root !is CategoryConfigOption || !root.isStatus) {
            settings += root
            continue
        }
        val (kept, shown) = root.childOptions.partition(ConfigOption<*, *>::storesValue)
        when {
            kept.isEmpty()  -> status += root
            shown.isEmpty() -> settings += root
            else            -> {
                status += root.withItems(shown)
                settings += root.withItems(kept)
            }
        }
    }
    return ConfigFaces(status, settings)
}
