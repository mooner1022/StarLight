/*
 * MainActivity.kt created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.withStarted
import androidx.transition.Fade
import androidx.transition.TransitionManager
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.appbar.AppBarLayout
import dev.mooner.starlight.databinding.ActivityMainBinding
import dev.mooner.starlight.diagnostics.Diagnosis
import dev.mooner.starlight.diagnostics.Diagnostics
import dev.mooner.starlight.logging.bindLogNotifier
import dev.mooner.starlight.plugincore.Session
import dev.mooner.starlight.plugincore.event.EventHandler
import dev.mooner.starlight.plugincore.event.Events
import dev.mooner.starlight.plugincore.event.on
import dev.mooner.starlight.plugincore.logger.LogData
import dev.mooner.starlight.plugincore.utils.hasFlag
import dev.mooner.starlight.ui.ViewPagerAdapter
import dev.mooner.starlight.ui.agent.agentSubtitle
import dev.mooner.starlight.ui.plugins.pluginsSubtitle
import dev.mooner.starlight.ui.plugins.setup.PluginSetupPrompter
import dev.mooner.starlight.ui.settings.update.AppUpdater
import dev.mooner.starlight.ui.settings.update.UpdateCheckResult
import dev.mooner.starlight.ui.settings.update.checkForUpdate
import dev.mooner.starlight.ui.settings.update.isAutoUpdateCheckEnabled
import dev.mooner.starlight.ui.logs.LogsFragment
import dev.mooner.starlight.ui.main.BottomNavBar
import dev.mooner.starlight.ui.main.ContentColumn
import dev.mooner.starlight.ui.main.MainNavigation
import dev.mooner.starlight.ui.main.NavMotion
import dev.mooner.starlight.ui.main.NavRailView
import dev.mooner.starlight.ui.main.PageBarHost
import dev.mooner.starlight.ui.main.TabContentTransition
import dev.mooner.starlight.utils.extendBehindStatusBar
import dev.mooner.starlight.utils.restartIfNotReady
import dev.mooner.starlight.utils.showChangelogDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import dev.mooner.configdsl.R as SlR

class MainActivity : AppCompatActivity(), PageBarHost {

    lateinit var binding: ActivityMainBinding
    private lateinit var updater: AppUpdater
    private lateinit var navigation: MainNavigation
    private lateinit var tabTransition: TabContentTransition
    private lateinit var contentColumn: ContentColumn
    private var currentTabId: Int = R.id.nav_home

    // Whether the user has folded the rail open or shut. Until they do it follows the width of the window.
    private var railExpanded: Boolean? = null

    override var pageBar: View? = null
        set(bar) {
            if (field === bar)
                return
            val slot = binding.pageBarSlot
            TransitionManager.beginDelayedTransition(slot.parent as ViewGroup, Fade().apply {
                listOfNotNull(field, bar, binding.bottomMenu).forEach(::addTarget)
                duration = resources.getInteger(R.integer.shell_dur_label_fade).toLong()
                interpolator = NavMotion.easeOut
            })
            field?.let(slot::removeView)
            bar?.let { slot.addView(it, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT) }
            field = bar

            // The page already ends above the bar with the tabs. Beside the rail it makes room only for the bar it has.
            if (navigation is BottomNavBar)
                binding.bottomMenu.isVisible = bar == null
            else
                binding.viewPager.updatePadding(
                    bottom = if (bar == null) 0 else resources.getDimensionPixelSize(R.dimen.shell_bar_clearance)
                )
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Brought back before the runtime started: start over without restoring the tabs, which need it.
        if (restartIfNotReady(carryOn = savedInstanceState == null && intent.opensNotices)) {
            super.onCreate(null)
            finish()
            return
        }
        super.onCreate(savedInstanceState)

        railExpanded = savedInstanceState
            ?.takeIf { it.containsKey(STATE_RAIL_EXPANDED) }
            ?.getBoolean(STATE_RAIL_EXPANDED)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        onBackPressedDispatcher.addCallback(this, backToHome)
        updater = AppUpdater(this)
        fitBehindSystemBars()

        bindLogNotifier { log ->
            !(log.flags hasFlag LogData.FLAG_COMPILE_RESULT)
        }

        setUpNavigation()

        binding.apply {
            viewPager.adapter = ViewPagerAdapter(this@MainActivity)
            viewPager.registerOnPageChangeCallback(getOnPageChangeCallback())
            viewPager.getChildAt(0).defaultFocusHighlightEnabled = false

            tabTransition = TabContentTransition(viewPager)
            contentColumn = ContentColumn(
                pager = viewPager,
                maxWidth = resources.getDimensionPixelSize(SlR.dimen.sl_max_content_width),
                fullWidthPage = ViewPagerAdapter.PAGE_LOGS,
                onChanged = { alignHeaderToContent() },
            )
            contentColumn.attach()

            skyHeader.nightStars?.brightness = 0.75f

            appBarLayout.addOnOffsetChangedListener(::handleOffsetUpdate)
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    Diagnostics.state.collect { state ->
                        navigation.setBadge(R.id.nav_logs, state.count(Diagnosis::isProblem))
                        // The titles of the home and logs tabs tell of it.
                        onPageChanged(currentTabId)
                    }
                }
                EventHandler.on<Events.Plugin.SetupRequested>(this) {
                    withContext(Dispatchers.Main) {
                        PluginSetupPrompter.promptRequested(this@MainActivity, this@MainActivity, plugin)
                    }
                }
            }
        }

        if (savedInstanceState == null && intent.opensNotices)
            showNotices()

        val prefs = getSharedPreferences("general", 0)
        val lastVersionCode = prefs.getInt("lastVersionCode", 0)
        if (lastVersionCode < BuildConfig.VERSION_CODE) {
            showChangelogDialog(getString(R.string.app_updated))
            prefs.edit {
                putInt("lastVersionCode", BuildConfig.VERSION_CODE)
            }
        } else if (savedInstanceState == null) {
            checkUpdateOnStart()
            // Not over the changelog. The plugin list still offers the setup until it is done.
            PluginSetupPrompter.promptOnLaunch(this, this)
        }
    }

    private fun checkUpdateOnStart() {
        // Play builds update only through Google Play.
        if (!BuildConfig.SELF_UPDATE || isUpdateChecked || !isAutoUpdateCheckEnabled)
            return
        isUpdateChecked = true
        lifecycleScope.launch {
            val update = checkForUpdate() as? UpdateCheckResult.Available ?: return@launch
            withStarted {
                updater.showUpdateDialog(update)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.opensNotices)
            showNotices()
    }

    private fun showNotices() {
        setCurrentTab(R.id.nav_logs)
        supportFragmentManager.setFragmentResult(LogsFragment.REQUEST_NOTICES, Bundle.EMPTY)
    }

    // Back on another tab returns home. On home it is left to the system, so predictive back can show
    // the app closing.
    private val backToHome = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() =
            setCurrentTab(R.id.nav_home)
    }

    private fun setCurrentTab(id: Int) {
        showPage(ViewPagerAdapter.positionOfTab(id))
        navigation.selectItem(id)
        onPageChanged(id)
    }

    private fun getOnPageChangeCallback() =
        object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                val id = ViewPagerAdapter.tabIdAt(position)
                navigation.selectItem(id)
                onPageChanged(id)
            }
        }

    private fun handleMenuItemSelection(id: Int) {
        showPage(ViewPagerAdapter.positionOfTab(id))
        onPageChanged(id)
    }

    // Slides only to a neighbouring page. Over several pages, a frame stalled by a tab being created makes the slide
    // pass its page and stop on the last one, and the pager doesn't report where it stopped: the menu and the
    // title would show one tab and the page another. A page further away is shown at once, and fades in.
    private fun showPage(index: Int) {
        val pager = binding.viewPager
        val distance = abs(index - pager.currentItem)
        pager.setCurrentItem(index, distance <= 1)
        if (distance > 1)
            tabTransition.play()
    }

    /**
     * Finds the bar or the rail of this layout. The menu of tabs and its listener are the same for both; the rail
     * also remembers whether the user folded it, and starts open from a wide enough window.
     */
    private fun setUpNavigation() {
        // The bar of a narrow window and the rail of a wide one have the one id, in their own layouts.
        val menu = binding.bottomMenu as MainNavigation
        navigation = menu
        menu.selectItem(R.id.nav_home)
        menu.onItemSelected = ::handleMenuItemSelection

        if (menu is NavRailView) {
            val wideEnough = resources.configuration.screenWidthDp >= resources.getInteger(R.integer.shell_rail_open_from_dp)
            menu.expandTo(railExpanded ?: wideEnough, animate = false)
            menu.onExpandedChanged = { expanded -> railExpanded = expanded }
        }
    }

    /**
     * Draws behind the system bars. The sky runs up behind the status bar, and the app bar, which holds the
     * title, starts under it; when it folds away that much of it stays, so the tabs' content never goes under
     * the clock. The rest is kept clear of the bars, and this one listener is the only place the insets go:
     * nothing below the root sees them.
     */
    private fun fitBehindSystemBars() {
        enableEdgeToEdge()
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.updatePadding(left = insets.left, top = 0, right = insets.right, bottom = insets.bottom)
            binding.appBarLayout.updatePadding(top = insets.top)
            // The rail of the wide layout starts under the status bar too.
            binding.constraintLayout2?.updatePadding(top = insets.top)
            binding.skyHeader.extendBehindStatusBar(insets.top)
            // The bar floats over the page, so what is behind the system's navigation is the page's own.
            window.navigationBarColor = ContextCompat.getColor(this, SlR.color.sl_canvas)
            WindowInsetsCompat.CONSUMED
        }
    }

    private fun handleOffsetUpdate(appBarLayout: AppBarLayout, verticalOffset: Int) {
        val alpha = 1.0f - abs(
            verticalOffset / appBarLayout.totalScrollRange.toFloat()
        )
        binding.apply {
            statusText.alpha = alpha
            titleText.alpha = alpha
            skyHeader.root.alpha = alpha
            skyHeader.nightStars?.parallax = -verticalOffset * 0.3f
        }
    }

    fun onPageChanged(id: Int) {
        val (title, status) = with(applicationContext) {
            when(id) {
                R.id.nav_home ->
                    getText(R.string.app_name) to
                            (Diagnostics.powerWarning ?: getText(R.string.app_version))

                R.id.nav_projects ->
                    getText(R.string.title_projects) to
                            getString(R.string.subtitle_projects)
                                .format(Session.projectManager.getEnabledProjects().size)

                R.id.nav_agent ->
                    getText(R.string.agent_title) to
                            agentSubtitle()

                R.id.nav_plugins ->
                    getText(R.string.title_plugins) to
                            pluginsSubtitle()

                R.id.nav_logs ->
                    getString(R.string.title_logs) to logsSubtitle()

                R.id.nav_settings ->
                    applicationContext.getText(R.string.title_settings) to ""

                else ->
                    null to null
            }
        }

        binding.titleText.text  = title
        binding.statusText.text = status
        currentTabId = id
        backToHome.isEnabled = id != R.id.nav_home
        alignHeaderToContent()
    }

    private fun logsSubtitle(): String {
        val problems = Diagnostics.state.value.count(Diagnosis::isProblem)
        return if (problems == 0)
            getString(R.string.logs_all_well)
        else
            resources.getQuantityString(R.plurals.logs_problems, problems, problems)
    }

    /**
     * Starts the title where the page's content does, and keeps the page's bar as wide. On a window wide enough for
     * the content to keep to a column, the column is centered, and the two would otherwise be left far from it.
     */
    private fun alignHeaderToContent() {
        if (!::contentColumn.isInitialized)
            return
        val inset = contentColumn.insetFor(ViewPagerAdapter.positionOfTab(currentTabId)).toFloat()
        val shift = if (binding.root.layoutDirection == View.LAYOUT_DIRECTION_RTL) -inset else inset
        binding.titleText.translationX = shift
        binding.statusText.translationX = shift
        binding.pageBarSlot.updatePadding(left = inset.toInt(), right = inset.toInt())
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        railExpanded?.let { outState.putBoolean(STATE_RAIL_EXPANDED, it) }
    }

    companion object {
        private const val STATE_RAIL_EXPANDED = "railExpanded"
        private const val EXTRA_NOTICES = "notices"

        private var isUpdateChecked = false

        private val Intent.opensNotices: Boolean
            get() = getBooleanExtra(EXTRA_NOTICES, false)

        /** Opens the notices of the Logs tab. */
        fun noticesIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_NOTICES, true)
    }
}
