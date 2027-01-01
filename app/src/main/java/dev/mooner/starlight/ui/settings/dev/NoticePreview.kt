package dev.mooner.starlight.ui.settings.dev

import android.content.Context
import dev.mooner.configdsl.ConfigStructure
import dev.mooner.configdsl.config
import dev.mooner.configdsl.options.toggle
import dev.mooner.starlight.R
import dev.mooner.starlight.diagnostics.Diagnosis
import dev.mooner.starlight.diagnostics.DiagnosticPreviews
import dev.mooner.starlight.utils.startConfigActivity

/** A toggle for each notice that can be shown without its cause, which reads as the notice does. */
fun Context.startNoticePreview() {
    startConfigActivity(
        title = "개발자 모드",
        subTitle = "알림 미리보기",
        struct = noticePreviewStructure(),
    )
}

private fun Context.noticePreviewStructure(): ConfigStructure = config {
    val (problems, news) = DiagnosticPreviews.all
        .map { Diagnosis(it, it.check(this@noticePreviewStructure)) }
        .partition(Diagnosis::isProblem)
    for ((titleId, notices) in listOf(R.string.notices_problems to problems, R.string.notices_news to news))
        category {
            id = resources.getResourceEntryName(titleId)
            title = getString(titleId)
            textColor = getColor(R.color.main_bright)
            items {
                for ((diagnostic, result) in notices)
                    toggle {
                        id = diagnostic.id
                        title = result.summary
                        description = result.detail
                        iconResId = diagnostic.icon
                        defaultValue = diagnostic in DiagnosticPreviews.shown.value
                        setOnValueChangedListener { _, isShown ->
                            if (isShown)
                                DiagnosticPreviews.show(diagnostic)
                            else
                                DiagnosticPreviews.hide(diagnostic.id)
                        }
                    }
            }
        }
}
