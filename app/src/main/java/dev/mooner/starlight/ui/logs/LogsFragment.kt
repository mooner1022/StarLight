/*
 * LogsFragment.kt created by Minki Moon(mooner1022) on 8/5/23, 1:50 PM
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.ui.logs

import android.animation.LayoutTransition
import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.View.OnClickListener
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import dev.mooner.starlight.R
import dev.mooner.starlight.databinding.DialogLogFilterBinding
import dev.mooner.starlight.databinding.FragmentLogsBinding
import dev.mooner.starlight.logging.LogCollector
import dev.mooner.starlight.plugincore.Session
import dev.mooner.starlight.plugincore.config.GlobalConfig
import dev.mooner.starlight.plugincore.event.EventHandler
import dev.mooner.starlight.plugincore.event.Events
import dev.mooner.starlight.plugincore.event.on
import dev.mooner.starlight.plugincore.logger.LogData
import dev.mooner.starlight.plugincore.logger.LogType
import dev.mooner.starlight.ui.common.Sheet
import dev.mooner.starlight.ui.common.setNoteLook
import dev.mooner.starlight.ui.common.setSegmentPicked
import dev.mooner.starlight.ui.common.showSheet
import dev.mooner.starlight.utils.dp
import kotlinx.coroutines.launch
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException
import dev.mooner.configdsl.R as SlR

class LogsFragment : Fragment(), OnClickListener {

    private var _binding: FragmentLogsBinding? = null
    private val binding get() = _binding!!

    private var itemAdapter: LogsRecyclerViewAdapter? = null
    private var lastHash: Int? = null

    private var autoScroll  : Boolean = true
    private var types       : List<LogType> = emptyList()
    private var tags        : List<String> = emptyList()
    private var msgRegex    : Pattern? = null

    private val logFilter: LogFilter
        get() = LogFilter(types, tags, msgRegex)

    /** Keeps the empty state right as logs come, go and are filtered. */
    private val listObserver = object : RecyclerView.AdapterDataObserver() {
        override fun onChanged() = updateEmptyState()
        override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = updateEmptyState()
        override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) = updateEmptyState()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                val logs = LogCollector.logs.toList()
                logs.takeIf { l -> l.isNotEmpty() && l[0].hashCode() != lastHash }
                    ?.let { l ->
                        if (itemAdapter == null)
                            createAdapter(binding.recyclerViewLogs, l)
                        else
                            itemAdapter!!.set(l)
                    }

                if (autoScroll && logs.isNotEmpty()) {
                    binding.recyclerViewLogs.post {
                        binding.recyclerViewLogs.smoothScrollToPosition(logs.size - 1)
                    }
                }
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLogsBinding.inflate(inflater, container, false)

        val cat = GlobalConfig.category("logs")
        autoScroll = cat.getBoolean("auto_scroll", autoScroll)
        types      = cat.getString("types", "[]").let(Session.json::decodeFromString)
        tags       = cat.getString("tags", "[]").let(Session.json::decodeFromString)
        msgRegex   = cat.getString("message_regex")?.let { runCatching { LogFilter.messagePattern(it) }.getOrNull() }

        val logs = LogCollector.logs
        // Cards are clipped to the card's corners, as they would be inside a CardView.
        binding.logsCard.clipToOutline = true
        binding.clearFilter.setOnClickListener { clearFilter() }

        binding.logModeCard.setOnClickListener { changeViewType(LogItem.ViewType.NORMAL) }
        binding.logModeText.setOnClickListener { changeViewType(LogItem.ViewType.TEXT) }
        binding.logFilter.setOnClickListener(this)
        binding.logAutoscroll.apply {
            setOnCheckedChangeListener { _, isChecked ->
                autoScroll = isChecked
                GlobalConfig.edit {
                    category("logs").apply {
                        set("auto_scroll", isChecked)
                    }
                }
            }
            isChecked = autoScroll
        }

        createAdapter(binding.recyclerViewLogs, logs)
        itemAdapter?.setFilter(logFilter)
        updateFilterChip()
        updateEmptyState()

        EventHandler.on(lifecycleScope, ::onLogCreated)
        setLastHash()

        return binding.root
    }

    override fun onClick(v: View) {
        when(v.id) {
            R.id.log_filter ->
                showLogFilterConfigDialog(requireActivity())
        }
    }

    override fun onPause() {
        super.onPause()
        setLastHash()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        setLastHash()
        itemAdapter = null
    }

    private fun createAdapter(recyclerView: RecyclerView, data: List<LogData>) {
        val type = GlobalConfig
            .category("logs")
            .getString("view_type")
            ?.let(LogItem.ViewType::valueOf)
            ?: LogItem.ViewType.TEXT
        itemAdapter = LogsRecyclerViewAdapter().withData(data, type).also {
            it.setFilter(logFilter)
            it.registerAdapterDataObserver(listObserver)
        }
        recyclerView.init(itemAdapter!!)
        applyViewType(type)
    }

    /** Shows logs the way [type] says, and keeps what the list sits on, and the switch of the view, in step with it. */
    private fun applyViewType(type: LogItem.ViewType) {
        val binding = _binding ?: return
        val isText = type == LogItem.ViewType.TEXT
        binding.logModeCard.setSegmentPicked(!isText)
        binding.logModeText.setSegmentPicked(isText)
        // Both modes render directly on the single L1 logsCard without a nested inner card.
        binding.recyclerViewLogs.apply {
            setBackgroundResource(0)
            clipToPadding = false
            val padH = dp(if (isText) 4 else 12)
            updatePadding(
                left = padH,
                top = dp(if (isText) 10 else 12),
                right = padH,
                bottom = dp(if (isText) 10 else 6),
            )
        }
    }

    private fun changeViewType(type: LogItem.ViewType) {
        val adapter = itemAdapter ?: return
        if (adapter.viewType == type)
            return
        GlobalConfig.edit {
            category("logs")
                .setString("view_type", type.name)
        }
        adapter.apply {
            setViewType(type)
            notifyItemRangeChanged(0, itemCount)
        }
        applyViewType(type)
    }

    /** Shows on the filter chip that a filter is set, and how many of its conditions: a list cut short says why. */
    private fun updateFilterChip() {
        val binding = _binding ?: return
        val filter = logFilter
        binding.logFilter.text = if (filter.isActive)
            getString(R.string.logs_filter_active, filter.conditions)
        else
            getString(R.string.logs_filter)
        binding.logFilter.chipStrokeWidth = if (filter.isActive) dp(1.5f) else dp(1f)
        binding.logFilter.setChipStrokeColorResource(if (filter.isActive) SlR.color.sl_gold_deep else SlR.color.sl_ring)
        binding.logFilter.setChipIconTintResource(if (filter.isActive) SlR.color.sl_text_gold else SlR.color.sl_text_2)
    }

    /**
     * With nothing in the list, says why: there are no logs yet, or there are and the filter shows none of them,
     * with the button that clears it. A filter set days ago used to leave an empty card with no word of it.
     */
    private fun updateEmptyState() {
        val binding = _binding ?: return
        val adapter = itemAdapter ?: return
        val isEmpty = adapter.itemCount == 0
        binding.emptyState.isVisible = isEmpty
        binding.recyclerViewLogs.isVisible = !isEmpty
        if (!isEmpty)
            return
        val filtered = adapter.hidesLogs
        binding.textViewNoLogsYet.setText(if (filtered) R.string.logs_filter_no_match else R.string.widget_logs_empty)
        binding.clearFilter.isVisible = filtered
    }

    private fun clearFilter() {
        types = emptyList()
        tags = emptyList()
        msgRegex = null
        itemAdapter?.setFilter(logFilter)
        updateFilterChip()
        GlobalConfig.edit {
            category("logs").apply {
                remove("types")
                remove("tags")
                remove("message_regex")
            }
        }
    }

    private fun RecyclerView.init(adapter: RecyclerView.Adapter<*>) {
        layoutManager = initLayoutManager(context)
        this.adapter = adapter
    }

    private fun initLayoutManager(context: Context): RecyclerView.LayoutManager =
        LinearLayoutManager(context).apply {
            reverseLayout = true
            stackFromEnd = true
        }

    private fun setLastHash() {
        if (itemAdapter != null && itemAdapter!!.itemCount != 0)
            lastHash = itemAdapter?.getItems()?.get(0)?.hashCode()
    }

    private fun saveLogFilterConfig() {
        GlobalConfig.edit {
            category("logs").apply {
                set("types", Session.json.encodeToString(types))
                set("tags", Session.json.encodeToString(tags))
                if (msgRegex != null)
                    set("message_regex", msgRegex!!.pattern())
                else
                    remove("message_regex")
            }
        }
    }

    context(lifecycle: LifecycleOwner)
    @SuppressLint("CheckResult")
    private fun showLogFilterConfigDialog(context: Context) {
        val binding = DialogLogFilterBinding.inflate(LayoutInflater.from(context))
        lateinit var sheet: Sheet
        sheet = context.showSheet {
            lifecycleOwner = lifecycle
            title = getString(R.string.log_filter_settings)
            icon = SlR.drawable.ic_sl_filter
            content(binding.root)

            binding.cardViewClearFilter.setOnClickListener {
                // The filter only: auto scroll has its own chip, which this used to switch behind its back.
                clearFilter()
                sheet.dismiss()
            }

            binding.chipGroupTags.apply {
                if (layoutTransition == null)
                    layoutTransition = LayoutTransition()
                layoutTransition.enableTransitionType(LayoutTransition.CHANGING)
            }
            val logTypes = LogType.entries.sortedBy { it.priority }
            for ((idx, type) in logTypes.withIndex())
                levelChip(context, idx, type)
                    .let(binding.chipGroupTags::addView)
            binding.editTextTags.setText(tags.joinToString(","))
            binding.editTextMessage.setText(msgRegex?.pattern() ?: "")

            binding.errorTags.setNoteLook(isError = true)
            binding.errorMessage.setNoteLook(isError = true)
            binding.editTextTags.doAfterTextChanged {
                if (binding.errorTags.isVisible)
                    binding.editTextTags.refuse(binding.errorTags, null)
            }
            binding.editTextMessage.doAfterTextChanged {
                if (binding.errorMessage.isVisible)
                    binding.editTextMessage.refuse(binding.errorMessage, null)
            }

            negative(R.string.cancel)
            positive(R.string.ok, autoDismiss = false) {
                types = binding.chipGroupTags.checkedChipIds.map(logTypes::get)
                tags  = binding.editTextTags.text.toString()
                    .ifBlank { null }
                    ?.split(",")
                    ?.also { v ->
                        if (("" in v) || v.any(String::isBlank)) {
                            binding.editTextTags.apply {
                                refuse(binding.errorTags, getString(R.string.logs_filter_invalid_tag))
                                requestFocus()
                            }
                            return@positive
                        }
                    }
                    ?.map(String::trim) ?: emptyList()
                msgRegex = binding.editTextMessage.text.toString()
                    .ifBlank { null }
                    ?.let { v ->
                        try {
                            LogFilter.messagePattern(v)
                        } catch (_: PatternSyntaxException) {
                            binding.editTextMessage.apply {
                                refuse(binding.errorMessage, getString(R.string.logs_filter_invalid_regex))
                                requestFocus()
                            }
                            return@positive
                        }
                    }

                itemAdapter?.setFilter(logFilter)
                updateFilterChip()
                saveLogFilterConfig()
                it.dismiss()
            }
        }
    }

    private fun onLogCreated(event: Events.Log.Create) {
        val log = event.log
        val showInternalLog = GlobalConfig
            .category("dev_mode_config")
            .getBoolean("show_internal_log", false)

        if (log.type == LogType.VERBOSE && !showInternalLog) return

        //mAdapter?.pushLog(log, LOGS_MAX_SIZE)
        // Avoid infinite-loop
        //println(itemAdapter)
        if (itemAdapter == null)
            return

        binding.recyclerViewLogs.post {
            itemAdapter?.push(log, limit = 100, capacity = LogCollector.bufferSize)
            if (autoScroll && itemAdapter != null)
                binding.recyclerViewLogs.scrollToPosition(itemAdapter!!.itemCount - 1)
        }
    }

    /** A chip for filtering by a level: a pill with a dot in the level's color, gold once it is picked. */
    private fun levelChip(context: Context, index: Int, type: LogType): Chip =
        Chip(context).apply {
            id = index
            text = type.name
            isCheckable = true
            isChecked = type in types
            setTextAppearanceResource(R.style.TextAppearance_StarLight_SheetChip)
            setTextColor(ContextCompat.getColorStateList(context, SlR.color.sl_segment_text))
            setChipBackgroundColorResource(R.color.chip_selector)
            chipStrokeWidth = 0f
            chipCornerRadius = dp(16f)
            chipMinHeight = dp(36f)
            setEnsureMinTouchTargetSize(false)
            isCheckedIconVisible = false
            chipIcon = ContextCompat.getDrawable(context, SlR.drawable.bg_sl_dot)
            isChipIconVisible = true
            chipIconSize = dp(8f)
            setChipIconTintResource(type.colorRes())
            iconStartPadding = 0f
            chipStartPadding = dp(11f)
            textStartPadding = dp(6f)
            textEndPadding = 0f
            chipEndPadding = dp(11f)
        }

    /** Shows [message] in [note] under the field and marks the field as refused, or clears both when it is null. */
    private fun EditText.refuse(note: TextView, message: String?) {
        note.text = message
        note.isVisible = message != null
        setBackgroundResource(if (message == null) SlR.drawable.bg_sl_input else SlR.drawable.bg_sl_input_error)
    }
}
