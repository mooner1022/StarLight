package dev.mooner.starlight.ui.plugins.store

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Rect
import android.os.Bundle
import android.transition.ChangeBounds
import android.transition.TransitionManager
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.getSystemService
import androidx.core.content.res.ResourcesCompat
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.core.widget.ImageViewCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.flexbox.FlexboxLayout
import dev.mooner.configdsl.R as SlR
import dev.mooner.starlight.R
import dev.mooner.starlight.databinding.FragmentStoreDetailBinding
import dev.mooner.starlight.databinding.ItemStoreDependencyBinding
import dev.mooner.starlight.databinding.ItemStoreInfoBinding
import dev.mooner.starlight.databinding.ItemStoreReleaseBinding
import dev.mooner.starlight.databinding.ItemStoreStatBinding
import dev.mooner.starlight.plugincore.plugin.ApiCompatibility
import dev.mooner.starlight.plugincore.plugin.PluginDependency
import dev.mooner.starlight.ui.common.RoundedCodePlugin
import dev.mooner.starlight.ui.plugins.apiCompatibilityText
import dev.mooner.starlight.utils.restartApplication
import io.noties.markwon.Markwon
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** How the page's main action looks: a button surface, the ink of its label and the ink of its icon. */
private enum class ActionLook(
    @DrawableRes val background: Int,
    @ColorRes val ink: Int,
    @ColorRes val iconInk: Int,
) {
    Primary(SlR.drawable.bg_sl_btn_primary, SlR.color.sl_btn_on_gold, SlR.color.sl_btn_on_gold),
    Tonal(SlR.drawable.bg_sl_btn_tonal, SlR.color.sl_btn_gold, SlR.color.sl_btn_gold),
    Secondary(SlR.drawable.bg_sl_btn_secondary, SlR.color.sl_btn_ink, SlR.color.sl_text_2),
}

/** A row of the information card. [mono] sets the value in the figure face, [copyable] lets a long press copy it. */
private class InfoRow(
    @StringRes val key: Int,
    val value: String?,
    @DrawableRes val icon: Int,
    val mono: Boolean = false,
    val copyable: Boolean = false,
)

class StoreDetailFragment : Fragment() {

    private var _binding: FragmentStoreDetailBinding? = null
    private val binding get() = _binding!!

    private val viewModel: StoreViewModel by activityViewModels()
    private val store: PluginStoreActivity
        get() = requireActivity() as PluginStoreActivity

    private lateinit var plugin: StorePlugin
    private lateinit var index: StoreIndex
    private var installState: StoreInstallState? = null
    private var verifyPulse: ObjectAnimator? = null
    private var dependencyRows: List<Pair<PluginDependency, ItemStoreDependencyBinding>> = emptyList()
    private var releaseRows: List<Pair<StoreRelease, ItemStoreReleaseBinding>> = emptyList()
    private val nameBounds = Rect()

    private val pluginId: String
        get() = requireArguments().getString(ARG_ID)!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentStoreDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val index = (viewModel.state.value as? StoreLoadState.Loaded)?.index
        val plugin = index?.find(pluginId)
        if (plugin == null) {
            parentFragmentManager.popBackStack()
            return
        }
        this.index = index
        this.plugin = plugin
        ViewCompat.setOnApplyWindowInsetsListener(binding.detailRoot) { target, windowInsets ->
            val topInset = windowInsets.getInsets(
                WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
            ).top
            target.updatePadding(top = topInset)
            windowInsets
        }
        ViewCompat.requestApplyInsets(binding.detailRoot)

        bindHeader()
        bindStats()
        bindTags()
        bindScreenshots()
        bindDescription()
        bindReleases()
        bindDependencies()
        bindInfo()

        with(binding) {
            back.setOnClickListener { parentFragmentManager.popBackStack() }
            share.setOnClickListener { openSource() }
            source.setOnClickListener { openSource() }
            install.setOnClickListener {
                if (viewModel.installStateOf(plugin.id) == StoreInstallState.PendingRestart)
                    requireContext().restartApplication()
                else
                    store.requestInstall(plugin)
            }
            scroll.setOnScrollChangeListener { _, _, scrollY, _, _ -> onScrolled(scrollY) }
        }

        viewModel.installStateOf(plugin.id)?.let { bindInstallState(it, animate = false) }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.installStates.collect { states ->
                    states[plugin.id]?.let { bindInstallState(it, animate = true) }
                    bindDependencyStates()
                    bindReleaseStates()
                }
            }
        }

        if (savedInstanceState == null)
            playEnterAnimation()
    }

    private fun openSource() =
        store.openUrl(plugin.source ?: StoreSource.REPOSITORY_URL)

    private fun bindHeader() {
        with(binding) {
            iconFrame.clipToOutline = true
            icon.loadStoreImage(plugin.icon)
            name.text = plugin.name
            topTitle.text = plugin.name
            authors.text = plugin.authorNames()
            if (plugin.isVerified)
                authors.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_store_sparkle_small, 0, 0, 0)
            summary.text = plugin.summary
            summary.isVisible = plugin.summary.isNotBlank()
            pillVersion.text = "v${plugin.latest.version}"
            pillCategory.text = index.categoryName(plugin.category)
            source.isVisible = plugin.source != null

            requireContext().apiCompatibilityText(ApiCompatibility.of(plugin.latest.apiVersion))?.let { text ->
                warning.visibility = View.VISIBLE
                warning.text = text
            }
        }
    }

    private fun bindInstallState(state: StoreInstallState, animate: Boolean) {
        val previous = installState
        if (previous == state)
            return
        installState = state

        val latest = plugin.latest
        val actionable = state == StoreInstallState.NotInstalled ||
                state is StoreInstallState.UpdateAvailable ||
                state == StoreInstallState.PendingRestart
        val (labelRes, iconRes, look) = when (state) {
            StoreInstallState.NotInstalled       -> Triple(R.string.plugin_store_install, SlR.drawable.ic_sl_download, ActionLook.Primary)
            is StoreInstallState.UpdateAvailable -> Triple(R.string.plugin_store_update, SlR.drawable.ic_sl_refresh, ActionLook.Primary)
            StoreInstallState.Installed          -> Triple(R.string.plugin_store_installed, SlR.drawable.ic_sl_check, ActionLook.Secondary)
            is StoreInstallState.Downloading     -> Triple(R.string.plugin_store_install, SlR.drawable.ic_sl_download, ActionLook.Tonal)
            StoreInstallState.Verifying          -> Triple(R.string.plugin_store_verifying, SlR.drawable.ic_sl_shield, ActionLook.Tonal)
            StoreInstallState.PendingRestart     -> Triple(R.string.plugin_store_pending_restart, SlR.drawable.ic_sl_refresh, ActionLook.Primary)
            StoreInstallState.Incompatible       -> Triple(R.string.plugin_store_incompatible, SlR.drawable.ic_sl_info, ActionLook.Secondary)
        }
        val hint = when (state) {
            StoreInstallState.NotInstalled       -> getString(R.string.plugin_store_hint_install)
            is StoreInstallState.UpdateAvailable -> getString(R.string.plugin_store_hint_update, "v${state.installed}", "v${latest.version}")
            StoreInstallState.Installed          -> getString(R.string.plugin_store_hint_installed)
            is StoreInstallState.Downloading     -> getString(
                R.string.plugin_store_hint_downloading,
                requireContext().formatSize(latest.size * state.progress / 100),
                requireContext().formatSize(latest.size),
            )
            StoreInstallState.Verifying          -> getString(R.string.plugin_store_hint_verifying)
            StoreInstallState.PendingRestart     -> getString(R.string.plugin_store_hint_pending)
            StoreInstallState.Incompatible       -> null
        }

        with(binding) {
            installLabel.setText(labelRes)
            installIcon.setImageResource(iconRes)
            install.setBackgroundResource(look.background)
            installLabel.setTextColor(requireContext().getColorStateList(look.ink))
            ImageViewCompat.setImageTintList(installIcon, requireContext().getColorStateList(look.iconInk))
            install.isEnabled = actionable || state == StoreInstallState.Installed
            install.isClickable = actionable

            pillInstalled.isVisible = state == StoreInstallState.Installed ||
                    state is StoreInstallState.UpdateAvailable ||
                    state == StoreInstallState.PendingRestart

            installHint.text = hint
            installHint.isVisible = hint != null
            installNote.isVisible = hint != null
            bindProgress(state, animate && previous is StoreInstallState.Downloading)

            if (animate && previous?.isBusy == true && state == StoreInstallState.PendingRestart) {
                install.animate().cancel()
                install.scaleX = 0.94f
                install.scaleY = 0.94f
                install.animate().scaleX(1f).scaleY(1f)
                    .setInterpolator(OvershootInterpolator(3f))
                    .setDuration(resources.getInteger(SlR.integer.sl_dur_slow).toLong())
                    .start()
                store.burst(install)
            }
        }
    }

    /** The thin gold track under the action row, and the figure beside the hint. */
    private fun bindProgress(state: StoreInstallState, animate: Boolean) {
        with(binding) {
            installProgress.isVisible = state.isBusy
            installPercent.isVisible = state is StoreInstallState.Downloading
            if (state is StoreInstallState.Downloading) {
                installProgress.setProgress(state.progress, animate)
                installPercent.text = getString(R.string.plugin_store_progress, state.progress)
            }
            if (state == StoreInstallState.Verifying) {
                installProgress.progress = installProgress.max
                if (verifyPulse == null)
                    verifyPulse = ObjectAnimator.ofFloat(installProgress, View.ALPHA, 1f, 0.4f).apply {
                        duration = resources.getInteger(SlR.integer.sl_dur_slow).toLong() * 2
                        repeatMode = ValueAnimator.REVERSE
                        repeatCount = ValueAnimator.INFINITE
                        start()
                    }
            } else {
                verifyPulse?.cancel()
                verifyPulse = null
                installProgress.alpha = 1f
            }
        }
    }

    private fun bindStats() {
        val latest = plugin.latest
        val stats = listOf(
            Triple(requireContext().formatSize(latest.size), R.string.plugin_store_stat_size, SlR.drawable.ic_sl_storage),
            Triple("${latest.apiVersion.major}.${latest.apiVersion.minor}", R.string.plugin_store_stat_api, SlR.drawable.ic_sl_plugins),
            Triple(compactDate(latest.releasedAtMillis), R.string.plugin_store_stat_updated, SlR.drawable.ic_sl_clock),
        )
        for ((text, labelRes, iconRes) in stats)
            ItemStoreStatBinding.inflate(layoutInflater, binding.stats, true).apply {
                icon.setImageResource(iconRes)
                value.text = text
                label.setText(labelRes)
            }
    }

    private fun bindTags() {
        val parent = binding.tags
        if (plugin.tags.isEmpty()) {
            parent.visibility = View.GONE
            return
        }
        // Tags are a quiet footnote to the header: plain words on the canvas, not a row of pills.
        val gapTop = dp(10f).toInt()
        val gapEnd = dp(12f).toInt()
        for (tag in plugin.tags) {
            parent.addView(
                TextView(requireContext(), null, 0, SlR.style.SL_Text_Caption).apply { text = "#$tag" },
                FlexboxLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { setMargins(0, gapTop, gapEnd, 0) },
            )
        }
    }

    private fun bindScreenshots() {
        val gutter = resources.getDimensionPixelSize(SlR.dimen.sl_gutter)
        with(binding.screenshots) {
            // The row runs out to the edge of the screen and starts in line with the page's gutter.
            updateLayoutParams<ViewGroup.MarginLayoutParams> {
                marginStart = -gutter
                marginEnd = -gutter
            }
            setPaddingRelative(gutter, 0, gutter, 0)
            layoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
            adapter = StoreScreenshotAdapter(plugin) { frame ->
                frame.animate().cancel()
                frame.scaleX = 0.94f
                frame.scaleY = 0.94f
                frame.animate().scaleX(1f).scaleY(1f).setInterpolator(OvershootInterpolator(4f)).setDuration(380).start()
            }
        }
        val visibility = if (plugin.screenshots.isEmpty()) View.GONE else View.VISIBLE
        binding.previewTitle.visibility = visibility
        binding.screenshots.visibility = visibility
    }

    private fun bindDescription() {
        val markwon = Markwon.builder(requireContext()).usePlugin(RoundedCodePlugin()).build()
        with(binding) {
            markwon.setMarkdown(description, plugin.description)
            descriptionMore.visibility = View.GONE
            description.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
                override fun onLayoutChange(v: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int) {
                    if (description.lineCount <= COLLAPSED_LINES)
                        return
                    description.removeOnLayoutChangeListener(this)
                    description.post {
                        description.maxLines = COLLAPSED_LINES
                        descriptionMore.visibility = View.VISIBLE
                    }
                }
            })
            descriptionMore.setOnClickListener {
                val expand = description.maxLines == COLLAPSED_LINES
                TransitionManager.beginDelayedTransition(detailContent, ChangeBounds().setDuration(260))
                description.maxLines = if (expand) Int.MAX_VALUE else COLLAPSED_LINES
                descriptionMore.setText(if (expand) R.string.plugin_store_less else R.string.plugin_store_more)
            }
        }
    }

    private fun bindReleases() {
        val markwon = Markwon.builder(requireContext()).usePlugin(RoundedCodePlugin()).build()
        val parent = binding.releases
        val rows = plugin.releases.mapIndexed { i, release ->
            ItemStoreReleaseBinding.inflate(layoutInflater, parent, true).apply {
                version.text = "v${release.version}"
                latest.visibility = if (i == 0) View.VISIBLE else View.GONE
                date.text = relativeTime(release.releasedAtMillis)
                markwon.setMarkdown(changelog, release.changelog)
                changelog.visibility = if (release.changelog.isBlank()) View.GONE else View.VISIBLE
                meta.text = "API ${release.apiVersion.major}.${release.apiVersion.minor} · ${requireContext().formatSize(release.size)}"
                val isCompatible = ApiCompatibility.of(release.apiVersion).isCompatible
                installVersion.visibility = if (i > 0 && isCompatible) View.VISIBLE else View.GONE
                installVersion.setOnClickListener { store.requestInstall(plugin, release) }
                if (i > 0)
                    root.visibility = View.GONE
            }
        }
        releaseRows = plugin.releases.zip(rows)
        bindReleaseStates()

        val older = rows.size - 1
        with(binding.releasesMore) {
            if (older <= 0) {
                visibility = View.GONE
                return
            }
            text = getString(R.string.plugin_store_older_versions, older)
            setOnClickListener {
                val expand = rows[1].root.visibility != View.VISIBLE
                TransitionManager.beginDelayedTransition(binding.detailContent, ChangeBounds().setDuration(280))
                for (row in rows.drop(1)) {
                    row.root.visibility = if (expand) View.VISIBLE else View.GONE
                    if (expand) {
                        row.root.alpha = 0f
                        row.root.animate().alpha(1f).setStartDelay(120).setDuration(260).start()
                    }
                }
                text = if (expand) getString(R.string.plugin_store_hide_older) else getString(R.string.plugin_store_older_versions, older)
                setCompoundDrawablesRelativeWithIntrinsicBounds(
                    0, 0,
                    if (expand) SlR.drawable.ic_sl_chevron_up else SlR.drawable.ic_sl_chevron_down,
                    0,
                )
            }
        }
    }

    /** Marks the release that is installed. */
    private fun bindReleaseStates() {
        val installed = viewModel.installedVersionOf(plugin.id)
        for ((release, row) in releaseRows)
            row.installed.visibility = if (installed != null && installed == release.version) View.VISIBLE else View.GONE
    }

    private fun bindDependencies() {
        val dependencies = plugin.latest.dependency
        if (dependencies.isEmpty()) {
            binding.dependenciesTitle.visibility = View.GONE
            binding.dependencies.visibility = View.GONE
            return
        }
        dependencyRows = dependencies.map { dependency ->
            val target = index.find(dependency.pluginId)
            dependency to ItemStoreDependencyBinding.inflate(layoutInflater, binding.dependencies, true).apply {
                iconFrame.clipToOutline = true
                icon.loadStoreImage(target?.icon)
                name.text = target?.name ?: dependency.pluginId
                version.text = "${dependency.pluginId} · ${requireContext().dependencyRange(dependency)}"
                if (target != null) {
                    chevron.visibility = View.VISIBLE
                    root.setOnClickListener { store.openDetail(target.id) }
                }
            }
        }
        bindDependencyStates()
    }

    private fun bindDependencyStates() {
        for ((dependency, row) in dependencyRows) {
            val version = viewModel.installedVersionOf(dependency.pluginId)
            val (text, pill, ink) = when {
                version != null && dependency.accepts(version) ->
                    Triple(R.string.plugin_store_dep_installed, SlR.drawable.bg_sl_pill_ok, SlR.color.sl_ok)
                version != null ->
                    Triple(R.string.plugin_store_dep_mismatch, SlR.drawable.bg_sl_pill_warn, SlR.color.sl_attn)
                index.find(dependency.pluginId) == null ->
                    Triple(R.string.plugin_store_dep_unknown, SlR.drawable.bg_sl_pill_err, SlR.color.sl_danger)
                dependency.isOptional ->
                    Triple(R.string.plugin_store_dep_optional, SlR.drawable.bg_sl_pill_neutral, SlR.color.sl_text_2)
                else ->
                    Triple(R.string.plugin_store_dep_required, SlR.drawable.bg_sl_pill_warn, SlR.color.sl_attn)
            }
            row.status.setText(text)
            row.status.setBackgroundResource(pill)
            row.status.setTextColor(requireContext().getColor(ink))
        }
    }

    private fun bindInfo() {
        val latest = plugin.latest
        val rows = buildList {
            add(InfoRow(R.string.plugin_store_info_id, plugin.id, SlR.drawable.ic_sl_code, mono = true, copyable = true))
            add(InfoRow(R.string.plugin_store_info_developers, plugin.authorNames(), SlR.drawable.ic_sl_users))
            add(InfoRow(R.string.plugin_store_info_category, index.categoryName(plugin.category), SlR.drawable.ic_sl_folder))
            add(InfoRow(R.string.plugin_store_info_license, plugin.license, SlR.drawable.ic_sl_file_text))
            add(InfoRow(R.string.plugin_store_info_api, latest.apiVersion.toString(), SlR.drawable.ic_sl_plugins, mono = true))
            add(InfoRow(
                R.string.plugin_store_info_native,
                getString(if (latest.nativeLibrary) R.string.plugin_store_info_native_yes else R.string.plugin_store_info_native_no),
                SlR.drawable.ic_sl_server,
            ))
            add(InfoRow(R.string.plugin_store_info_file, latest.fileName, SlR.drawable.ic_sl_file, mono = true))
            add(InfoRow(R.string.plugin_store_info_sha256, latest.sha256, SlR.drawable.ic_sl_key, mono = true, copyable = true))
            plugin.source?.let {
                add(InfoRow(R.string.plugin_store_info_source, it, SlR.drawable.ic_sl_link, mono = true, copyable = true))
            }
            add(InfoRow(
                R.string.plugin_store_info_published,
                DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(plugin.publishedAtMillis)),
                SlR.drawable.ic_sl_calendar,
            ))
        }
        val mono = ResourcesCompat.getFont(requireContext(), R.font.maple_mono_nl_regular)
        for (row in rows) {
            val value = row.value.orEmpty()
            ItemStoreInfoBinding.inflate(layoutInflater, binding.info, true).apply {
                icon.setImageResource(row.icon)
                icon.visibility = View.VISIBLE
                this.key.setText(row.key)
                this.value.text = if (row.key == R.string.plugin_store_info_source) value.removePrefix("https://") else value
                if (row.mono) {
                    this.value.typeface = mono
                    this.value.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                }
                if (row.key == R.string.plugin_store_info_source)
                    root.setOnClickListener { store.openUrl(value) }
                if (row.copyable)
                    root.setOnLongClickListener {
                        requireContext().getSystemService<ClipboardManager>()
                            ?.setPrimaryClip(ClipData.newPlainText(getString(row.key), value))
                        store.showPeek(getString(R.string.plugin_store_copied))
                        true
                    }
            }
        }
    }

    /** The page's blocks settle in one after another, a little below where they end up. */
    /** What is under the header rises into place; the header is there from the first frame, so the page never is empty. */
    private fun playEnterAnimation() {
        val baseDelay = 40L
        val duration = resources.getInteger(SlR.integer.sl_dur_slow).toLong()
        val offset = dp(12f)
        binding.detailContent.children.drop(1).take(13).forEachIndexed { i, child ->
            child.alpha = 0f
            child.translationY = offset
            child.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(baseDelay + i * 30L)
                .setDuration(duration)
                .setInterpolator(DecelerateInterpolator(2f))
                .start()
        }
    }

    private fun onScrolled(scrollY: Int) {
        val binding = _binding ?: return
        with(binding) {
            // A hairline under the bar once content scrolls beneath it; the plugin's name takes over the bar
            // when the one in the header has scrolled away.
            topBarBackground.alpha = (scrollY / dp(16f)).coerceIn(0f, 1f)
            name.getDrawingRect(nameBounds)
            scroll.offsetDescendantRectToMyCoords(name, nameBounds)
            val nameBottom = nameBounds.bottom - scrollY
            topTitle.alpha = ((dp(12f) - nameBottom) / dp(24f)).coerceIn(0f, 1f)
        }
    }

    private fun dp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    override fun onDestroyView() {
        verifyPulse?.cancel()
        verifyPulse = null
        installState = null
        dependencyRows = emptyList()
        releaseRows = emptyList()
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_ID = "plugin_id"
        private const val COLLAPSED_LINES = 6

        fun newInstance(pluginId: String): StoreDetailFragment =
            StoreDetailFragment().apply {
                arguments = bundleOf(ARG_ID to pluginId)
            }
    }
}
