// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit

@Composable
internal actual fun rememberLibraryViewChoice(): LibraryViewChoice {
    val context = LocalContext.current.applicationContext
    // The theme's file, which the backup rules leave out with every other preference.
    return remember(context) { libraryViewChoiceIn(context.getSharedPreferences("braindance", Context.MODE_PRIVATE)) }
}

/**
 * The choice as [preferences] keep it. A value that is not text, which only a later version or a hand edit can leave,
 * reads as the grid like any other unknown one: `getString` would throw on it, and the app would not start.
 */
internal fun libraryViewChoiceIn(preferences: SharedPreferences): LibraryViewChoice {
    val mode = LibraryViewMode.restore(preferences.all[LIBRARY_VIEW_KEY] as? String)
    return LibraryViewChoice(mode) { choice ->
        preferences.edit { putString(LIBRARY_VIEW_KEY, choice.storedValue) }
    }
}
