package dev.mooner.starlight.diagnostics

import android.content.Context
import dev.mooner.starlight.core.CrashGuard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Notices shown without their cause, for the developer mode: some causes stop every bot, and others can't be had at
 * will. They go through [Diagnostics.state] like the rest, so all that shows a notice shows them, until the app restarts.
 *
 * What goes wrong in a project has none: its notice reads the project itself, and a script that throws is easily made.
 */
internal object DiagnosticPreviews {

    private val mShown = MutableStateFlow(emptyList<Diagnostic>())
    val shown: StateFlow<List<Diagnostic>> = mShown.asStateFlow()

    val all: List<Diagnostic> by lazy {
        val now = System.currentTimeMillis()
        with(Diagnostics) {
            listOf(
                preview(notificationAccess) { notificationAccessOff() },
                preview(globalPower) { powerOff() },
                preview(packageRules) { noPackageRules() },
                preview(approvalDiagnostic(conversationId = "", callId = "preview", description = "Write main.js in example")),
                preview(updateDiagnostic(version = "9.9.9", checkedMillis = now)),
                preview(crashDiagnostic(CrashGuard.Crash(now, whileStarting = false, signature = "", summary = "", report = ""))),
            )
        }
    }

    /** Looks as the [original] does and says [answer], but its buttons solve nothing: they only put it away. */
    fun preview(
        original: Diagnostic,
        answer: DiagnosticCheckScope.(Context) -> DiagnosticResult = { original.check(it) },
    ): Diagnostic =
        diagnostic(original.id) {
            title(original.title)
            icon = original.icon
            isAlerting = original.isAlerting
            isPreview = true
            check(answer)
            fix(original.fixLabel) {}
            seen { hide(original.id) }
        }

    fun show(preview: Diagnostic) {
        mShown.update { it - preview + preview }
    }

    fun hide(id: String) {
        mShown.update { shown -> shown.filterNot { it.id == id } }
    }

    /** The [questions] with each preview shown now in the place of the one it is of, or else after them. */
    fun over(questions: List<Diagnostic>): Collection<Diagnostic> =
        (questions + shown.value).associateBy(Diagnostic::id).values
}
