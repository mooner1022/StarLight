package dev.mooner.starlight.ui.logs.notices

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.isVisible
import coil.dispose
import com.mikepenz.fastadapter.binding.AbstractBindingItem
import dev.mooner.starlight.ID_VIEW_ITEM_NOTICE
import dev.mooner.starlight.R
import dev.mooner.starlight.databinding.ItemNoticeBinding
import dev.mooner.starlight.diagnostics.Diagnosis
import dev.mooner.starlight.diagnostics.DiagnosticLevel
import dev.mooner.starlight.script.errors.shutdownError
import dev.mooner.starlight.ui.presets.ListRowPosition
import dev.mooner.starlight.ui.presets.applyListRowPosition
import dev.mooner.starlight.ui.projects.loadProjectIcon
import dev.mooner.configdsl.R as SlR

/**
 * A row for what a [diagnosis] says. A problem has a button for what solves it; what is only good to know is quieter,
 * and a tap anywhere on it opens it. A project's error is in the row itself where there is room for it.
 */
internal class NoticeItem(
    private val diagnosis: Diagnosis,
    private val rowPosition: ListRowPosition,
    private val isRecompiling: Boolean,
    private val actions: Actions,
) : AbstractBindingItem<ItemNoticeBinding>() {

    /** What the rows ask of the screen they are on. */
    interface Actions {
        fun open(diagnosis: Diagnosis)
        fun fix(diagnosis: Diagnosis)
        fun recompile(diagnosis: Diagnosis)
    }

    override var identifier: Long
        get() = diagnosis.diagnostic.id.hashCode().toLong()
        set(_) {}

    override val type: Int
        get() = ID_VIEW_ITEM_NOTICE

    override fun bindView(binding: ItemNoticeBinding, payloads: List<Any>) = with(binding) {
        val (diagnostic, result) = diagnosis
        val resources = root.resources
        val isProblem = diagnosis.isProblem
        val project = diagnostic.project?.takeIf { isProblem }
        val isExpanded = project != null && resources.getBoolean(R.bool.notices_expanded)

        root.applyListRowPosition(rowPosition)
        header.setOnClickListener { actions.open(diagnosis) }

        icon.dispose()
        if (project != null)
            icon.loadProjectIcon(project.info)
        else
            icon.showDiagnosticIcon(diagnosis)
        status.isVisible = project != null

        title.text = result.summary
        title.typeface = ResourcesCompat.getFont(root.context, if (isProblem) R.font.wantedsans_bold else R.font.wantedsans_medium)
        detail.text = result.describe()
        detail.isVisible = detail.text.isNotEmpty()

        chevron.isVisible = !isProblem
        action.isVisible = isProblem && diagnostic.isFixable
        if (action.isVisible) {
            val opensSheet = project != null && !isExpanded
            action.setText(if (opensSheet) R.string.project_error_view else diagnostic.fixLabel)
            action.setOnClickListener { if (opensSheet) actions.open(diagnosis) else actions.fix(diagnosis) }
        }

        recompile.isVisible = isExpanded
        recompile.isEnabled = !isRecompiling
        recompile.setText(if (isRecompiling) R.string.project_recompiling else R.string.project_recompile)
        recompile.setOnClickListener { actions.recompile(diagnosis) }
        error.isVisible = isExpanded
        if (isExpanded)
            error.text = project.shutdownError?.toCode(root.context)
    }

    override fun createBinding(inflater: LayoutInflater, parent: ViewGroup?): ItemNoticeBinding =
        ItemNoticeBinding.inflate(inflater, parent, false)
}

/** The icon of what was asked: in a box of its level's color for a problem, and on its own for the rest. */
private fun ImageView.showDiagnosticIcon(diagnosis: Diagnosis) {
    val (diagnostic, result) = diagnosis
    val (ink, box) = when (result.level) {
        DiagnosticLevel.ERROR   -> SlR.color.sl_danger to SlR.color.sl_danger_soft
        DiagnosticLevel.WARNING -> SlR.color.sl_text_gold to SlR.color.sl_gold_soft
        else                    -> SlR.color.sl_text_2 to R.color.transparent
    }
    setImageResource(diagnostic.icon)
    imageTintList = ColorStateList.valueOf(context.getColor(ink))
    backgroundTintList = ColorStateList.valueOf(context.getColor(box))
}
