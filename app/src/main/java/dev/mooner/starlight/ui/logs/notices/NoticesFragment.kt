package dev.mooner.starlight.ui.logs.notices

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.mikepenz.fastadapter.FastAdapter
import com.mikepenz.fastadapter.GenericItem
import com.mikepenz.fastadapter.adapters.ItemAdapter
import dev.mooner.configdsl.utils.PeekType
import dev.mooner.starlight.R
import dev.mooner.starlight.databinding.FragmentNoticesBinding
import dev.mooner.starlight.diagnostics.Diagnosis
import dev.mooner.starlight.diagnostics.Diagnostics
import dev.mooner.starlight.plugincore.project.Project
import dev.mooner.starlight.plugincore.project.ProjectID
import dev.mooner.starlight.ui.logs.LogsFragment
import dev.mooner.starlight.ui.presets.ListRowPosition
import dev.mooner.starlight.utils.peek
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The notices of the Logs tab: what there is to solve, and what is good to know. It shows [Diagnostics.state] and
 * nothing of its own, so a notice is there as long as what it tells of is.
 */
class NoticesFragment : Fragment(), NoticeItem.Actions {

    private val items = ItemAdapter<GenericItem>()
    private val recompiling = MutableStateFlow(emptySet<ProjectID>())

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val binding = FragmentNoticesBinding.inflate(inflater, container, false)
        binding.notices.apply {
            layoutManager = LinearLayoutManager(context)
            adapter = FastAdapter.with(items)
            // The rows change with the state, and come and go with it: no cross-fades for that.
            itemAnimator = null
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(Diagnostics.state, recompiling, ::createItems).collect {
                    items.set(it)
                    binding.empty.isVisible = it.isEmpty()
                }
            }
        }
        return binding.root
    }

    private fun createItems(state: List<Diagnosis>, recompiling: Set<ProjectID>): List<GenericItem> = buildList {
        fun addCard(header: NoticeHeaderItem, notices: List<Diagnosis>) {
            if (notices.isEmpty())
                return
            add(header)
            notices.mapIndexedTo(this) { index, notice ->
                NoticeItem(
                    diagnosis = notice,
                    rowPosition = ListRowPosition.of(index, notices.size),
                    isRecompiling = notice.diagnostic.project?.info?.id in recompiling,
                    actions = this@NoticesFragment,
                )
            }
        }

        val news = state.filter(Diagnosis::isNews)
        addCard(NoticeHeaderItem(R.string.notices_problems, isEmphasized = true), state.filter(Diagnosis::isProblem))
        addCard(NoticeHeaderItem(R.string.notices_news, isEmphasized = false, onSeeAll = { seeAll(news) }), news)
    }

    private fun seeAll(notices: List<Diagnosis>) =
        notices.forEach { it.diagnostic.see(requireContext()) }

    override fun open(diagnosis: Diagnosis) {
        val project = diagnosis.diagnostic.project
            ?: return fix(diagnosis)
        requireContext().showProjectErrors(
            project = project,
            diagnosis = diagnosis,
            onRecompile = { recompile(project) },
            onShowLogs = { (parentFragment as? LogsFragment)?.showLogsOf(project) },
        )
    }

    override fun fix(diagnosis: Diagnosis) =
        diagnosis.diagnostic.fix(requireContext())

    override fun recompile(diagnosis: Diagnosis) {
        diagnosis.diagnostic.project?.let(::recompile)
    }

    /** Compiles a [project] that an error turned off, and turns it on again: it was on until then. */
    private fun recompile(project: Project) {
        val id = project.info.id
        if (id in recompiling.value)
            return
        val context = requireContext()
        recompiling.update { it + id }
        lifecycleScope.launch {
            // Also when the screen is made anew meanwhile, as by a rotation: compiled alone, the project would stay off.
            val isRunning = withContext(NonCancellable) {
                // What went wrong this time is what the notice then says.
                runCatching { project.compileAsync().collect() }.isSuccess && project.setEnabled(true)
            }
            recompiling.update { it - id }
            if (isRunning)
                context.peek(context.getString(R.string.project_recompiled, project.info.name), PeekType.SUCCESS)
            else
                context.peek(context.getString(R.string.project_recompile_failed, project.info.name), PeekType.ERROR)
        }
    }
}
