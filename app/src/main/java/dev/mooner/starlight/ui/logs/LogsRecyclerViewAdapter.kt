package dev.mooner.starlight.ui.logs

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.text.toSpannable
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import dev.mooner.configdsl.utils.PeekType
import dev.mooner.starlight.R
import dev.mooner.starlight.databinding.CardLogBinding
import dev.mooner.starlight.plugincore.logger.LogData
import dev.mooner.starlight.plugincore.utils.TimeUtils
import dev.mooner.starlight.script.errors.ProjectError
import dev.mooner.starlight.utils.peek
import java.text.SimpleDateFormat
import java.util.*
import dev.mooner.configdsl.R as SlR

/** Shows logs. One that [errorOf] finds an error of a project in has a link to where it went wrong. */
class LogsRecyclerViewAdapter internal constructor(
    private val errorOf: (LogData) -> ProjectError? = { null },
) : RecyclerView.Adapter<LogsRecyclerViewAdapter.LogsViewHolder>() {

    private val data: kotlin.collections.ArrayDeque<LogData> = kotlin.collections.ArrayDeque()
    private val visibleData: MutableList<LogData> = arrayListOf()

    var viewType: LogItem.ViewType = LogItem.ViewType.NORMAL
        private set
    private var copyOnLongClick: Boolean = true

    private var filter: LogFilter = LogFilter()

    /** Whether there are logs the filter keeps from showing. */
    val hidesLogs: Boolean
        get() = filter.isActive && visibleData.size < data.size

    fun withData(
        list: List<LogData>,
        viewType: LogItem.ViewType = LogItem.ViewType.NORMAL,
        copyOnLongClick: Boolean = true
    ): LogsRecyclerViewAdapter {
        set(list)
        this.viewType = viewType
        this.copyOnLongClick = copyOnLongClick
        return this
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LogsViewHolder {
        val binding = CardLogBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return LogsViewHolder(binding)
    }

    override fun getItemCount(): Int = visibleData.size

    override fun onBindViewHolder(holder: LogsViewHolder, position: Int) {
        val viewData = visibleData[position]
        holder.bind(viewData)
    }

    /**
     * Shows [list] in place of what the adapter held, through the filter that is set. The list was shown whole and
     * without telling the view of the change: coming back to the tab after the logs had moved on showed every log
     * while a filter was set, with a row count the view didn't know of.
     */
    @SuppressLint("NotifyDataSetChanged")
    fun set(list: List<LogData>) {
        data.clear()
        data.addAll(list)
        visibleData.clear()
        visibleData.addAll(if (filter.isActive) list.filter(filter::matches) else list)
        notifyDataSetChanged()
    }

    fun getItems(): List<LogData> =
        data

    /**
     * Adds [logs]. Above [capacity] the oldest ones are forgotten and leave the list, so a list left open doesn't
     * grow for as long as the app runs. 0 is no bound.
     */
    fun push(logs: List<LogData>, capacity: Int = 0) {
        data += logs
        if (capacity != 0) {
            while (data.size > capacity)
                data.removeFirst()
        }
        val matching = logs.filter(filter::matches)
        if (matching.isEmpty())
            return
        visibleData += matching
        notifyItemRangeInserted(visibleData.size - matching.size, matching.size)
        val excess = visibleData.size - capacity
        if (capacity != 0 && excess > 0) {
            visibleData.subList(0, excess).clear()
            notifyItemRangeRemoved(0, excess)
        }
    }

    /** Catches up with [list], the logs there are now, by adding the ones after the last one held. */
    fun update(list: List<LogData>, capacity: Int = 0) {
        val last = data.lastOrNull()
        val known = list.indexOfLast { it === last }
        if (known == -1)
            set(list)
        else
            push(list.drop(known + 1), capacity)
    }

    fun setViewType(viewType: LogItem.ViewType) {
        this.viewType = viewType
    }

    @SuppressLint("NotifyDataSetChanged")
    internal fun setFilter(filter: LogFilter) {
        this.filter = filter
        visibleData.apply {
            clear()
            addAll(if (filter.isActive) data.filter(filter::matches) else data)
        }
        notifyDataSetChanged()
    }

    private fun formatDate(millis: Long): String {
        val calendar = Calendar.getInstance()
        val nowDate = calendar.get(Calendar.DAY_OF_YEAR)
        val logDate = calendar.apply { timeInMillis = millis }.get(Calendar.DAY_OF_YEAR)

        return if (nowDate != logDate) {
            fullDateFormat
        } else {
            hourDateFormat
        }.format(millis)
    }

    private fun CardLogBinding.setViewByType(type: LogItem.ViewType) {
        when(type) {
            LogItem.ViewType.NORMAL -> {
                normalModeContent.visibility = View.VISIBLE
                textModeContent.visibility   = View.GONE
            }
            LogItem.ViewType.TEXT -> {
                normalModeContent.visibility = View.GONE
                textModeContent.visibility   = View.VISIBLE
            }
        }
    }

    private fun TextView.showPlace(error: ProjectError?) {
        val place = error?.placeName
        isVisible = place != null
        text = place?.let { "$it ›" }
        setOnClickListener { error?.open(context) }
    }

    inner class LogsViewHolder(
        private val binding: CardLogBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        @SuppressLint("SetTextI18n")
        fun bind(data: LogData) {
            val context = binding.root.context

            binding.setViewByType(viewType)
            val color = context.getColor(data.type.colorRes())
            when(viewType) {
                LogItem.ViewType.NORMAL ->
                    with(binding) {
                        logTitleText.setTextColor(color)
                        logTitleText.text = data.tag ?: data.type.name
                        logContentText.text = data.message
                        logTimeStampText.text = formatDate(data.millis)
                    }
                LogItem.ViewType.TEXT ->
                    with(binding) {
                        val tagColor = context.getColor(SlR.color.sl_text_3)
                        textModeStateIndicator.backgroundTintList = ColorStateList.valueOf(color)
                        val tag = "%s %s%s:"
                            .format(data.type.name.substring(0, 1),
                                TimeUtils.formatMillis(data.millis, "HH:mm:ss.SSS"), data.tag?.let { " - $it" }.orEmpty())
                        textModeMessage.text = "$tag\n${data.message}"
                        textModeMessage.text.toSpannable().let { span ->
                            span.setSpan(ForegroundColorSpan(color), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            span.setSpan(ForegroundColorSpan(tagColor), 2, tag.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                    }
            }
            val error = errorOf(data)
            binding.textModePlace.showPlace(error)
            binding.logPlaceText.showPlace(error)

            if (copyOnLongClick) {
                binding.root.setOnLongClickListener {
                    val clip = ClipData.newPlainText(context.getString(R.string.title_logs), data.toString())
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(clip)
                    it.context.peek(context.getString(R.string.logs_copied), PeekType.SUCCESS)
                    true
                }
            }
        }
    }

    companion object {
        @SuppressLint("ConstantLocale")
        private val fullDateFormat = SimpleDateFormat("MM/dd HH:mm", Locale.getDefault())
        @SuppressLint("ConstantLocale")
        private val hourDateFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    }
}