package dev.mooner.starlight.ui

import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import dev.mooner.starlight.MainActivity
import dev.mooner.starlight.R
import dev.mooner.starlight.ui.agent.AgentFragment
import dev.mooner.starlight.ui.home.HomeFragment
import dev.mooner.starlight.ui.logs.LogsFragment
import dev.mooner.starlight.ui.plugins.PluginsFragment
import dev.mooner.starlight.ui.projects.ProjectsFragment
import dev.mooner.starlight.ui.settings.SettingsFragment

class ViewPagerAdapter(activity: MainActivity): FragmentStateAdapter(activity) {

    companion object {
        const val PAGE_COUNT = 6

        /** The page of the logs, which is as wide as the window where the others keep to a column. */
        const val PAGE_LOGS = 4

        // The tab of each page, in the order of the pages.
        private val TAB_IDS = intArrayOf(
            R.id.nav_home,
            R.id.nav_projects,
            R.id.nav_agent,
            R.id.nav_plugins,
            R.id.nav_logs,
            R.id.nav_settings,
        )

        /** The id of the tab that opens the page at [position]; the home tab's for a position there is no page at. */
        fun tabIdAt(position: Int): Int =
            TAB_IDS.getOrElse(position) { R.id.nav_home }

        /** The position of the page the tab [id] opens; the first page for an id that is no tab's. */
        fun positionOfTab(id: Int): Int =
            TAB_IDS.indexOf(id).coerceAtLeast(0)
    }

    override fun getItemCount(): Int = PAGE_COUNT

    override fun createFragment(position: Int): Fragment {
        return when(position) {
            0 -> HomeFragment()
            1 -> ProjectsFragment()
            2 -> AgentFragment()
            3 -> PluginsFragment()
            4 -> LogsFragment()
            5 -> SettingsFragment()
            else -> HomeFragment()
        }
    }

}
