/*
 * ConfigDSL.kt created by Minki Moon(mooner1022) on 2/17/24, 6:01 PM
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.configdsl

import android.util.Log
import dev.mooner.configdsl.adapters.ParentConfigAdapter
import dev.mooner.configdsl.utils.ConfigDialogProvider
import dev.mooner.configdsl.utils.MaterialDialogProvider
import kotlinx.serialization.json.JsonElement
import kotlin.coroutines.CoroutineContext

internal typealias ParentAdapterInstanceBlock = (ConfigStructure, MutableDataMap, CoroutineContext) -> ParentConfigAdapter
typealias DataMap        = Map<String, DataMapEntry>
typealias MutableDataMap = MutableMap<String, MutableDataMapEntry>
typealias DataMapEntry        = Map<String, JsonElement>
typealias MutableDataMapEntry = MutableMap<String, JsonElement>

object ConfigDSL {

    private lateinit var createInstance: ParentAdapterInstanceBlock

    var dialogProvider: ConfigDialogProvider = MaterialDialogProvider
        private set

    fun registerAdapterImpl(createInstance: ParentAdapterInstanceBlock) {
        this.createInstance = createInstance
    }

    fun registerDialogProvider(provider: ConfigDialogProvider) {
        dialogProvider = provider
    }

    /*
    internal fun createParentAdapter(
        configStructure  : ConfigStructure,
        configData       : MutableDataMap,
        coroutineContext : CoroutineContext,
    ): ParentConfigAdapter<*> =
        this.createInstance(configStructure, configData, coroutineContext)
     */

    var iconTint: (android.content.Context, Int) -> Int = { _, color -> color }
        private set

    fun registerIconTint(transform: (context: android.content.Context, color: Int) -> Int) {
        iconTint = transform
    }

    var isDevMode: () -> Boolean = { false }
        private set

    fun registerDevModeProvider(provider: () -> Boolean) {
        isDevMode = provider
    }

    /**
     * What is done with an error thrown by code a config handed to one of its options: a binding, a listener, a
     * `visibleWhen` rule, a message. The error ends at the option: a binding that fails stops, and one that reads a
     * value on a period tries again at the next; a rule that fails leaves its row shown; a listener that fails
     * doesn't keep the value from being saved. It is given here with the id of the option and which of them
     * failed, and written to the system log unless the host registers its own.
     *
     * Which of them is one of [CALL_BINDING], [CALL_VISIBLE_WHEN], [CALL_LISTENER], [CALL_MESSAGE] and
     * [CALL_ACTION]. The last three follow from what the user did on a row, and the user was told on the screen
     * that it failed; the first two happen on their own, and are given once for an option.
     *
     * @since 1.3.0
     */
    var onError: (optionId: String, what: String, error: Throwable) -> Unit = { optionId, what, error ->
        Log.w("ConfigDSL", "The $what of config option '$optionId' failed", error)
    }
        private set

    /** A binding: `bind`, `bindValue`, `bindTitle`, `bindDescription`. @since 1.3.0 */
    const val CALL_BINDING: String = "binding"
    /** A `visibleWhen` rule. @since 1.3.0 */
    const val CALL_VISIBLE_WHEN: String = "visibleWhen"
    /** A listener of a click, or of a value the user changed. @since 1.3.0 */
    const val CALL_LISTENER: String = "listener"
    /** The message of a question asked before something is done. @since 1.3.0 */
    const val CALL_MESSAGE: String = "message"
    /** The `action` of a button, failing to link. One that throws an exception only tells the user. @since 1.3.0 */
    const val CALL_ACTION: String = "action"

    /** @since 1.3.0 */
    fun registerErrorHandler(handler: (optionId: String, what: String, error: Throwable) -> Unit) {
        onError = handler
    }
}