/*
 * Created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.ui.projects.config

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import coil.load
import dev.mooner.configdsl.ConfigStructure
import dev.mooner.configdsl.Icon
import dev.mooner.configdsl.MutableDataMap
import dev.mooner.configdsl.R as SlR
import dev.mooner.configdsl.adapters.ConfigAdapter
import dev.mooner.configdsl.config
import dev.mooner.configdsl.findOption
import dev.mooner.configdsl.options.*
import dev.mooner.configdsl.utils.PeekType
import dev.mooner.configdsl.utils.PrimitiveTypedString
import dev.mooner.peekalert.PeekAlert
import dev.mooner.starlight.R
import dev.mooner.starlight.api.ApiLevels
import dev.mooner.starlight.databinding.ActivityProjectConfigBinding
import dev.mooner.starlight.databinding.CardSimpleListItemBinding
import dev.mooner.starlight.logging.bindLogNotifier
import dev.mooner.starlight.plugincore.Session
import dev.mooner.starlight.plugincore.Session.json
import dev.mooner.starlight.plugincore.Session.projectManager
import dev.mooner.starlight.plugincore.config.*
import dev.mooner.starlight.plugincore.config.data.*
import dev.mooner.starlight.plugincore.api.ApiLevel
import dev.mooner.starlight.plugincore.logger.LoggerFactory
import dev.mooner.starlight.plugincore.project.Project
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.ui.common.Sheet
import dev.mooner.starlight.ui.common.confirmLeavingUnsaved
import dev.mooner.starlight.ui.common.leaveConfirmingUnsaved
import dev.mooner.starlight.ui.common.showSheet
import dev.mooner.starlight.ui.projects.ProjectIconPicker
import dev.mooner.starlight.ui.projects.events.EventCatalog
import dev.mooner.starlight.ui.projects.events.showEventPicker
import dev.mooner.starlight.ui.projects.isProjectFolderTaken
import dev.mooner.starlight.utils.*
import dev.mooner.starlight.utils.fitSkyPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import kotlin.properties.Delegates.notNull
import kotlin.time.Duration.Companion.seconds

private val LOG = LoggerFactory.logger {  }

class ProjectConfigActivity: AppCompatActivity() {

    private val changedData: MutableDataMap = hashMapOf()
    /** The allowed event entries chosen but not saved yet. */
    private var pendingEventIds: List<String>? = null
    private var structure: ConfigStructure? = null
    private lateinit var binding: ActivityProjectConfigBinding
    private lateinit var project: Project
    private var configAdapter: ConfigAdapter? = null

    private var projectButtonIDs: Set<String> by notNull()

    /** Saves the changes; false when they can't be. */
    private lateinit var save: () -> Boolean

    override fun onCreate(savedInstanceState: Bundle?) {
        // Brought back before the runtime started: start over from the splash, without restoring what needs it.
        if (restartIfNotReady()) {
            super.onCreate(null)
            finish()
            return
        }
        super.onCreate(savedInstanceState)
        binding = ActivityProjectConfigBinding.inflate(layoutInflater)
        setContentView(binding.root)
        fitSkyPage(binding.root, binding.skyHeader, binding.scroll, binding.leave)

        bindLogNotifier()

        val fabProjectConfig = binding.fabProjectConfig

        val projectName = intent.getStringExtra("projectName")!!
        // Gone under that name when the screen comes back after the rename it started has ended without it.
        project = projectManager.getProjectByName(projectName)
            ?: return finish()

        projectButtonIDs = project
            .getCustomButtons()
            .map { it.first }
            .toSet()

        // What was changed and not saved when the screen was last taken down, as on a rotation.
        savedInstanceState?.let { state ->
            changedData.putAll(ConfigDrafts.decode(state.getString(STATE_CHANGED)))
            pendingEventIds = state.getStringArrayList(STATE_EVENTS)
        }

        configAdapter = ConfigAdapter.Builder(this) {
            lifecycleOwner(this@ProjectConfigActivity)
            bind(binding.configRecyclerView)
            onValueUpdated { parentId, id, data, jsonData ->
                changedData
                    .putIfAbsent(parentId, hashMapOf(id to jsonData))
                    ?.put(id, jsonData)

                withContext(Dispatchers.Main) {
                    if (!fabProjectConfig.isShown)
                        fabProjectConfig.show()
                }
                if (parentId == project.getLanguage().id)
                    languageCall { project.getLanguage().onConfigChanged(id, data) }
                // The levels decide which of the allowed events the project receives.
                if (parentId == API_CATEGORY)
                    withContext(Dispatchers.Main) { updateEventSummary() }
            }
            structure {
                getStruct(project).also { structure = it }
            }
            // A copy: the screen changes what it is given as the user edits, and what isn't saved must not stay in
            // the project's settings.
            configData(ConfigDrafts.editableCopy(project.config.getData())
                .injectApiLevels(project.info.apiLevels)
                .let { ConfigDrafts.overlay(it, changedData) })
        }.build()

        save = save@{
            // The button stays: hidden, there would be no way to save once the setting is put right.
            if (configAdapter?.hasError == true) {
                peek(getString(R.string.config_invalid), PeekType.ERROR)
                return@save false
            }

            pendingEventIds?.let { ids ->
                project.info.allowedEventIds.clear()
                project.info.allowedEventIds += ids
                project.saveInfo()
                pendingEventIds = null
            }
            project.config.edit {
                for ((catId, data) in changedData) {
                    // project.json holds the levels, as it does the allowed events.
                    if (catId == API_CATEGORY && API_LEVELS in data) {
                        project.info.apiLevels = data[API_LEVELS]!!.jsonArray.mapTo(linkedSetOf()) { it.jsonPrimitive.content }
                        project.saveInfo()
                        data -= API_LEVELS
                    }
                    category(catId).apply {
                        data.forEach(::setRaw)
                    }
                }
            }

            languageCall {
                val langConfIds = project.getLanguage().configStructure.map { it.id }
                val filtered = changedData.filter { it.key in langConfIds }
                if (filtered.isNotEmpty())
                    project.getLanguage().onConfigUpdated(filtered)
            }

            changedData.clear()

            createSuccessPeek(getString(R.string.config_saved), PeekAlert.Position.Bottom).peek()
            if (ApiLevels.hasListenerNameClash(project.info.apiLevels, project.info.languageId))
                peek(getString(R.string.api_levels_clash_warning), PeekType.INFO)
            fabProjectConfig.hide()
            true
        }
        fabProjectConfig.setOnClickListener { save() }

        bindPageHeader(binding.scroll, binding.skyHeader)

        confirmLeavingUnsaved(binding.leave, ::hasUnsaved, save)

        val textViewConfigProjectName: TextView = findViewById(R.id.textViewConfigProjectName)
        textViewConfigProjectName.text = projectName
        if (hasUnsaved())
            fabProjectConfig.show()
        else
            fabProjectConfig.hide()
    }

    private fun hasUnsaved(): Boolean =
        changedData.isNotEmpty() || pendingEventIds != null

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (changedData.isNotEmpty())
            outState.putString(STATE_CHANGED, ConfigDrafts.encode(changedData))
        pendingEventIds?.let { outState.putStringArrayList(STATE_EVENTS, ArrayList(it)) }
    }

    /** A call into the project's language, which a plugin may have written: its failure is logged, not thrown. */
    private inline fun languageCall(block: () -> Unit) {
        callPlugin({ project.logger.e("The language failed on a settings change: $it") }, block)
    }

    override fun onDestroy() {
        super.onDestroy()
        configAdapter?.destroy()
        configAdapter = null
    }

    private fun MutableDataMap.injectApiLevels(levelIds: Set<String>?): MutableDataMap {
        val ids = levelIds ?: Session.apiLevelManager.getLevels().map(ApiLevel::id)
        getOrPut(API_CATEGORY) { mutableMapOf() }[API_LEVELS] = JsonArray(ids.map(::JsonPrimitive))
        return this
    }

    private fun currentEventIds(): List<String> =
        pendingEventIds ?: project.info.allowedEventIds.toList()

    /** The levels chosen on this screen, saved or not. */
    private fun currentLevelIds(): Set<String>? =
        changedData[API_CATEGORY]?.get(API_LEVELS)?.jsonArray?.mapTo(linkedSetOf()) { it.jsonPrimitive.content }
            ?: project.info.apiLevels

    private fun eventSummary(): String =
        EventCatalog.summarize(this, currentEventIds(), currentLevelIds())

    private fun updateEventSummary() {
        structure?.findOption(EVENTS_CATEGORY, ALLOWED_EVENTS)?.updateDescription(eventSummary())
    }

    private fun openEventPicker() =
        showEventPicker(currentEventIds(), currentLevelIds()) { ids ->
            if (ids == currentEventIds())
                return@showEventPicker
            pendingEventIds = ids
            updateEventSummary()
            binding.fabProjectConfig.show()
        }

    private fun Project.getCustomButtons(): List<Pair<String, Icon>> {
        return try {
            runCatching {
                config
                    .category("beta_features")
                    .getString("custom_buttons")
                    ?.let<_, List<Map<String, PrimitiveTypedString>>>(json::decodeFromString)
                    ?.map { it["button_id"]!!.castAs<String>() to (Icon.entries.getOrNull(it["button_icon"]!!.castAs<Int>()) ?: Icon.LAYERS) }
                    ?: listOf()
            }.getOrElse {
                config
                    .category("beta_features")
                    .getList("custom_buttons")
                    ?.map<_, ProjectButtonData>(json::decodeFromJsonElement)
                    ?.map { it.id to (it.icon?.let(Icon.entries::getOrNull) ?: Icon.LAYERS) }
                    ?: listOf()
            }
        } catch (e: Exception) {
            logger.warn(translate {
                Locale.ENGLISH { "Failed to parse custom buttons: $e" }
                Locale.KOREAN  { "커스텀 버튼 목록을 불러오지 못함: $e" }
            })
            listOf()
        }
    }

    private fun getStruct(project: Project): ConfigStructure {
        return config {
            category {
                id = "general"
                title = getString(R.string.project_config_general_category)
                textColor = getColor(R.color.text_gold)
                items {
                    info {
                        id = "folder_location"
                        title = getString(R.string.project_config_folder_location_title)
                        description = project.directory.path
                        copyable = true
                        icon = Icon.FOLDER
                    }
                    button {
                        id = "rename_project"
                        title = translate {
                            Locale.ENGLISH { "Rename Project" }
                            Locale.KOREAN  { "프로젝트 이름 변경" }
                        }
                        icon = Icon.EDIT
                        iconTintColor = getColor(SlR.color.sl_info)
                        //iconTintColor = color { "#94A684" }
                        setOnClickListener(::showProjectRenameDialog)
                    }
                    button {
                        id = "change_icon"
                        title = getString(R.string.project_config_icon_title)
                        icon = null
                        iconResId = SlR.drawable.ic_sl_palette
                        setOnClickListener(::showProjectIconDialog)
                    }
                    toggle {
                        id = "shutdown_on_error"
                        title = getString(R.string.project_config_shutdown_on_error_title)
                        defaultValue = true
                        icon = Icon.ERROR
                    }
                    // Read by PluginCore's ProjectImpl, which warns about a run that holds a worker this long.
                    seekbar {
                        id = "slow_run_seconds"
                        title = getString(R.string.project_config_slow_run_title)
                        description = getString(R.string.project_config_slow_run_desc)
                        min = 0
                        max = 120
                        defaultValue = 10
                        icon = Icon.TIMER
                    }
                }
            }
            category {
                id = API_CATEGORY
                title = getString(R.string.api_levels_title)
                textColor = getColor(R.color.text_gold)
                items {
                    multiChoice {
                        id = API_LEVELS
                        title = getString(R.string.api_levels_title)
                        description = getString(R.string.api_levels_description)
                        icon = Icon.LAYERS
                        for (level in Session.apiLevelManager.getLevels())
                            option(level.id, level.name)
                    }
                }
            }
            category {
                id = EVENTS_CATEGORY
                title = getString(R.string.project_config_events_category)
                textColor = getColor(R.color.text_gold)
                items {
                    button {
                        id = ALLOWED_EVENTS
                        title = getString(R.string.event_picker_title)
                        description = eventSummary()
                        icon = Icon.NOTIFICATIONS_ACTIVE
                        iconTintColor = getColor(SlR.color.sl_info)
                        setOnClickListener(::openEventPicker)
                    }
                }
            }
            project.getLanguage().let { language ->
                combine(language.configStructure) { category ->
                    category.id == language.id
                }
            }

            val (changeThreadPoolSize, addCustomButtons) = GlobalConfig.category("beta_features")
                .run { arrayOf(
                    getBoolean("change_thread_pool_size", false),
                    getBoolean("add_custom_buttons", true)
                ) }

            if (changeThreadPoolSize || addCustomButtons) {
                category {
                    id = "beta_features"
                    title = getString(R.string.project_config_beta_features_category)
                    textColor = getColor(R.color.text_gold)
                    items {
                        if (changeThreadPoolSize) {
                            seekbar {
                                id = "thread_pool_size"
                                title = getString(R.string.project_config_thread_pool_size_title)
                                description = getString(R.string.project_config_thread_pool_size_desc)
                                min = 1
                                max = 10
                                defaultValue = project.getLanguage().defaultConcurrency
                                icon = Icon.COMPRESS
                            }
                        }
                        if (addCustomButtons) {
                            list {
                                id = "custom_buttons"
                                title = getString(R.string.project_config_custom_buttons_title)
                                icon = Icon.SETTINGS
                                structure {
                                    string {
                                        id = "button_id"
                                        title = "id"
                                        description = getString(R.string.project_config_button_id_desc)
                                        icon = null
                                        require = { string ->
                                            if (string.isBlank())
                                                getString(R.string.project_config_button_id_blank)
                                            else if (string in projectButtonIDs)
                                                getString(R.string.project_config_button_id_exists)
                                            else null
                                        }
                                    }
                                    spinner {
                                        id = "button_icon"
                                        title = getString(R.string.project_config_button_icon_title)
                                        icon = null
                                        defaultIndex = 0
                                        items = Icon.entries.map(Icon::name)
                                    }
                                }
                                onInflate { view ->
                                    LayoutInflater.from(view.context).inflate(R.layout.card_simple_list_item, view as FrameLayout, true)
                                }
                                onDraw<ProjectButtonData> { view, data ->
                                    val binding = CardSimpleListItemBinding.bind(view.findViewById(R.id.layout_simple_list_item))

                                    binding.title.text = data.id
                                    binding.description.visibility = View.GONE

                                    // An icon a later version added to the end has no place here yet.
                                    val icon = data.icon?.let(Icon.entries::getOrNull) ?: Icon.LAYERS
                                    binding.icon.load(icon.drawableRes)
                                }
                            }
                        }
                    }
                }
            }
            category {
                id = "cautious"
                title = getString(R.string.project_config_cautious_category)
                textColor = color { "#FF865E" }
                items {
                    button {
                        id = "reload_info"
                        title = getString(R.string.project_config_reload_info_title)
                        description = getString(R.string.project_config_reload_info_desc)
                        style = ButtonStyle.DANGER
                        confirm(getString(R.string.project_config_reload_info_confirm))
                        setOnClickListener { _ ->
                            project.loadInfo()
                            peek(getString(R.string.project_config_reload_info_done), PeekType.SUCCESS)
                        }
                        icon = Icon.REFRESH
                        iconTintColor = getColor(SlR.color.sl_danger)
                    }
                    button {
                        id = "interrupt_thread"
                        title = getString(R.string.project_config_interrupt_thread_title)
                        bindDescription(every = 1.seconds) {
                            getString(R.string.project_config_interrupt_thread_desc, project.activeJobs(), project.queuedEvents())
                        }
                        style = ButtonStyle.DANGER
                        confirm { getString(R.string.project_config_interrupt_thread_confirm, project.activeJobs()) }
                        setOnClickListener { _ ->
                            val active = project.activeJobs()
                            val queued = project.queuedEvents()
                            project.stopAllJobs()
                            peek(getString(R.string.project_config_interrupt_thread_done, active, queued), PeekType.SUCCESS)
                        }
                        icon = Icon.LAYERS_CLEAR
                        //backgroundColor = Color.parseColor("#B8DFD8")
                        iconTintColor = getColor(SlR.color.sl_danger)
                    }
                    button {
                        id = "destroy_scope"
                        title = getString(R.string.project_config_destroy_scope_title)
                        description = getString(R.string.project_config_destroy_scope_desc)
                        style = ButtonStyle.DANGER
                        confirm(getString(R.string.project_config_destroy_scope_confirm))
                        setOnClickListener { _ ->
                            leaveConfirmingUnsaved(::hasUnsaved, save) {
                                project.destroy(requestUpdate = isForeground())
                                finish()
                            }
                        }
                        icon = Icon.DEVELOPER_BOARD_OFF
                        //backgroundColor = Color.parseColor("#B8DFD8")
                        iconTintColor = getColor(SlR.color.sl_danger)
                    }
                    button {
                        id = "delete_project"
                        title = getString(R.string.project_config_delete_project_title)
                        style = ButtonStyle.DANGER
                        setOnClickListener { _ ->
                            showSheet {
                                title = getString(R.string.project_config_delete_project_confirm_title)
                                message = getString(R.string.project_config_delete_project_confirm_message)
                                icon = SlR.drawable.ic_sl_delete
                                positive(R.string.delete) {
                                    projectManager.removeProject(
                                        project,
                                        removeFiles = true
                                    )
                                    peek(getString(R.string.project_config_delete_project_done), PeekType.SUCCESS)
                                    finish()
                                }
                                negative(R.string.close)
                            }
                        }
                        icon = Icon.DELETE_SWEEP
                        //backgroundColor = Color.parseColor("#B8DFD8")
                        iconTintColor = getColor(SlR.color.sl_danger)
                    }
                }
            }
        }
    }

    /** Saved as it is chosen, like the name: it is the project's info, not one of the settings the page drafts. */
    private fun showProjectIconDialog() {
        val picker = ProjectIconPicker(this, { project.info.name }, project.info.icon, project.info.iconColor)
        showSheet {
            title = getString(R.string.project_config_icon_title)
            message = getString(R.string.project_config_icon_message)
            icon = SlR.drawable.ic_sl_palette
            content(picker.view)
            positive(R.string.ok) {
                if (picker.icon == project.info.icon && picker.color == project.info.iconColor)
                    return@positive
                project.info.icon = picker.icon
                project.info.iconColor = picker.color
                project.saveInfo()
                project.requestUpdate()
                peek(getString(R.string.project_config_icon_done), PeekType.SUCCESS)
            }
            negative(R.string.cancel)
        }
    }

    private fun showProjectRenameDialog() {
        var name: String? = project.info.name
        var updateMainScript = true

        showSheet {
            title = translate {
                Locale.ENGLISH { "Rename project" }
                Locale.KOREAN  { "프로젝트 이름 변경" }
            }
            message = translate {
                Locale.ENGLISH { "What name should it be changed to?" }
                Locale.KOREAN  { "어떤 이름으로 변경할까요?" }
            }
            icon = SlR.drawable.ic_sl_edit
            note = getString(R.string.project_rename_recompiles)
            configStruct(this@ProjectConfigActivity) {
                struct {
                    category {
                        id = "def"
                        items {
                            string {
                                id = "name"
                                title = getString(R.string.project_config_rename_name_title)
                                icon = Icon.EDIT
                                hint = translate {
                                    Locale.ENGLISH { "Enter name..." }
                                    Locale.KOREAN  { "변경될 이름 입력..." }
                                }
                                require = lambda@{ v ->
                                    if (v.isBlank() || !"(^[-_\\dA-Za-zㄱ-ㅎㅏ-ㅣ가-힣]+$)".toRegex().matches(v)) {
                                        name = null
                                        return@lambda translate {
                                            Locale.ENGLISH { "Illegal name format" }
                                            Locale.KOREAN  { "올바르지 않은 이름 형식이에요" }
                                        }
                                    }
                                    if (projectManager.getProjectByName(v, ignoreCase = true) != null) {
                                        name = null
                                        return@lambda translate {
                                            Locale.ENGLISH { "Name shadowed" }
                                            Locale.KOREAN  { "이미 존재하는 이름이에요." }
                                        }
                                    }
                                    if (isProjectFolderTaken(v, renamed = project)) {
                                        name = null
                                        return@lambda getString(R.string.project_folder_exists)
                                    }
                                    name = v
                                    return@lambda null
                                }
                            }
                            toggle {
                                id = "preserve_main_script"
                                title = getString(R.string.project_config_rename_main_script_title)
                                description = getString(R.string.project_config_rename_main_script_desc)
                                defaultValue = true
                                icon = Icon.FILE
                                setOnValueChangedListener { _, toggle ->
                                    updateMainScript = toggle
                                }
                            }
                        }
                    }
                }
                data {
                    mutableMapOf(
                        "def" to mutableMapOf(
                            "name" to JsonPrimitive(project.info.name)
                        )
                    )
                }
            }
            positive(R.string.ok, autoDismiss = false) { sheet ->
                val newName = name
                    ?: return@positive
                if (newName == project.info.name)
                    return@positive sheet.dismiss()
                leaveConfirmingUnsaved(::hasUnsaved, save) { renameAndLeave(newName, !updateMainScript, sheet) }
            }
            negative(R.string.cancel)
        }
    }

    private fun renameAndLeave(name: String, preserveMainScript: Boolean, sheet: Sheet) {
        sheet.setPositiveEnabled(false)
        lifecycleScope.launch {
            val problem = withContext(Dispatchers.IO) { renameProject(name, preserveMainScript) }
            if (problem != null) {
                sheet.setNote(getString(problem), isError = true)
                sheet.setPositiveEnabled(true)
                return@launch
            }
            peek(translate {
                Locale.ENGLISH { "Successfully renamed project." }
                Locale.KOREAN  { "프로젝트의 이름을 성공적으로 변경했어요." }
            }, PeekType.SUCCESS)
            sheet.dismiss()
            finish()
        }
    }

    /** Renames the project with its folder, which ends the version that runs; returns what to tell when it can't be. */
    @StringRes
    private fun renameProject(name: String, preserveMainScript: Boolean): Int? =
        try {
            project.rename(name, preserveMainScript)
            null
        } catch (e: FileAlreadyExistsException) {
            if (isProjectFolderTaken(name, renamed = project))
                R.string.project_folder_exists
            else
                R.string.project_rename_script_exists
        } catch (e: IOException) {
            LOG.warn { "Failed to rename ${project.info.name} to $name: $e" }
            R.string.project_rename_failed
        } catch (e: IllegalStateException) {
            LOG.warn { "Failed to rename ${project.info.name} to $name: $e" }
            R.string.project_rename_compiling
        }
}

@Serializable
internal data class ProjectButtonData(
    @SerialName("button_id")
    val id: String,
    @SerialName("button_icon")
    val icon: Int? = null,
)

private const val API_CATEGORY = "api"
private const val EVENTS_CATEGORY = "events"
private const val ALLOWED_EVENTS = "allowed_events"
private const val API_LEVELS = "levels"
private const val STATE_CHANGED = "changed"
private const val STATE_EVENTS = "pending_events"
