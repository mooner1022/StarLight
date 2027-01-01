/*
 * UnsavedChanges.kt created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.ui.common

import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import dev.mooner.starlight.R
import dev.mooner.configdsl.R as SlR

/**
 * Asks before a screen with a save button is left with changes that weren't saved, whether through the
 * back key or [backButton].
 *
 * [hasChanges] says whether there are any. [save] saves them and returns false when it couldn't, in which
 * case the screen stays open with what it told the user.
 */
fun ComponentActivity.confirmLeavingUnsaved(backButton: View, hasChanges: () -> Boolean, save: () -> Boolean) {
    onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() =
            leaveConfirmingUnsaved(hasChanges, save, leave = ::finish)
    })
    backButton.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
}

/**
 * Asks as [confirmLeavingUnsaved] does, for an action that closes the screen: [leave] runs at once without changes,
 * or once they are saved or given up.
 */
fun ComponentActivity.leaveConfirmingUnsaved(hasChanges: () -> Boolean, save: () -> Boolean, leave: () -> Unit) {
    if (!hasChanges())
        return leave()
    showSheet {
        title = getString(R.string.unsaved_title)
        message = getString(R.string.unsaved_message)
        icon = SlR.drawable.ic_sl_edit
        positive(R.string.save) {
            if (save())
                leave()
        }
        negative(R.string.unsaved_discard) { leave() }
    }
}
