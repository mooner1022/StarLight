package dev.mooner.starlight.ui.widget

import androidx.annotation.StringRes
import dev.mooner.starlight.R
import dev.mooner.starlight.plugincore.widget.WidgetDefinition
import dev.mooner.starlight.ui.agent.AgentWidget
import dev.mooner.starlight.ui.widget.resource.AppLoadWidget
import dev.mooner.starlight.ui.widget.resource.CpuColumnsWidget
import dev.mooner.starlight.ui.widget.resource.CpuHeatMapWidget
import dev.mooner.starlight.ui.widget.resource.CpuLayersWidget
import dev.mooner.starlight.ui.widget.resource.CpuLinesWidget
import dev.mooner.starlight.ui.widget.resource.CpuRankingWidget
import dev.mooner.starlight.ui.widget.resource.CpuTreemapWidget
import dev.mooner.starlight.ui.widget.resource.MemoryWidget
import dev.mooner.starlight.ui.widget.resource.RunTimelineWidget
import dev.mooner.starlight.ui.widget.resource.UsageStripWidget

/** The widgets that come with the app, in the groups and the order they are picked from. */
enum class WidgetGroup(@StringRes val title: Int, vararg widgets: WidgetDefinition) {

    BASIC(
        R.string.home_widgets_basic,
        StatusWidget,
        UptimeWidget,
        LogsWidget,
        ErrorMonitorWidget,
        JobsWidget,
        MessageActivityWidget,
        ScriptWidget,
        AgentWidget,
    ),
    USAGE(
        R.string.home_widgets_usage,
        CpuRankingWidget,
        CpuTreemapWidget,
        CpuColumnsWidget,
        CpuLayersWidget,
        CpuHeatMapWidget,
        CpuLinesWidget,
        RunTimelineWidget,
        MemoryWidget,
        AppLoadWidget,
        UsageStripWidget,
    );

    val widgets: List<WidgetDefinition> = widgets.asList()

    companion object {

        /** The group of the widget [id], or null for one that comes with a plugin. */
        fun of(id: String): WidgetGroup? =
            entries.find { group -> group.widgets.any { it.id == id } }
    }
}
