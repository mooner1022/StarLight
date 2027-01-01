package dev.mooner.starlight.utils

import android.content.Context
import android.database.ContentObserver
import android.provider.Settings
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Emits each time the system's secure setting [name] changes. */
fun Context.secureSettingChanges(name: String): Flow<Unit> = callbackFlow {
    val observer = object : ContentObserver(null) {
        override fun onChange(selfChange: Boolean) {
            trySend(Unit)
        }
    }
    contentResolver.registerContentObserver(Settings.Secure.getUriFor(name), false, observer)
    awaitClose { contentResolver.unregisterContentObserver(observer) }
}
