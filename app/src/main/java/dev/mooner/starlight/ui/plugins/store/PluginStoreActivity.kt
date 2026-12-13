package dev.mooner.starlight.ui.plugins.store

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.marginBottom
import androidx.core.view.updatePadding
import androidx.fragment.app.commit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.mooner.peekalert.PeekAlert
import dev.mooner.starlight.R
import dev.mooner.configdsl.R as SlR
import dev.mooner.starlight.databinding.ActivityPluginStoreBinding
import dev.mooner.starlight.databinding.ItemStoreDependencyBinding
import dev.mooner.starlight.ui.common.showSheet
import dev.mooner.starlight.utils.createFailurePeek
import dev.mooner.starlight.utils.createSimplePeek
import dev.mooner.starlight.utils.isNightMode
import dev.mooner.starlight.utils.restartApplication
import dev.mooner.starlight.utils.restartIfNotReady
import kotlinx.coroutines.launch

class PluginStoreActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPluginStoreBinding
    private val viewModel: StoreViewModel by viewModels()

    private var restartStarAnimator: ObjectAnimator? = null
    private var isRestartBarShown = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // Brought back before the runtime started: start over from the splash, without restoring what needs it.
        if (restartIfNotReady()) {
            super.onCreate(null)
            finish()
            return
        }
        super.onCreate(savedInstanceState)
        binding = ActivityPluginStoreBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // Draw behind the status bar so the store's sky header blends seamlessly under the clock.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime()
            )
            view.updatePadding(left = insets.left, right = insets.right, bottom = insets.bottom)
            windowInsets
        }
        val isNight = isNightMode()
        val systemBars = WindowCompat.getInsetsController(window, binding.root)
        window.statusBarColor = Color.TRANSPARENT
        systemBars.isAppearanceLightStatusBars = !isNight
        // The navigation bar takes the page's color too, instead of the default black. Below Android 8.1 its
        // buttons are always white, so it stays as it is.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            window.navigationBarColor = getColor(SlR.color.sl_canvas)
            systemBars.isAppearanceLightNavigationBars = !isNight
        }

        if (savedInstanceState == null)
            supportFragmentManager.commit {
                setReorderingAllowed(true)
                replace(R.id.storeContainer, StoreHomeFragment())
            }

        binding.restartAction.setOnClickListener { restartApplication() }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.pendingRestart.collect(::updateRestartBar) }
                launch {
                    viewModel.errors.collect { (name, error) ->
                        createFailurePeek(
                            getString(R.string.plugin_store_install_failed, name, error.message ?: error.toString()),
                            PeekAlert.Position.Top,
                        ).peek()
                    }
                }
            }
        }
    }

    fun openDetail(pluginId: String) {
        supportFragmentManager.commit {
            setReorderingAllowed(true)
            // The page slides in whole. Growing it out of the tapped card showed an empty canvas over the list
            // until its content faded in.
            setCustomAnimations(R.anim.store_enter, R.anim.store_exit, R.anim.store_pop_enter, R.anim.store_pop_exit)
            replace(R.id.storeContainer, StoreDetailFragment.newInstance(pluginId))
            addToBackStack(pluginId)
        }
    }

    fun requestInstall(plugin: StorePlugin, release: StoreRelease = plugin.latest) {
        val index = (viewModel.state.value as? StoreLoadState.Loaded)?.index ?: return
        val missing = viewModel.missingDependencies(release)
        if (missing.isEmpty()) {
            viewModel.install(plugin, release)
            return
        }
        val available = missing
            .filter { dependency -> index.find(dependency.pluginId)?.let { dependency.accepts(it.latest.version) } == true }
            .map { it.pluginId }
        showSheet {
            title = getString(R.string.plugin_store_deps_title)
            message = getString(R.string.plugin_store_deps_message, plugin.name)
            iconLoader = { loadStoreImage(plugin.icon) }
            content { inflater, parent ->
                for (dependency in missing) {
                    val target = index.find(dependency.pluginId)
                    ItemStoreDependencyBinding.inflate(inflater, parent, true).apply {
                        iconFrame.clipToOutline = true
                        icon.loadStoreImage(target?.icon)
                        name.text = target?.name ?: dependency.pluginId
                        version.text = "${dependency.pluginId} · ${dependencyRange(dependency)}"
                        // What happens to the dependency, as a pill: gold when it comes along, red when it can't.
                        val (text, canInstall) = when {
                            target == null                                  -> R.string.plugin_store_dep_unknown to false
                            !dependency.accepts(target.latest.version)      -> R.string.plugin_store_dep_no_compatible to false
                            viewModel.installedVersionOf(target.id) != null -> R.string.plugin_store_deps_update to true
                            else                                            -> R.string.plugin_store_deps_with to true
                        }
                        status.setText(text)
                        status.setBackgroundResource(if (canInstall) SlR.drawable.bg_sl_pill_gold else SlR.drawable.bg_sl_pill_err)
                        status.setTextColor(getColor(if (canInstall) SlR.color.sl_text_gold else SlR.color.sl_danger))
                    }
                }
            }
            positive(getString(R.string.plugin_store_deps_install_all)) {
                viewModel.install(plugin, release, available)
            }
            negative(getString(R.string.cancel))
        }
    }

    fun burst(view: View) =
        binding.sparkles.burst(view)

    fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (_: ActivityNotFoundException) {
            showPeek(url)
        }
    }

    fun showPeek(text: String) =
        createSimplePeek(text = text) {
            iconRes = R.drawable.ic_store_sparkle
            iconTint(res = R.color.peek_accent)
        }.peek()

    private fun updateRestartBar(count: Int) {
        val bar = binding.restartBar
        if (count > 0)
            binding.restartText.text = getString(R.string.plugin_store_restart_pending, count)
        when {
            count > 0 && !isRestartBarShown -> {
                isRestartBarShown = true
                bar.visibility = View.VISIBLE
                bar.translationY = bar.height + bar.marginBottom + 80f
                bar.animate()
                    .translationY(0f)
                    .setInterpolator(OvershootInterpolator(1.1f))
                    .setDuration(520)
                    .start()
                restartStarAnimator = ObjectAnimator.ofFloat(binding.restartStar, View.ROTATION, 0f, 360f).apply {
                    duration = 6000
                    repeatCount = ValueAnimator.INFINITE
                    interpolator = LinearInterpolator()
                    start()
                }
            }
            count > 0 -> {
                binding.restartStar.animate().cancel()
                binding.restartStar.scaleX = 1.5f
                binding.restartStar.scaleY = 1.5f
                binding.restartStar.animate().scaleX(1f).scaleY(1f).setDuration(400).start()
            }
            isRestartBarShown -> {
                isRestartBarShown = false
                restartStarAnimator?.cancel()
                bar.animate()
                    .translationY(bar.height + bar.marginBottom + 80f)
                    .setDuration(260)
                    .withEndAction { bar.visibility = View.INVISIBLE }
                    .start()
            }
        }
    }

    override fun onDestroy() {
        restartStarAnimator?.cancel()
        super.onDestroy()
    }
}
