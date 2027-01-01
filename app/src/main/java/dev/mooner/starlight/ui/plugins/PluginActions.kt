package dev.mooner.starlight.ui.plugins

import android.content.Context
import android.text.format.Formatter
import androidx.annotation.ColorRes
import androidx.lifecycle.LifecycleOwner
import dev.mooner.starlight.R
import dev.mooner.starlight.plugincore.Session.pluginManager
import dev.mooner.starlight.plugincore.plugin.ApiCompatibility
import dev.mooner.starlight.plugincore.plugin.InstalledPlugin
import dev.mooner.starlight.plugincore.plugin.PluginCategory
import dev.mooner.starlight.plugincore.plugin.PluginChange
import dev.mooner.starlight.plugincore.plugin.PluginExclusion
import dev.mooner.starlight.plugincore.plugin.PluginInfo
import dev.mooner.starlight.plugincore.plugin.PluginInstaller
import dev.mooner.starlight.plugincore.plugin.PluginState
import dev.mooner.starlight.plugincore.utils.getStarLightDirectory
import dev.mooner.starlight.ui.common.showSheet
import dev.mooner.starlight.ui.plugins.setup.PluginSetupPrompter
import dev.mooner.starlight.ui.plugins.setup.needsSetup
import java.io.File
import dev.mooner.configdsl.R as SlR

/**
 * What a plugin is up to, for its row and its info screen.
 *
 * [color] is the status as text or an icon; [dot] is the same status as the dot on the plugin's icon, a lighter shade
 * of it that holds up without being read.
 */
internal data class PluginStatus(
    val text: String,
    @ColorRes val color: Int,
    val isProblem: Boolean = false,
    @ColorRes val dot: Int = dotOf(color),
)

internal fun dotOf(@ColorRes color: Int): Int = when (color) {
    SlR.color.sl_ok     -> SlR.color.sl_ok_dot
    SlR.color.sl_attn   -> SlR.color.sl_attn_dot
    SlR.color.sl_danger -> SlR.color.sl_danger_dot
    else                -> SlR.color.sl_fill_3
}

internal fun Context.pluginInstaller(): PluginInstaller =
    PluginInstaller(getStarLightDirectory().resolve("plugins"), filesDir)

internal fun Context.pluginIconFile(id: String): File =
    filesDir.resolve("plugin_data").resolve(id).resolve("assets").resolve("icon.png")

internal fun PluginInfo.displayVersion(): String =
    "v$version"

internal fun Context.pluginCategoryName(category: PluginCategory): String =
    getString(when (category) {
        PluginCategory.MESSENGER -> R.string.plugin_category_messenger
        PluginCategory.ENGINE    -> R.string.plugin_category_engine
        PluginCategory.LIBRARY   -> R.string.plugin_category_library
        PluginCategory.UTILITY   -> R.string.plugin_category_utility
        PluginCategory.DEVTOOLS  -> R.string.plugin_category_devtools
        PluginCategory.OTHER     -> R.string.plugin_category_other
    })

internal fun Context.pluginStatus(entry: InstalledPlugin?, change: PluginChange?): PluginStatus {
    when (change) {
        is PluginChange.Removed ->
            return PluginStatus(getString(R.string.plugin_status_removed), SlR.color.sl_text_2)
        is PluginChange.Installed ->
            return PluginStatus(getString(R.string.plugin_status_installed), SlR.color.sl_attn)
        is PluginChange.Updated ->
            return PluginStatus(
                getString(R.string.plugin_status_updated, "v${change.from}", change.info.displayVersion()),
                SlR.color.sl_attn
            )
        null -> {}
    }
    entry ?: return PluginStatus("", SlR.color.sl_text_2)
    val info = entry.info
    val version = info?.displayVersion().orEmpty()
    val state = entry.state
    if (info != null && !entry.isDuplicate && state !is PluginState.Disabled && !pluginManager.isPluginEnabled(info.id))
        return PluginStatus(getString(R.string.plugin_status_disable_pending), SlR.color.sl_attn)
    return when (state) {
        is PluginState.Loaded ->
            if (state.plugin.needsSetup())
                PluginStatus("${getString(R.string.plugin_status_setup_required)} · $version", SlR.color.sl_attn)
            else
                PluginStatus(
                    listOf(version, info!!.authors.joinToString(), Formatter.formatShortFileSize(this, entry.file.length()))
                        .filter(String::isNotBlank)
                        .joinToString(" · "),
                    SlR.color.sl_ok
                )
        PluginState.Disabled ->
            if (pluginManager.isPluginEnabled(info!!.id))
                PluginStatus(getString(R.string.plugin_status_enable_pending), SlR.color.sl_attn)
            else
                PluginStatus("${getString(R.string.plugin_status_disabled)} · $version", SlR.color.sl_text_2)
        PluginState.SafeMode ->
            PluginStatus("${getString(R.string.plugin_status_safe_mode)} · $version", SlR.color.sl_text_2)
        is PluginState.Excluded ->
            PluginStatus(exclusionText(state.exclusion), SlR.color.sl_attn, isProblem = true)
        is PluginState.Failed ->
            PluginStatus(
                // The whole error when it has no message: the class name alone ("NullPointerException") says too little.
                getString(R.string.plugin_status_failed, state.error.message ?: state.error.toString()),
                SlR.color.sl_danger,
                isProblem = true
            )
        is PluginState.Invalid ->
            PluginStatus(getString(R.string.plugin_status_invalid), SlR.color.sl_danger, isProblem = true)
    }
}

internal fun Context.apiCompatibilityText(compatibility: ApiCompatibility): String? =
    when (compatibility) {
        ApiCompatibility.Compatible -> null
        is ApiCompatibility.RequiresNewerApp ->
            getString(R.string.plugin_api_requires_newer_app, compatibility.required.toString(), compatibility.current.toString())
        is ApiCompatibility.Outdated ->
            getString(R.string.plugin_api_outdated, compatibility.apiVersion.toString(), compatibility.minimum.toString())
    }

internal fun Context.exclusionText(exclusion: PluginExclusion): String =
    when (exclusion) {
        PluginExclusion.Disabled ->
            getString(R.string.plugin_status_disabled)
        is PluginExclusion.IncompatibleApi ->
            when (val reason = exclusion.reason) {
                is ApiCompatibility.RequiresNewerApp ->
                    getString(R.string.plugin_status_requires_newer_app, reason.required.toString())
                is ApiCompatibility.Outdated ->
                    getString(R.string.plugin_status_outdated_api, reason.apiVersion.toString())
                ApiCompatibility.Compatible ->
                    getString(R.string.plugin_status_outdated_api, exclusion.apiVersion.toString())
            }
        is PluginExclusion.MissingDependency ->
            getString(R.string.plugin_status_missing_dependency, exclusion.dependency.pluginId)
        is PluginExclusion.ExcludedDependency ->
            getString(R.string.plugin_status_excluded_dependency, exclusion.dependency.pluginId)
        is PluginExclusion.IncompatibleDependency ->
            getString(
                R.string.plugin_status_incompatible_dependency,
                exclusion.dependency.pluginId,
                exclusion.dependency.supportedVersion,
                exclusion.found.toString()
            )
        is PluginExclusion.DuplicateId ->
            getString(R.string.plugin_status_duplicate, exclusion.kept.name)
        PluginExclusion.CircularDependency ->
            getString(R.string.plugin_status_circular)
    }

internal fun Context.pluginsSubtitle(): String {
    val installed = pluginManager.installed
    val issues = installed.count { it.key !in pluginManager.changes && pluginStatus(it, null).isProblem }
    val count = installed.size + pluginManager.changes.count { (key, change) ->
        change is PluginChange.Installed && installed.none { it.key == key }
    }
    return if (issues == 0)
        getString(R.string.subtitle_plugins).format(count)
    else
        getString(R.string.subtitle_plugins_issues, count, issues)
}

internal fun requiredDependentsOf(id: String): List<String> =
    knownPlugins()
        .filter { info ->
            info.id != id &&
                    pluginManager.isPluginEnabled(info.id) &&
                    info.dependency.any { !it.isOptional && it.pluginId == id }
        }
        .map(PluginInfo::name)

internal fun knownPlugins(): List<PluginInfo> {
    val changes = pluginManager.changes
    val installed = pluginManager.installed
        .filter { !it.isDuplicate && changes[it.key] !is PluginChange.Removed }
        .mapNotNull { changes[it.key]?.info ?: it.info }
    val pending = changes.values
        .filterIsInstance<PluginChange.Installed>()
        .map { it.info }
    return (installed + pending).distinctBy(PluginInfo::id)
}

internal fun LifecycleOwner.showRemovePluginDialog(
    context: Context,
    key: String,
    onRemoved: (name: String) -> Unit,
    onFailure: (e: Throwable) -> Unit,
) {
    val entry = pluginManager.getInstalled(key)
    val info = pluginManager.changes[key]?.info ?: entry?.info
    val name = info?.name ?: entry?.file?.name ?: key
    val dependents = info?.takeUnless { entry?.isDuplicate == true }
        ?.let { requiredDependentsOf(it.id) }
        .orEmpty()
    val message = buildString {
        append(context.getString(R.string.plugin_remove_message))
        if (dependents.isNotEmpty())
            append("\n\n").append(context.getString(R.string.plugin_dependents_warning, dependents.joinToString()))
    }

    val canDeleteData = info != null && entry?.isDuplicate != true
    context.showSheet {
        lifecycleOwner = this@showRemovePluginDialog
        title = context.getString(R.string.plugin_remove_title, name)
        this.message = message
        icon = SlR.drawable.ic_sl_delete
        if (canDeleteData)
            checkbox(R.string.plugin_remove_delete_data)
        positive(R.string.plugin_remove) { sheet ->
            val deleteData = canDeleteData && sheet.isChecked()
            runCatching { pluginManager.uninstall(context.pluginInstaller(), key, keepData = !deleteData) }
                .onSuccess {
                    // A reinstall should ask for its setup again.
                    info?.id?.let(PluginSetupPrompter::forgetPutOff)
                    onRemoved(name)
                }
                .onFailure(onFailure)
        }
        negative(R.string.cancel)
    }
}
