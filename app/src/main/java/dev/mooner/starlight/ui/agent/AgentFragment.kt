package dev.mooner.starlight.ui.agent

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.mooner.starlight.R
import dev.mooner.configdsl.R as SlR
import dev.mooner.starlight.agent.AgentHub
import dev.mooner.starlight.agent.model.Part
import dev.mooner.starlight.agent.model.RunState
import dev.mooner.starlight.agent.runtime.AgentNotifier
import dev.mooner.starlight.agent.runtime.LiveRun
import dev.mooner.starlight.agent.store.ConversationSummary
import dev.mooner.starlight.databinding.FragmentAgentBinding
import dev.mooner.starlight.databinding.ItemAgentConversationBinding
import dev.mooner.starlight.databinding.ItemAgentMoreBinding
import dev.mooner.starlight.databinding.ItemAgentSuggestionBinding
import dev.mooner.starlight.ui.common.showSheet
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The AI tab: a place to start a request, see what is running, and go back to conversations. */
class AgentFragment : Fragment() {

    private var _binding: FragmentAgentBinding? = null
    private val binding get() = _binding!!
    private val hub by lazy { AgentHub.get(requireContext()) }

    private var composer: Composer? = null
    /** Attachments picked here go to the conversation the next message starts. */
    private var draftId: String? = null
    /** How many conversations that aren't working are listed; the last row shows more. */
    private var shownCount = ConversationListing.PAGE

    private val pickImages = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { composer?.onPicked(it) }
    private val pickFiles = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { composer?.onPicked(it) }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAgentBinding.inflate(inflater, container, false)
        draftId = savedInstanceState?.getString(KEY_DRAFT)
        shownCount = savedInstanceState?.getInt(KEY_SHOWN, ConversationListing.PAGE) ?: ConversationListing.PAGE
        // Rows are pressed up to the card's rounded corners.
        binding.running.clipToOutline = true
        binding.conversations.clipToOutline = true

        composer = Composer(
            binding = binding.composer,
            scope = viewLifecycleOwner.lifecycleScope,
            conversationId = { draftId ?: hub.runtime.newConversationId().also { draftId = it } },
            pickImages = pickImages,
            pickFiles = pickFiles,
            activity = { activity as? androidx.appcompat.app.AppCompatActivity },
            onSend = ::start,
            onStop = {},
        )
        binding.model.setOnClickListener { showModelSheet() }
        binding.connect.setOnClickListener { openSettings() }
        binding.settings.setOnClickListener { openSettings() }
        binding.newChat.setOnClickListener { startActivity(AgentChatActivity.intent(requireContext(), null)) }
        addSuggestions()
        observe()
        return binding.root
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_DRAFT, draftId)
        outState.putInt(KEY_SHOWN, shownCount)
    }

    override fun onDestroyView() {
        composer = null
        _binding = null
        super.onDestroyView()
    }

    private fun observe() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // The streamed text isn't shown here; redraw only when a run's phase changes.
                val phases = hub.runtime.live
                    .map { runs -> runs.mapValues { (_, run) -> run.copy(text = "", thinking = "") } }
                    .distinctUntilChanged()
                combine(hub.store.summaries, phases, hub.settings.version) { summaries, live, _ -> summaries to live }
                    .collect { (summaries, live) -> render(summaries, live) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshHeader()
    }

    /** The main screen sets its header when the tab changes; keep it current while this tab shows. */
    private fun refreshHeader() {
        if (isResumed)
            (activity as? dev.mooner.starlight.MainActivity)?.onPageChanged(R.id.nav_agent)
    }

    private fun render(summaries: List<ConversationSummary>, live: Map<String, LiveRun>) {
        refreshHeader()
        val summary = AgentUi.modelSummary(requireContext(), hub)
        val ready = summary != null
        binding.model.isVisible = ready
        binding.model.text = summary
        binding.composer.root.isVisible = ready
        binding.connect.isVisible = !ready
        val lost = hub.settings.lostProvider
        if (!ready && lost != null) {
            // Not "connect an AI": one was connected and chosen, and others may still be.
            binding.heroTitle.text = getString(R.string.agent_subtitle_lost, lost.displayName)
            binding.heroBody.setText(R.string.agent_lost_body)
        } else {
            binding.heroTitle.setText(if (ready) R.string.agent_hero_title else R.string.agent_setup_title)
            binding.heroBody.setText(if (ready) R.string.agent_hero_body else R.string.agent_setup_body)
        }
        binding.suggestionsScroll.isVisible = ready

        val page = ConversationListing.page(summaries, live.keys, shownCount)
        binding.runningTitle.isVisible = page.running.isNotEmpty()
        binding.running.isVisible = page.running.isNotEmpty()
        binding.running.removeAllViews()
        for (item in page.running)
            addRow(binding.running, item, live[item.id])

        binding.conversations.removeAllViews()
        binding.conversations.isVisible = page.others.isNotEmpty() || page.more > 0
        for (item in page.others)
            addRow(binding.conversations, item, null)
        // The older ones are kept and counted in the header; this is the way to them.
        if (page.more > 0) {
            addDivider(binding.conversations, inset = false)
            ItemAgentMoreBinding.inflate(layoutInflater, binding.conversations, true).root.apply {
                text = resources.getQuantityString(R.plurals.agent_list_more, page.more, page.more)
                setOnClickListener {
                    shownCount += ConversationListing.PAGE
                    render(summaries, live)
                }
            }
        }
        binding.empty.isVisible = summaries.isEmpty()
    }

    private fun addRow(parent: ViewGroup, item: ConversationSummary, run: LiveRun?) {
        val context = requireContext()
        if (parent.childCount > 0)
            addDivider(parent, inset = true)
        val row = ItemAgentConversationBinding.inflate(layoutInflater, parent, true)
        row.title.text = item.title
        row.preview.text = run?.let { AgentNotifier.phaseText(context, it) } ?: item.preview.ifEmpty { "…" }
        row.meta.text = listOfNotNull(AgentUi.relativeTime(context, item.updatedAt), item.project).joinToString(" · ")
        val state = when {
            run?.phase == LiveRun.Phase.APPROVAL || item.state == RunState.WAITING_APPROVAL -> RowState.APPROVAL
            run != null                                                                     -> RowState.RUNNING
            item.state == RunState.INTERRUPTED                                              -> RowState.INTERRUPTED
            item.state == RunState.ERROR                                                    -> RowState.ERROR
            // Stopped at the step limit: not finished, though nothing is working on it.
            item.paused                                                                     -> RowState.PAUSED
            else                                                                            -> null
        }
        row.state.isVisible = state != null
        if (state != null) {
            row.state.setText(state.label)
            row.state.setBackgroundResource(state.surface)
            row.state.setTextColor(ContextCompat.getColor(context, state.ink))
        }
        if (run != null)
            row.icon.imageTintList = ContextCompat.getColorStateList(context, SlR.color.sl_info)
        row.root.setOnClickListener { startActivity(AgentChatActivity.intent(context, item.id)) }
        row.root.setOnLongClickListener {
            showRowMenu(row.root, item)
            true
        }
    }

    /** The hairline between two rows of a list card; between conversations it starts where their text does. */
    private fun addDivider(parent: ViewGroup, inset: Boolean) {
        val context = requireContext()
        parent.addView(View(context).apply { setBackgroundColor(ContextCompat.getColor(context, SlR.color.sl_line)) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, resources.getDimensionPixelSize(SlR.dimen.sl_stroke)).apply {
                if (inset) {
                    marginStart = resources.getDimensionPixelSize(SlR.dimen.sl_divider_inset_entity)
                    marginEnd = resources.getDimensionPixelSize(SlR.dimen.sl_entity_pad)
                }
            })
    }

    /** What a conversation's pill says, with the pill's surface and ink. */
    private enum class RowState(val label: Int, val surface: Int, val ink: Int) {
        APPROVAL(R.string.agent_state_approval, SlR.drawable.bg_sl_pill_warn, SlR.color.sl_attn),
        RUNNING(R.string.agent_state_running, SlR.drawable.bg_sl_pill_info, SlR.color.sl_info),
        INTERRUPTED(R.string.agent_state_interrupted, SlR.drawable.bg_sl_pill_warn, SlR.color.sl_attn),
        ERROR(R.string.agent_state_error, SlR.drawable.bg_sl_pill_err, SlR.color.sl_danger),
        PAUSED(R.string.agent_state_paused, SlR.drawable.bg_sl_pill_warn, SlR.color.sl_attn),
    }

    private fun showRowMenu(anchor: View, item: ConversationSummary) {
        val items = listOf(
            AgentMenu.Item(MENU_RENAME, R.string.agent_rename, R.drawable.ic_agent_edit),
            AgentMenu.Item(MENU_DELETE, R.string.agent_delete_conversation, R.drawable.ic_agent_delete, danger = true),
        )
        AgentMenu.show(anchor, items) { id ->
            when (id) {
                MENU_RENAME -> RenameSheet.show(requireContext(), viewLifecycleOwner, item.id)
                MENU_DELETE -> confirmDelete(item)
            }
        }
    }

    private fun confirmDelete(item: ConversationSummary) {
        requireContext().showSheet {
            title = getString(R.string.agent_delete_conversation)
            icon = R.drawable.ic_agent_delete
            message = getString(R.string.agent_delete_conversation_message, item.title)
            lifecycleOwner = viewLifecycleOwner
            negative(R.string.agent_cancel)
            positive(R.string.agent_delete) { hub.runtime.delete(item.id) }
        }
    }

    private fun addSuggestions() {
        val context = requireContext()
        val suggestions = listOf(
            R.string.agent_suggest_new_bot to R.string.agent_suggest_new_bot_prompt,
            R.string.agent_suggest_fix to R.string.agent_suggest_fix_prompt,
            R.string.agent_suggest_test to R.string.agent_suggest_test_prompt,
            R.string.agent_suggest_explain to R.string.agent_suggest_explain_prompt,
        )
        for ((index, suggestion) in suggestions.withIndex()) {
            val (label, prompt) = suggestion
            val chip = ItemAgentSuggestionBinding.inflate(layoutInflater, binding.suggestions, true).root
            chip.setText(label)
            if (index == 0) {
                chip.setBackgroundResource(SlR.drawable.bg_sl_chip_tonal)
                chip.setTextColor(ContextCompat.getColor(context, SlR.color.sl_text_gold))
            }
            // Only fills the box: sending is the user's call, since every request costs them.
            chip.setOnClickListener {
                composer?.text = getString(prompt)
                composer?.focus(showKeyboard = true)
            }
        }
    }

    private fun start(text: String, attachments: List<Part.Attachment>): Boolean {
        if (hub.settings.activeProvider() == null) {
            openSettings()
            return false
        }
        val id = draftId ?: hub.runtime.newConversationId()
        draftId = null
        hub.runtime.send(id, text, attachments, composer?.project, composer?.approval)
        // The next chat started here begins without them again.
        composer?.project = null
        composer?.approval = null
        startActivity(AgentChatActivity.intent(requireContext(), id))
        return true
    }

    private fun showModelSheet() {
        val activity = activity as? androidx.appcompat.app.AppCompatActivity ?: return
        ModelSheet.show(activity)
    }

    private fun openSettings() =
        startActivity(Intent(requireContext(), AgentSettingsActivity::class.java))

    private companion object {
        const val KEY_DRAFT = "draft"
        const val KEY_SHOWN = "shown"
        const val MENU_RENAME = 1
        const val MENU_DELETE = 2
    }
}
