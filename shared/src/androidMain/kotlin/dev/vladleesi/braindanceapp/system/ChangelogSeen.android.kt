// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit

@Composable
internal actual fun rememberChangelogSeen(): ChangelogSeen {
    val context = LocalContext.current.applicationContext
    // The theme's file, which the backup rules leave out with every other preference.
    return remember(context) { changelogSeenIn(context.getSharedPreferences("braindance", Context.MODE_PRIVATE)) }
}

/**
 * The record as [preferences] keep it. A value that is not text, which only a later version or a hand edit can leave,
 * reads as nothing opened: `getString` would throw on it, and the app would not start.
 */
internal fun changelogSeenIn(preferences: SharedPreferences): ChangelogSeen =
    ChangelogSeen(preferences.all[CHANGELOG_SEEN_KEY] as? String) { version ->
        preferences.edit { putString(CHANGELOG_SEEN_KEY, version) }
    }
