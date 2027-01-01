package dev.mooner.configdsl

import android.view.View
import dev.mooner.configdsl.ConfigDSL.CALL_BINDING
import dev.mooner.configdsl.utils.PeekType
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.time.Duration

/*
 * Code that whoever wrote a config handed to one of its options, a plugin most of all: a binding, a listener, a rule,
 * a message. What it throws ends at the option. Thrown further it would end the screen the option is drawn on, and
 * the app with it, or the loop that saves what is changed on that screen.
 *
 * A LinkageError counts beside an Exception: it is what a plugin built against another version of this library
 * fails with.
 */

/** Runs [block], [fallback] standing for what it gives if it fails. With [once], only its first failure is told. */
internal inline fun <T> ConfigOption<*, *>.guarded(what: String, fallback: T, once: Boolean = false, block: () -> T): T =
    try {
        block()
    } catch (e: Exception) {
        reportError(what, e, once)
        fallback
    } catch (e: LinkageError) {
        reportError(what, e, once)
        fallback
    }

/**
 * Runs [block] for something the user did on [view], and tells them if it fails. Null is a failure: what was to
 * follow from the result doesn't.
 */
internal inline fun <T: Any> ConfigOption<*, *>.guardedTap(view: View, what: String, block: () -> T): T? =
    try {
        block()
    } catch (e: Exception) {
        reportError(what, e)
        peekError(view, e)
        null
    } catch (e: LinkageError) {
        reportError(what, e)
        peekError(view, e)
        null
    }

/**
 * Hands what [block] gives to [update], every [every]. A call that fails is left out and made again at the next:
 * what a plugin reads may be away for a while, as a connection is while it is made again.
 */
internal suspend fun <T> ConfigOption<*, *>.everyTick(every: Duration, block: suspend () -> T, update: (T) -> Unit) {
    while (true) {
        try {
            update(block())
        } catch (e: Exception) {
            // Ends the loop if it was cancelled; a timeout in the called code is a CancellationException too.
            currentCoroutineContext().ensureActive()
            reportError(CALL_BINDING, e, once = true)
        } catch (e: LinkageError) {
            reportError(CALL_BINDING, e, once = true)
        }
        delay(every)
    }
}

internal fun ConfigOption<*, *>.reportError(what: String, error: Throwable, once: Boolean = false) {
    if (once && !reportedCalls.add(what))
        return
    runCatching { ConfigDSL.onError(id, what, error) }
}

internal fun peekError(view: View, error: Throwable) {
    runCatching { ConfigDSL.dialogProvider.peek(view, error.message ?: error.toString(), PeekType.ERROR) }
}
