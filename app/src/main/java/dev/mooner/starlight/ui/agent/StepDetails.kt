package dev.mooner.starlight.ui.agent

import android.content.Context
import android.view.LayoutInflater
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import dev.mooner.starlight.R
import dev.mooner.starlight.agent.model.AgentJson
import dev.mooner.starlight.agent.model.Part
import dev.mooner.starlight.agent.runtime.ToolLabels
import dev.mooner.starlight.databinding.SheetAgentStepBinding
import dev.mooner.starlight.databinding.ViewAgentStepBlocksBinding
import dev.mooner.starlight.ui.common.SlideBottomSheetDialog
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import dev.mooner.configdsl.R as SlR

/**
 * What an opened step of the activity timeline holds. In the chat it opens to the first lines only, so that a step
 * stays about a screen tall and its row, which folds it again, is never far; all of it opens in a sheet over the chat.
 */
internal object StepDetails {

    /** Lines of each block, and of the reasoning, an opened step shows in the chat. */
    const val PREVIEW_LINES = 10
    /** More than [PREVIEW_LINES] lines hold on any screen; what is past it isn't laid out. */
    const val PREVIEW_CHARS = 2_000
    /** What the sheet shows of one block, or of the reasoning. */
    const val FULL_CHARS = 60_000

    private val PRETTY = Json { prettyPrint = true }

    /** The start of a text, and whether there was [more] of it. */
    class Head(val text: String, val more: Boolean)

    /** The first [lines] lines of [text], within [chars]. Empty lines at its end don't count as more. */
    fun head(text: String, lines: Int, chars: Int): Head {
        val body = text.trimEnd()
        val kept = if (lines == Int.MAX_VALUE) body else body.lineSequence().take(lines).joinToString("\n")
        val moreLines = lines != Int.MAX_VALUE && body.lineSequence().drop(lines).any()
        return Head(kept.take(chars), moreLines || kept.length > chars)
    }

    /**
     * Fills [binding] with what [call] changed or was given, and what came back: the first lines of each for the chat
     * ([preview]), or all of it. Returns whether there is known to be more than it shows. When not, a block may still
     * show less than it holds: a long line wraps into many, which only a layout tells.
     */
    fun fill(binding: ViewAgentStepBlocksBinding, call: Part.ToolCall, result: Part.ToolResult?, preview: Boolean): Boolean {
        val lines = if (preview) PREVIEW_LINES else Int.MAX_VALUE
        val chars = if (preview) PREVIEW_CHARS else FULL_CHARS
        var more = false
        fun TextView.show(text: String, render: (String) -> CharSequence = { it }) {
            val head = head(text, lines, chars)
            more = more || head.more
            maxLines = lines
            this.text = render(head.text)
        }
        // What the call changed says more than its arguments, which hold the whole file for a write.
        val diff = result?.diff
        binding.diffLabel.isVisible = diff != null
        binding.diffScroll.isVisible = diff != null
        binding.argumentsLabel.isVisible = diff == null
        binding.arguments.isVisible = diff == null
        if (diff != null)
            binding.diff.show(diff) { DiffText.render(binding.root.context, it) }
        else
            binding.arguments.show(prettyArguments(call.arguments))
        binding.outputLabel.isVisible = result != null
        binding.output.isVisible = result != null
        if (result != null)
            binding.output.show(result.output)
        return more
    }

    /** Fills [view] with the first lines of the model's reasoning; returns as [fill] does. */
    fun fillThinking(view: TextView, text: String): Boolean {
        val head = head(text, PREVIEW_LINES, PREVIEW_CHARS)
        view.maxLines = PREVIEW_LINES
        view.text = head.text
        return head.more
    }

    /** Opens all of a tool call in a sheet. */
    fun show(context: Context, call: Part.ToolCall, result: Part.ToolResult?) {
        val meta = result?.summary ?: ToolLabels.target(call.arguments)
        sheet(context, SlR.drawable.ic_sl_tools, ToolLabels.label(context, call.name), meta) { binding ->
            binding.blocks.root.isVisible = true
            // The chat's blocks are tinted for the canvas; these are on a sheet.
            binding.blocks.arguments.setBackgroundResource(R.drawable.bg_agent_code)
            binding.blocks.output.setBackgroundResource(R.drawable.bg_agent_code)
            binding.note.isVisible = fill(binding.blocks, call, result, preview = false)
        }
    }

    /** Opens all of the model's reasoning in a sheet. */
    fun showThinking(context: Context, text: String) =
        sheet(context, SlR.drawable.ic_sl_thinking, context.getString(R.string.agent_thinking), null) { binding ->
            val head = head(text, Int.MAX_VALUE, FULL_CHARS)
            binding.text.isVisible = true
            binding.text.text = head.text
            binding.note.isVisible = head.more
        }

    private fun sheet(context: Context, @DrawableRes icon: Int, title: String, meta: String?, fill: (SheetAgentStepBinding) -> Unit) {
        val binding = SheetAgentStepBinding.inflate(LayoutInflater.from(context))
        val dialog = SlideBottomSheetDialog(context)
        dialog.setContentView(binding.root)
        binding.icon.setImageResource(icon)
        binding.title.text = title
        binding.meta.text = meta
        binding.meta.isVisible = !meta.isNullOrBlank()
        binding.close.setOnClickListener { dialog.dismiss() }
        fill(binding)

        val lifecycle = (context as? LifecycleOwner)?.lifecycle
        val closer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_DESTROY)
                dialog.dismissImmediately()
        }
        lifecycle?.addObserver(closer)
        dialog.setOnDismissListener { lifecycle?.removeObserver(closer) }
        dialog.show()
    }

    private fun prettyArguments(arguments: String): String =
        runCatching { PRETTY.encodeToString(JsonObject.serializer(), AgentJson.parseToJsonElement(arguments) as JsonObject) }
            .getOrDefault(arguments)
}
