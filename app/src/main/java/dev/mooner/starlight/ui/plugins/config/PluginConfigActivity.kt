/*
 * PluginConfigActivity.kt created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.ui.plugins.config

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import dev.mooner.configdsl.ConfigStructure
import dev.mooner.configdsl.MutableDataMap
import dev.mooner.configdsl.adapters.ConfigAdapter
import dev.mooner.configdsl.toFaces
import dev.mooner.configdsl.utils.PeekType
import dev.mooner.starlight.databinding.ActivityPluginConfigBinding
import dev.mooner.starlight.logging.bindLogNotifier
import dev.mooner.starlight.plugincore.Session.pluginManager
import dev.mooner.starlight.plugincore.config.data.ConfigData
import dev.mooner.starlight.plugincore.config.data.FileConfig
import dev.mooner.starlight.plugincore.logger.LoggerFactory
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.R
import dev.mooner.starlight.ui.common.confirmLeavingUnsaved
import dev.mooner.starlight.ui.common.setSegmentPicked
import dev.mooner.starlight.ui.settings.dev.pluginScreenSample
import dev.mooner.starlight.utils.ConfigDrafts
import dev.mooner.starlight.utils.bindPageHeader
import dev.mooner.starlight.utils.fitSkyPage
import dev.mooner.starlight.utils.peek
import dev.mooner.starlight.utils.restartIfNotReady
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val LOG = LoggerFactory.logger {  }

class PluginConfigActivity: AppCompatActivity() {

    private val updatedIDs    : MutableMap<String, MutableSet<String>> = hashMapOf()
    /** The values changed and not saved yet, kept through the screen's own end as [updatedIDs] can't be. */
    private val changedData   : MutableDataMap = hashMapOf()
    private var configAdapter : ConfigAdapter? = null
    /** The list of the status face, for a plugin that has one. Nothing on it is saved. */
    private var statusAdapter : ConfigAdapter? = null
    /** Whether the status face is the one shown. */
    private var showsStatus   : Boolean = false

    private lateinit var binding: ActivityPluginConfigBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        // Brought back before the runtime started: start over from the splash, without restoring what needs it.
        if (restartIfNotReady()) {
            super.onCreate(null)
            finish()
            return
        }
        super.onCreate(savedInstanceState)
        binding = ActivityPluginConfigBinding.inflate(layoutInflater)
        setContentView(binding.root)
        fitSkyPage(binding.root, binding.skyHeader, binding.scroll, binding.leave)

        bindLogNotifier()

        val subject = subjectOf(intent)
        val pluginName = subject.name

        val fileConfig = FileConfig(subject.configFile)

        val pluginStructure = runPluginCall(pluginName) { subject.structure() }
        if (pluginStructure == null) {
            finish()
            return
        }
        // What the plugin shows and does now on one face, and its settings on the other: for a plugin that marks
        // categories as status. One that marks none has its settings alone, as before.
        val faces = pluginStructure.toFaces()

        // What was changed and not saved when the screen was last taken down, as on a rotation: put back into the
        // settings read from the file, which is where the screen keeps what isn't saved yet.
        changedData.putAll(ConfigDrafts.decode(savedInstanceState?.getString(STATE_CHANGED)))
        for ((category, values) in changedData) {
            updatedIDs.computeIfAbsent(category) { hashSetOf() } += values.keys
            values.forEach(fileConfig.category(category)::setRaw)
        }

        configAdapter = ConfigAdapter.Builder(this) {
            bind(binding.configRecyclerView)
            onValueUpdated { parentId, id, value, jsonValue ->
                updatedIDs.computeIfAbsent(parentId) { hashSetOf() } += id
                changedData.getOrPut(parentId) { hashMapOf() }[id] = jsonValue
                withContext(Dispatchers.Main) {
                    updateSaveButton()
                }
                runPluginCall(pluginName) { subject.onValueUpdated(id, value) }
                fileConfig.category(parentId).setRaw(id, jsonValue)
            }
            structure { faces.settings }
            configData(fileConfig.getMutableData())
            lifecycleOwner(this@PluginConfigActivity)
        }.build()
        if (faces.hasStatus)
            statusAdapter = ConfigAdapter.Builder(this) {
                bind(binding.statusRecyclerView)
                structure { faces.status }
                configData(fileConfig.getMutableData())
                lifecycleOwner(this@PluginConfigActivity)
            }.build()

        val save: () -> Boolean = save@{
            // The button stays: hidden, there would be no way to save once the setting is put right.
            if (configAdapter?.hasError == true) {
                peek(getString(R.string.config_invalid), PeekType.ERROR)
                return@save false
            }
            fileConfig.push()
            runPluginCall(pluginName) { subject.onSaved(fileConfig, updatedIDs) }
            changedData.clear()
            peek(getString(R.string.config_saved), PeekType.SUCCESS)
            updateSaveButton()
            true
        }
        binding.fabPluginConfig.setOnClickListener { save() }

        bindPageHeader(binding.scroll, binding.skyHeader)

        // By what isn't saved, not by the button: the button is away while the status face is shown.
        confirmLeavingUnsaved(binding.leave, hasChanges = { changedData.isNotEmpty() }, save = save)

        binding.pluginName.text = pluginName

        binding.faces.isVisible = faces.hasStatus && faces.hasSettings
        binding.faceStatus.setOnClickListener { showFace(status = true) }
        binding.faceSettings.setOnClickListener { showFace(status = false) }
        // The status face first, and after the screen is made anew the one that was shown.
        showFace(status = when {
            !faces.hasStatus   -> false
            !faces.hasSettings -> true
            else               -> savedInstanceState?.getBoolean(STATE_STATUS_FACE, true) ?: true
        })
    }

    private fun showFace(status: Boolean) {
        showsStatus = status
        binding.faceStatus.setSegmentPicked(status)
        binding.faceSettings.setSegmentPicked(!status)
        binding.statusRecyclerView.isVisible = status
        binding.configRecyclerView.isVisible = !status
        binding.title.setText(if (status) R.string.plugin_face_status else R.string.title_settings)
        updateSaveButton()
    }

    /** The save button is there while a setting isn't saved, and only on the face the settings are on. */
    private fun updateSaveButton() {
        if (changedData.isNotEmpty() && !showsStatus)
            binding.fabPluginConfig.show()
        else
            binding.fabPluginConfig.hide()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_STATUS_FACE, showsStatus)
        if (changedData.isNotEmpty())
            outState.putString(STATE_CHANGED, ConfigDrafts.encode(changedData))
    }

    /** Whose screen this is: a plugin's, or developer mode's sample of one. */
    private interface Subject {

        val name: String

        val configFile: File

        fun structure(): ConfigStructure

        fun onValueUpdated(id: String, value: Any) {}

        fun onSaved(config: ConfigData, updated: Map<String, Set<String>>) {}
    }

    private fun subjectOf(intent: Intent): Subject {
        val sample = intent.getStringExtra(EXTRA_SAMPLE)
        if (sample != null)
            return object : Subject {
                override val name = "ConfigDSL 미리보기"
                override val configFile = File(cacheDir, "plugin-screen-sample-$sample.json")
                override fun structure() = pluginScreenSample(sample)
            }

        val pluginName = intent.getStringExtra(EXTRA_PLUGIN_NAME)!!
        val pluginId = intent.getStringExtra(EXTRA_PLUGIN_ID)!!
        val plugin = pluginManager.getPluginById(pluginId) ?: error("Failed to find plugin with id: $pluginId, name: $pluginName")
        return object : Subject {
            override val name = pluginName
            override val configFile = File(plugin.getExternalDataDirectory(), PLUGIN_CONFIG_FILE_NAME)
            override fun structure() = plugin.getConfigStructure()
            override fun onValueUpdated(id: String, value: Any) = plugin.onConfigValueUpdated(id, value)
            override fun onSaved(config: ConfigData, updated: Map<String, Set<String>>) = plugin.onConfigUpdated(config, updated)
        }
    }

    private inline fun <T> runPluginCall(pluginName: String, block: () -> T): T? =
        try {
            block()
        } catch (e: Exception) {
            logPluginError(pluginName, e)
            null
        } catch (e: LinkageError) {
            logPluginError(pluginName, e)
            null
        }

    private fun logPluginError(pluginName: String, error: Throwable) =
        LOG.error {
            translate {
                Locale.ENGLISH { "Plugin $pluginName failed while handling its settings: $error" }
                Locale.KOREAN  { "플러그인 $pluginName 의 설정을 처리하다 오류가 났어요: $error" }
            }
        }

    companion object {
        const val EXTRA_PLUGIN_NAME               = "pluginName"
        const val EXTRA_PLUGIN_ID                 = "pluginId"
        /** Developer mode's sample of a plugin's screen, in place of a plugin: which one of them. */
        const val EXTRA_SAMPLE                    = "sample"
        private const val PLUGIN_CONFIG_FILE_NAME = "config-plugin.json"
        private const val STATE_CHANGED           = "changed"
        private const val STATE_STATUS_FACE       = "statusFace"
    }
}