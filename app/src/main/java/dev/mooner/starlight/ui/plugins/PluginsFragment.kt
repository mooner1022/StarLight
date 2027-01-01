/*
 * PluginsFragment.kt created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.ui.plugins

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.SimpleItemAnimator
import com.mikepenz.fastadapter.FastAdapter
import com.mikepenz.fastadapter.GenericItem
import com.mikepenz.fastadapter.adapters.ItemAdapter
import dev.mooner.peekalert.PeekAlert
import dev.mooner.starlight.MainActivity
import dev.mooner.starlight.BuildConfig
import dev.mooner.starlight.R
import dev.mooner.starlight.databinding.FragmentPluginsBinding
import dev.mooner.starlight.databinding.ItemSheetActionBinding
import dev.mooner.starlight.plugincore.Session.pluginManager
import dev.mooner.starlight.plugincore.config.GlobalConfig
import dev.mooner.starlight.plugincore.config.GlobalConfig.getDefaultCategory
import dev.mooner.starlight.plugincore.event.EventHandler
import dev.mooner.starlight.plugincore.event.Events
import dev.mooner.starlight.plugincore.event.on
import dev.mooner.starlight.plugincore.plugin.ApiCompatibility
import dev.mooner.starlight.plugincore.plugin.InstalledPlugin
import dev.mooner.starlight.plugincore.plugin.PluginCategory
import dev.mooner.starlight.plugincore.plugin.PluginInfo
import dev.mooner.starlight.plugincore.plugin.PluginState
import dev.mooner.starlight.plugincore.plugin.StarlightPlugin
import dev.mooner.starlight.ui.common.Sheet
import dev.mooner.starlight.ui.common.showSheet
import dev.mooner.starlight.ui.plugins.setup.PluginSetupPrompter
import dev.mooner.starlight.ui.plugins.setup.pluginsNeedingSetup
import dev.mooner.starlight.ui.plugins.setup.showPluginSetupSheet
import dev.mooner.starlight.ui.plugins.store.PluginStoreActivity
import dev.mooner.starlight.ui.presets.ListRowPosition
import dev.mooner.starlight.ui.presets.setStartIcon
import dev.mooner.starlight.utils.align.Align
import dev.mooner.starlight.utils.align.toGridItems
import dev.mooner.starlight.utils.createFailurePeek
import dev.mooner.starlight.utils.createSuccessPeek
import dev.mooner.starlight.utils.restartApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import dev.mooner.configdsl.R as SlR

class PluginsFragment : Fragment(), View.OnClickListener, PluginListItem.Callback {

    private var _binding: FragmentPluginsBinding? = null
    private val binding get() = _binding!!

    private val listItems: MutableMap<String, PluginListItem> = hashMapOf()
    private var itemAdapter: ItemAdapter<GenericItem>? = null
    private var searchQuery: String = ""

    private val aligns = arrayOf(
        ALIGN_GANADA,
        ALIGN_FILE_SIZE,
    )

    private var alignState: Align<PluginListItem> =
        getAlignByName(
            getDefaultCategory()
                .getString(CONFIG_PLUGINS_ALIGN, DEFAULT_ALIGN.name)
        )?: DEFAULT_ALIGN

    private var isReversed: Boolean =
        getDefaultCategory()
            .getString(CONFIG_PLUGINS_REVERSED)
            .toBoolean()

    private val pickPluginFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null)
            onPluginFilePicked(uri)
    }

    @SuppressLint("CheckResult")
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPluginsBinding.inflate(inflater, container, false)

        itemAdapter = ItemAdapter()
        val fastAdapter = FastAdapter.with(itemAdapter!!)

        binding.apply {
            updateAlignChip()

            alignPlugin.setOnClickListener(this@PluginsFragment)
            searchPlugin.setOnClickListener(this@PluginsFragment)
            searchClose.setOnClickListener(this@PluginsFragment)
            installPlugin.setOnClickListener(this@PluginsFragment)
            // Play builds load no plugin code, so there is nothing to install.
            if (!BuildConfig.DYNAMIC_PLUGINS) {
                installPlugin.visibility = View.GONE
            }

            searchInput.doAfterTextChanged { text ->
                val query = text?.toString()?.trim().orEmpty()
                if (query != searchQuery) {
                    searchQuery = query
                    submitList()
                }
            }
            searchInput.setOnEditorActionListener { view, actionId, _ ->
                if (actionId != EditorInfo.IME_ACTION_SEARCH)
                    return@setOnEditorActionListener false
                requireContext().getSystemService<InputMethodManager>()
                    ?.hideSoftInputFromWindow(view.windowToken, 0)
                view.clearFocus()
                true
            }

            recyclerViewPluginList.layoutManager = LinearLayoutManager(requireContext())
            // FastAdapter tells of a new list by position: rows also found by ID would go missing where they were.
            fastAdapter.setHasStableIds(false)
            recyclerViewPluginList.adapter = fastAdapter
            // A row that changes only takes on another part of its card's shape: no cross-fade for that.
            (recyclerViewPluginList.itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false
        }

        submitList()

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // A plugin can find out at any time that it needs its setup again.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                EventHandler.on<Events.Plugin.SetupRequested>(this) {
                    withContext(Dispatchers.Main) { onPluginsChanged() }
                }
            }
        }
    }

    override fun onViewStateRestored(savedInstanceState: Bundle?) {
        super.onViewStateRestored(savedInstanceState)
        // The text typed comes back on its own and filters the list again, so its bar has to show.
        binding.searchBar.isVisible = binding.searchInput.text.isNotEmpty()
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null)
            submitList()
    }

    override fun onClick(view: View) {
        when(view.id) {
            R.id.align_plugin   -> showAlignDialog()
            R.id.search_plugin  -> setSearchVisible(binding.searchBar.visibility != View.VISIBLE)
            R.id.searchClose    -> setSearchVisible(false)
            R.id.install_plugin -> showInstallSourceSheet()
        }
    }

    override fun onToggle(item: PluginListItem, info: PluginInfo, enabled: Boolean) {
        val dependents = if (enabled) emptyList() else requiredDependentsOf(info.id)
        if (dependents.isEmpty()) {
            setPluginEnabled(item, info, enabled)
            return
        }
        requireContext().showSheet {
            lifecycleOwner = viewLifecycleOwner
            title = getString(R.string.plugin_disable_title, info.name)
            message = getString(R.string.plugin_dependents_warning, dependents.joinToString())
            icon = SlR.drawable.ic_sl_warning
            positive(R.string.plugin_disable) {
                setPluginEnabled(item, info, false)
            }
            negative(R.string.cancel)
            onDismiss { item.tryUpdateView() }
        }
    }

    private fun setPluginEnabled(item: PluginListItem, info: PluginInfo, enabled: Boolean) {
        pluginManager.setPluginEnabled(info.id, enabled)
        if (_binding == null)
            return
        item.tryUpdateView()
        updateNotice()
        updateTitle()
    }

    override fun onRemove(item: PluginListItem, key: String) {
        showRemovePluginDialog(
            requireContext(),
            key,
            onRemoved = { name ->
                onPluginsChanged()
                createSuccessPeek(getString(R.string.plugin_remove_done, name), PeekAlert.Position.Bottom).peek()
            },
            onFailure = { e ->
                onPluginsChanged()
                createFailurePeek(e.message ?: e.toString(), PeekAlert.Position.Bottom).peek()
            }
        )
    }

    override fun onSetup(item: PluginListItem, plugin: StarlightPlugin) {
        requireContext().showPluginSetupSheet(plugin, viewLifecycleOwner) { onPluginsChanged() }
    }

    /**
     * Where a new plugin comes from. The store leads, as that is where "install" takes most people; a file is for a
     * plugin that isn't in it, or a build of one's own.
     */
    private fun showInstallSourceSheet() {
        val context = requireContext()
        lateinit var sheet: Sheet
        sheet = context.showSheet {
            lifecycleOwner = viewLifecycleOwner
            title = getString(R.string.plugin_install_title)
            icon = SlR.drawable.ic_sl_add
            content { inflater, parent ->
                fun source(@DrawableRes icon: Int, @StringRes title: Int, @StringRes description: Int, isMain: Boolean, open: () -> Unit) {
                    val row = ItemSheetActionBinding.inflate(inflater, parent, true)
                    row.icon.setImageResource(icon)
                    row.title.setText(title)
                    row.description.setText(description)
                    if (isMain) {
                        row.root.setCardBackgroundColor(ContextCompat.getColor(context, SlR.color.sl_gold_soft))
                        row.icon.imageTintList = ContextCompat.getColorStateList(context, SlR.color.sl_text_gold)
                    }
                    row.root.setOnClickListener {
                        sheet.dismiss()
                        open()
                    }
                }
                source(SlR.drawable.ic_sl_cloud_download, R.string.plugin_install_from_store,
                    R.string.plugin_install_from_store_description, isMain = true) {
                    startActivity(Intent(context, PluginStoreActivity::class.java))
                }
                source(SlR.drawable.ic_sl_file, R.string.plugin_install_from_file,
                    R.string.plugin_install_from_file_description, isMain = false) {
                    pickPluginFile.launch(arrayOf("*/*"))
                }
            }
        }
    }

    private fun onPluginFilePicked(uri: Uri) {
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val file = runCatching {
                withContext(Dispatchers.IO) { copyToCache(uri) }
            }.getOrElse { e ->
                createFailurePeek(getString(R.string.plugin_install_failed, e.message ?: e.toString()), PeekAlert.Position.Bottom).peek()
                return@launch
            }
            val info = runCatching { context.pluginInstaller().inspect(file) }
                .getOrElse { e ->
                    file.delete()
                    createFailurePeek(getString(R.string.plugin_install_invalid, e.message ?: e.toString()), PeekAlert.Position.Bottom).peek()
                    return@launch
                }
            showInstallDialog(file, info)
        }
    }

    private fun copyToCache(uri: Uri): File {
        val resolver = requireContext().contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            ?.substringAfterLast('/')
            ?.takeIf(String::isNotBlank)
            ?: "plugin.slp"
        val dir = requireContext().cacheDir.resolve("plugin_install").apply {
            deleteRecursively()
            mkdirs()
        }
        val file = dir.resolve(name)
        resolver.openInputStream(uri)!!.use { input ->
            file.outputStream().use(input::copyTo)
        }
        return file
    }

    private fun showInstallDialog(file: File, info: PluginInfo) {
        val current = knownPlugins().find { it.id == info.id }
        val message = buildString {
            append(info.name).append(' ').append(info.displayVersion())
            append('\n').append(info.id)
            if (info.authors.isNotEmpty())
                append(" · ").append(info.authors.joinToString())
            if (info.description.isNotBlank())
                append("\n\n").append(info.description)
            append("\n\n")
            append(when {
                current == null ->
                    getString(R.string.plugin_install_new)
                current.version == info.version ->
                    getString(R.string.plugin_install_reinstall, info.displayVersion())
                current.version > info.version ->
                    getString(R.string.plugin_install_downgrade, current.displayVersion(), info.displayVersion())
                else ->
                    getString(R.string.plugin_install_update, current.displayVersion(), info.displayVersion())
            })
            requireContext().apiCompatibilityText(ApiCompatibility.of(info.apiVersion))?.let { append("\n⚠ ").append(it) }
            val known = knownPlugins().map(PluginInfo::id).toSet()
            val missing = info.dependency.filter { !it.isOptional && it.pluginId !in known }
            if (missing.isNotEmpty())
                append("\n⚠ ").append(getString(R.string.plugin_install_missing_dependencies, missing.joinToString { it.pluginId }))
        }

        val context = requireContext()
        var installed = false
        context.showSheet {
            lifecycleOwner = viewLifecycleOwner
            title = getString(R.string.plugin_install_title)
            this.message = message
            icon = SlR.drawable.ic_sl_plugins
            positive(R.string.plugin_install) {
                installed = true
                viewLifecycleOwner.lifecycleScope.launch {
                    val result = runCatching {
                        withContext(Dispatchers.IO) { pluginManager.install(context.pluginInstaller(), file) }
                    }
                    file.delete()
                    if (_binding == null)
                        return@launch
                    onPluginsChanged()
                    result
                        .onSuccess {
                            createSuccessPeek(getString(R.string.plugin_install_done, info.name), PeekAlert.Position.Bottom).peek()
                            scrollTo(info.id)
                        }
                        .onFailure { e ->
                            createFailurePeek(getString(R.string.plugin_install_failed, e.message ?: e.toString()), PeekAlert.Position.Bottom).peek()
                        }
                }
            }
            negative(R.string.cancel)
            onDismiss {
                if (!installed)
                    file.delete()
            }
        }
    }

    private fun onPluginsChanged() {
        if (_binding == null)
            return
        submitList()
    }

    private fun setSearchVisible(visible: Boolean) {
        val input = binding.searchInput
        val imm = requireContext().getSystemService<InputMethodManager>()
        binding.searchBar.visibility = if (visible) View.VISIBLE else View.GONE
        if (visible) {
            input.requestFocus()
            imm?.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        } else {
            imm?.hideSoftInputFromWindow(input.windowToken, 0)
            input.text.clear()
            input.clearFocus()
        }
    }

    private fun showAlignDialog() =
        requireContext().showSheet {
            lifecycleOwner = viewLifecycleOwner
            title = getString(R.string.align_title)
            icon = SlR.drawable.ic_sl_sort
            grid(aligns.toGridItems(requireContext()), selected = aligns.indexOf(alignState)) { sheet, index ->
                alignState = aligns[index]
                isReversed = sheet.isChecked(0)
                update()
            }
            checkbox(R.string.align_reversed, isReversed)
        }

    private fun getAlignByName(name: String): Align<PluginListItem>? =
        aligns.find { it.name == name }

    private fun collectItems(): List<PluginListItem> {
        val changes = pluginManager.changes
        val entries: Map<String, InstalledPlugin?> = linkedMapOf<String, InstalledPlugin?>().apply {
            for (entry in pluginManager.installed)
                put(entry.key, entry)
            for (key in changes.keys)
                if (key !in this)
                    put(key, null)
        }
        listItems.keys.retainAll(entries.keys)
        return entries.map { (key, entry) ->
            listItems.getOrPut(key) { PluginListItem(key, this) }
                .with(entry, changes[key])
        }
    }

    private fun sortedItems(): List<PluginListItem> {
        val align = alignState.comparator
        val comparator = Comparator<PluginListItem> { a, b -> align.compare(a, b) }
            .let { if (isReversed) it.reversed() else it }

        val query = searchQuery
        return collectItems()
            .filter { item -> query.isEmpty() || item.matches(query) }
            .sortedWith(comparator)
    }

    private fun PluginListItem.matches(query: String): Boolean {
        val info = info
        return name.contains(query, ignoreCase = true) ||
                info?.id?.contains(query, ignoreCase = true) == true ||
                info?.authors?.any { it.contains(query, ignoreCase = true) } == true
    }

    private fun groupByCategory(items: List<PluginListItem>): List<GenericItem> {
        val groups = items.groupBy(PluginListItem::category)
        val order = groups.keys.sortedBy(PluginCategory::ordinal)
        return order.flatMapIndexed { i, category ->
            val members = groups.getValue(category)
            // A category is one card: its header is the top of it, and its plugins are the rest.
            members.forEachIndexed { index, item ->
                item.rowPosition = if (index == members.lastIndex) ListRowPosition.BOTTOM else ListRowPosition.MIDDLE
            }
            listOf(PluginCategoryHeaderItem(category, requireContext().pluginCategoryName(category), members.size, isFirst = i == 0)) + members
        }
    }

    private fun submitList() {
        val items = sortedItems()
        itemAdapter?.set(groupByCategory(items))
        updateEmptyText(isFiltered = searchQuery.isNotEmpty(), isEmpty = items.isEmpty())
        updateNotice()
        updateTitle()
    }

    private fun updateEmptyText(isFiltered: Boolean, isEmpty: Boolean) {
        with(binding.textViewNoPluginYet) {
            when {
                !isEmpty -> visibility = View.GONE
                isFiltered -> {
                    visibility = View.VISIBLE
                    setCompoundDrawablesWithIntrinsicBounds(0, SlR.drawable.ic_sl_search, 0, 0)
                    text = getString(R.string.plugin_search_empty)
                }
                else -> {
                    visibility = View.VISIBLE
                    setCompoundDrawablesWithIntrinsicBounds(0, SlR.drawable.ic_sl_plugins, 0, 0)
                    text = getString(if (BuildConfig.DYNAMIC_PLUGINS) R.string.no_plugins else R.string.plugins_unavailable)
                }
            }
        }
    }

    private fun updateNotice() {
        val isSafeMode = pluginManager.installed.any { it.state == PluginState.SafeMode } ||
                GlobalConfig.category("plugin").getBoolean("safe_mode", false)
        with(binding) {
            when {
                pluginManager.requiresRestart -> {
                    notice.visibility = View.VISIBLE
                    noticeIcon.setImageResource(SlR.drawable.ic_sl_refresh)
                    noticeText.setText(R.string.plugin_notice_restart)
                    noticeAction.setText(R.string.plugin_restart)
                    noticeAction.setOnClickListener { requireContext().restartApplication() }
                }
                isSafeMode -> {
                    notice.visibility = View.VISIBLE
                    noticeIcon.setImageResource(SlR.drawable.ic_sl_shield)
                    noticeText.setText(R.string.plugin_notice_safe_mode)
                    noticeAction.setText(R.string.plugin_safe_mode_off)
                    noticeAction.setOnClickListener {
                        GlobalConfig.edit {
                            category("plugin")["safe_mode"] = false
                        }
                        requireContext().restartApplication()
                    }
                }
                else -> {
                    val pending = pluginsNeedingSetup()
                    if (pending.isEmpty()) {
                        notice.visibility = View.GONE
                        return@with
                    }
                    notice.visibility = View.VISIBLE
                    noticeIcon.setImageResource(SlR.drawable.ic_sl_construction)
                    noticeText.text = resources.getQuantityString(R.plurals.plugin_notice_setup, pending.size, pending.size)
                    noticeAction.setText(R.string.plugin_setup_start)
                    noticeAction.setOnClickListener {
                        PluginSetupPrompter.promptAll(requireContext(), viewLifecycleOwner, pending, onFinished = ::onPluginsChanged)
                    }
                }
            }
        }
    }

    private fun updateTitle() {
        val activity = activity as? MainActivity ?: return
        if (isResumed)
            activity.binding.statusText.text = requireContext().pluginsSubtitle()
    }

    private fun scrollTo(key: String) {
        val position = itemAdapter?.getAdapterPosition(key.hashCode().toLong()) ?: return
        if (position >= 0)
            binding.recyclerViewPluginList.smoothScrollToPosition(position)
    }

    private fun updateAlignChip() {
        binding.alignPlugin.setStartIcon(alignState.icon)
        binding.alignPlugin.text = getString(R.string.aligned_by)
            .format(getString(if (isReversed) alignState.reversedLabel else alignState.label))
    }

    private fun update() {
        updateAlignChip()
        submitList()
        GlobalConfig.edit {
            getDefaultCategory().apply {
                set(CONFIG_PLUGINS_ALIGN, alignState.name)
                set(CONFIG_PLUGINS_REVERSED, isReversed.toString())
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        itemAdapter = null
        listItems.clear()
        _binding = null
    }

    companion object {
        @JvmStatic
        private val ALIGN_GANADA: Align<PluginListItem> = Align(
            name = "가나다 순",
            label = R.string.align_name,
            reversedLabel = R.string.align_name_reversed,
            icon = SlR.drawable.ic_sl_sort,
            comparator = compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        )

        @JvmStatic
        private val ALIGN_FILE_SIZE: Align<PluginListItem> = Align(
            name = "파일 크기 순",
            label = R.string.align_file_size,
            reversedLabel = R.string.align_file_size_reversed,
            icon = SlR.drawable.ic_sl_plugins,
            comparator = compareByDescending { it.entry?.file?.length() ?: 0L }
        )

        @JvmStatic
        private val DEFAULT_ALIGN = ALIGN_GANADA

        const val CONFIG_PLUGINS_ALIGN = "plugins_align_state"
        const val CONFIG_PLUGINS_REVERSED = "plugins_align_reversed"
    }
}
