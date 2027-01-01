package dev.mooner.starlight.diagnostics

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import dev.mooner.starlight.plugincore.project.Project
import dev.mooner.starlight.plugincore.translation.TranslationBuilderBlock
import dev.mooner.starlight.plugincore.translation.translate

enum class DiagnosticLevel {
    OK,
    INFO,
    /** Nothing is wrong, but it is good to know. It goes once the user has seen it. */
    NEWS,
    WARNING,
    ERROR;

    val isProblem: Boolean
        get() = this == WARNING || this == ERROR
}

data class DiagnosticResult(
    val level: DiagnosticLevel,
    val summary: String,
    /** What it leads to, or where to look. */
    val detail: String? = null,
    /** When it happened, if that is known. */
    val millis: Long? = null,
)

/** What a [diagnostic] says now. */
data class Diagnosis(
    val diagnostic: Diagnostic,
    val result: DiagnosticResult,
) {
    /** There is something for the user to do. */
    val isProblem: Boolean
        get() = result.level.isProblem

    val isNews: Boolean
        get() = result.level == DiagnosticLevel.NEWS
}

class Diagnostic internal constructor(
    val id: String,
    @DrawableRes val icon: Int,
    private val titleProvider: () -> String,
    /** The project it asks about, whose icon stands for it. */
    val project: Project?,
    /** A problem it finds is told with a system notification too. */
    val isAlerting: Boolean,
    private val checker: DiagnosticCheckScope.(Context) -> DiagnosticResult,
    /** What [fix] is called on its button. */
    @StringRes val fixLabel: Int,
    private val fixer: ((Context) -> Unit)?,
    private val seer: ((Context) -> Unit)?,
    /** Shown without its cause, by [DiagnosticPreviews]. */
    val isPreview: Boolean,
) {

    val title: String
        get() = titleProvider()

    val isFixable: Boolean
        get() = fixer != null

    fun check(context: Context): DiagnosticResult =
        runCatching { DiagnosticCheckScope.checker(context) }
            .getOrElse { DiagnosticResult(DiagnosticLevel.ERROR, it.message ?: it.javaClass.simpleName) }

    fun fix(context: Context) {
        fixer?.invoke(context)
        see(context)
    }

    /** The user has seen a [DiagnosticLevel.NEWS]. */
    fun see(context: Context) {
        seer?.invoke(context)
    }

    /** Two that ask the same are the same, so that [Diagnostics.state] changes only when an answer does. */
    override fun equals(other: Any?): Boolean =
        other is Diagnostic && other.id == id && other.isPreview == isPreview

    override fun hashCode(): Int =
        id.hashCode()
}

@DslMarker
annotation class DiagnosticDsl

@DiagnosticDsl
object DiagnosticCheckScope {

    fun ok(block: TranslationBuilderBlock): DiagnosticResult =
        DiagnosticResult(DiagnosticLevel.OK, translate(block))

    fun info(block: TranslationBuilderBlock): DiagnosticResult =
        DiagnosticResult(DiagnosticLevel.INFO, translate(block))

    fun news(block: TranslationBuilderBlock): DiagnosticResult =
        DiagnosticResult(DiagnosticLevel.NEWS, translate(block))

    fun warning(block: TranslationBuilderBlock): DiagnosticResult =
        DiagnosticResult(DiagnosticLevel.WARNING, translate(block))

    fun error(block: TranslationBuilderBlock): DiagnosticResult =
        DiagnosticResult(DiagnosticLevel.ERROR, translate(block))

    infix fun DiagnosticResult.detail(block: TranslationBuilderBlock): DiagnosticResult =
        detail(translate(block))

    infix fun DiagnosticResult.detail(text: String): DiagnosticResult =
        copy(detail = text)

    infix fun DiagnosticResult.since(millis: Long): DiagnosticResult =
        copy(millis = millis)
}

@DiagnosticDsl
class DiagnosticBuilder internal constructor(
    private val id: String,
) {

    private var titleProvider: (() -> String)? = null
    private var checker: (DiagnosticCheckScope.(Context) -> DiagnosticResult)? = null
    @StringRes
    private var fixLabel: Int = 0
    private var fixer: ((Context) -> Unit)? = null
    private var seer: ((Context) -> Unit)? = null

    @DrawableRes
    var icon: Int = 0
    var project: Project? = null
    var isAlerting: Boolean = false
    internal var isPreview: Boolean = false

    fun title(block: TranslationBuilderBlock) {
        titleProvider = { translate(block) }
    }

    fun title(text: String) {
        titleProvider = { text }
    }

    fun check(block: DiagnosticCheckScope.(context: Context) -> DiagnosticResult) {
        checker = block
    }

    fun fix(@StringRes label: Int, block: (context: Context) -> Unit) {
        fixLabel = label
        fixer = block
    }

    /** Fixed on the screen that [intent] opens. */
    fun fixOnScreen(@StringRes label: Int, intent: (context: Context) -> Intent) =
        fix(label) { context ->
            context.startActivity(intent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

    fun seen(block: (context: Context) -> Unit) {
        seer = block
    }

    internal fun build(): Diagnostic =
        Diagnostic(
            id = id,
            icon = icon,
            titleProvider = requireNotNull(titleProvider) { "Diagnostic '$id' must have a title" },
            project = project,
            isAlerting = isAlerting,
            checker = requireNotNull(checker) { "Diagnostic '$id' must have a check" },
            fixLabel = fixLabel,
            fixer = fixer,
            seer = seer,
            isPreview = isPreview,
        )
}

fun diagnostic(id: String, block: DiagnosticBuilder.() -> Unit): Diagnostic =
    DiagnosticBuilder(id).apply(block).build()
