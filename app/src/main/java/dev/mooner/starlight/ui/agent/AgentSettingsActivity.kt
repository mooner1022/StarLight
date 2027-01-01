package dev.mooner.starlight.ui.agent

import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.widget.SeekBar
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.mooner.configdsl.R as SlR
import dev.mooner.starlight.BuildConfig
import dev.mooner.starlight.R
import dev.mooner.starlight.agent.AgentHub
import dev.mooner.starlight.agent.ApprovalPolicy
import dev.mooner.starlight.agent.provider.ProviderKind
import dev.mooner.starlight.agent.store.AgentStorage
import dev.mooner.starlight.agent.store.ConversationArchive
import dev.mooner.starlight.databinding.ActivityAgentSettingsBinding
import dev.mooner.starlight.databinding.ItemAgentOptionBinding
import dev.mooner.starlight.databinding.ItemAgentProviderBinding
import dev.mooner.starlight.utils.fitPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Providers to connect, and how the agent behaves. */
class AgentSettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAgentSettingsBinding
    private val hub by lazy { AgentHub.get(this) }

    private val exportHistory = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null)
            runHistory({ getString(R.string.agent_history_exported, it) }) {
                contentResolver.openOutputStream(uri)!!.use { ConversationArchive.export(hub.dataDir, it) }
            }
    }
    private val importHistory = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null)
            runHistory({ getString(R.string.agent_history_imported, it.imported, it.skipped) }) {
                contentResolver.openInputStream(uri)!!.use { input ->
                    ConversationArchive.import(
                        input = input,
                        staging = File(hub.dataDir, IMPORT_STAGING),
                        attachmentsDir = File(hub.dataDir, AgentStorage.ATTACHMENTS),
                        exists = { id -> hub.store.get(id) != null },
                        add = hub.store::save,
                    )
                }
            }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAgentSettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        fitPage(binding.root)
        // The rows' ripples stay inside the cards' rounded corners.
        listOf(binding.providers, binding.behaviorGroup, binding.historyGroup).forEach { it.clipToOutline = true }

        binding.back.setOnClickListener { finish() }

        setUpBehavior()
        setUpHistory()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                hub.settings.version.collect {
                    renderProviders()
                    renderLiveUpdates()
                }
            }
        }
    }

    private fun setUpHistory() {
        // Only the shared StarLight folder outlives a reinstall; the app's own folders go with the app.
        val kept = BuildConfig.SHARED_STORAGE && !hub.dataDir.startsWith(filesDir)
        binding.historyBody.setText(if (kept) R.string.agent_history_shared else R.string.agent_history_private)
        binding.exportHistory.setOnClickListener {
            exportHistory.launch("starlight-ai-" + SimpleDateFormat("yyMMdd", Locale.ROOT).format(Date()) + ".zip")
        }
        binding.importHistory.setOnClickListener {
            importHistory.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
        }
    }

    /** Runs [work] off the main thread and says how it went with [done]'s text or the error. */
    private fun <T> runHistory(done: (T) -> String, work: () -> T) {
        lifecycleScope.launch {
            runCatching { withContext(Dispatchers.IO) { work() } }
                .onSuccess { Toast.makeText(this@AgentSettingsActivity, done(it), Toast.LENGTH_SHORT).show() }
                .onFailure { e ->
                    Toast.makeText(this@AgentSettingsActivity, getString(R.string.agent_history_failed, e.message ?: e.toString()),
                        Toast.LENGTH_LONG).show()
                }
        }
    }

    private fun renderProviders() {
        binding.providers.removeAllViews()
        val active = hub.settings.activeProvider()
        for (kind in ProviderKind.entries) {
            val row = ItemAgentProviderBinding.inflate(LayoutInflater.from(this), binding.providers, true)
            val configured = hub.settings.isConfigured(kind)
            styleProvider(row, kind, configured)
            row.name.text = kind.displayName
            row.description.setText(ProviderBrand.description(kind))
            val inUse = configured && kind == active
            val status = when {
                !configured -> null
                kind == ProviderKind.CHATGPT && hub.chatGpt.email != null ->
                    getString(R.string.agent_chatgpt_signed_in, hub.chatGpt.email)
                else -> hub.settings.model(kind)?.let { AgentUi.modelName(hub, kind, it) }
            }
            row.status.text = status
            row.statusRow.isVisible = !status.isNullOrEmpty() || inUse
            row.inUse.isVisible = inUse
            row.root.setOnClickListener { ProviderSheet.show(this, kind) }
        }
    }

    /**
     * The provider's logo in a box of its color, faded until it is connected, and a pill that says so: green once it
     * is, the way it connects until then.
     */
    private fun styleProvider(row: ItemAgentProviderBinding, kind: ProviderKind, configured: Boolean) {
        row.logo.setImageResource(ProviderBrand.logo(kind))
        row.logo.background = ProviderBrand.badge(this, kind)
        row.logo.alpha = if (configured) 1f else UNCONNECTED_ALPHA
        if (configured) {
            row.method.setText(R.string.agent_provider_connected)
            row.method.setBackgroundResource(SlR.drawable.bg_sl_pill_ok)
            row.method.setTextColor(getColor(SlR.color.sl_ok))
        } else {
            row.method.setText(ProviderBrand.method(kind))
            row.method.setBackgroundResource(SlR.drawable.bg_sl_pill_neutral)
            row.method.setTextColor(getColor(SlR.color.sl_text_2))
        }
    }

    private fun setUpBehavior() {
        val options = listOf(
            Triple(ApprovalPolicy.AUTO, R.string.agent_approval_auto, R.string.agent_approval_auto_desc),
            Triple(ApprovalPolicy.ASK_DESTRUCTIVE, R.string.agent_approval_destructive, R.string.agent_approval_destructive_desc),
            Triple(ApprovalPolicy.ASK_WRITES, R.string.agent_approval_writes, R.string.agent_approval_writes_desc),
        )
        val rows = options.map { (policy, title, description) ->
            ItemAgentOptionBinding.inflate(LayoutInflater.from(this), binding.approvals, true).apply {
                this.title.setText(title)
                this.description.setText(description)
                root.setOnClickListener {
                    hub.settings.approvalPolicy = policy
                    renderApproval(policy)
                }
            }
        }
        fun render(policy: ApprovalPolicy) = rows.forEachIndexed { i, row ->
            val picked = options[i].first == policy
            row.check.isVisible = picked
            row.root.isSelected = picked
        }
        approvalRenderer = ::render
        render(hub.settings.approvalPolicy)

        val steps = hub.settings.maxSteps
        binding.maxSteps.progress = (steps / STEP_UNIT - 1).coerceIn(0, binding.maxSteps.max)
        binding.maxStepsValue.text = steps.toString()
        binding.maxSteps.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                val value = (progress + 1) * STEP_UNIT
                binding.maxStepsValue.text = value.toString()
                if (fromUser)
                    hub.settings.maxSteps = value
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar) = Unit
        })

        binding.notify.isChecked = hub.settings.notifyOnFinish
        binding.notifyRow.setOnClickListener {
            binding.notify.isChecked = !binding.notify.isChecked
            hub.settings.notifyOnFinish = binding.notify.isChecked
        }

        binding.webSearch.isChecked = hub.settings.webSearch
        binding.webSearchRow.setOnClickListener {
            binding.webSearch.isChecked = !binding.webSearch.isChecked
            hub.settings.webSearch = binding.webSearch.isChecked
        }
        binding.autoTitles.isChecked = hub.settings.autoTitles
        binding.autoTitlesRow.setOnClickListener {
            binding.autoTitles.isChecked = !binding.autoTitles.isChecked
            hub.settings.autoTitles = binding.autoTitles.isChecked
        }
        binding.liveUpdatesGroup.isVisible = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA
        binding.liveUpdates.isChecked = hub.settings.liveUpdates
        binding.liveUpdatesRow.setOnClickListener {
            binding.liveUpdates.isChecked = !binding.liveUpdates.isChecked
            hub.settings.liveUpdates = binding.liveUpdates.isChecked
            renderLiveUpdates()
        }

        binding.instructions.setText(hub.settings.customInstructions)
        binding.instructions.doAfterTextChanged { hub.settings.customInstructions = it?.toString().orEmpty() }
    }

    override fun onResume() {
        super.onResume()
        // The user may come back from the system's setting for it.
        renderLiveUpdates()
    }

    /** Says so when the system setting keeps the app from showing Live Updates, with a way there. */
    private fun renderLiveUpdates() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA)
            return
        val blocked = getSystemService(NotificationManager::class.java)?.canPostPromotedNotifications() == false
        binding.liveUpdatesStatus.isVisible = hub.settings.liveUpdates && blocked
        binding.liveUpdatesStatus.setOnClickListener {
            runCatching {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }.onFailure {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
        }
    }

    private var approvalRenderer: ((ApprovalPolicy) -> Unit)? = null

    private fun renderApproval(policy: ApprovalPolicy) =
        approvalRenderer?.invoke(policy)

    private companion object {
        /** Where an imported zip is unpacked before its conversations are added. */
        const val IMPORT_STAGING = ".import"
        const val STEP_UNIT = 10
        /** How faint a provider's logo is until the provider is connected. */
        const val UNCONNECTED_ALPHA = 0.6f
    }
}
