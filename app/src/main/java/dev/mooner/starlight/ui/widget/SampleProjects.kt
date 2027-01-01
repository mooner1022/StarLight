package dev.mooner.starlight.ui.widget

import dev.mooner.starlight.plugincore.project.ProjectInfo
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate

/** The made-up projects that widgets show where they are picked: a new user has none that would fill them. */
internal object SampleProjects {

    val attendance: ProjectInfo get() = project(translate {
        Locale.ENGLISH { "Attendance" }
        Locale.KOREAN  { "출석봇" }
    })

    val translator: ProjectInfo get() = project(translate {
        Locale.ENGLISH { "Translator" }
        Locale.KOREAN  { "번역봇" }
    })

    val weather: ProjectInfo get() = project(translate {
        Locale.ENGLISH { "Weather" }
        Locale.KOREAN  { "날씨봇" }
    })

    val wordChain: ProjectInfo get() = project(translate {
        Locale.ENGLISH { "Word chain" }
        Locale.KOREAN  { "끝말잇기" }
    })

    val notices: ProjectInfo get() = project(translate {
        Locale.ENGLISH { "Notices" }
        Locale.KOREAN  { "공지봇" }
    })

    private fun project(name: String): ProjectInfo =
        ProjectInfo(name = name, mainScript = "", languageId = "", isEnabled = true)
}
