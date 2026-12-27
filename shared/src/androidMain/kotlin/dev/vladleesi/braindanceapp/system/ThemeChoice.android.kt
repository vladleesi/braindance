// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit

@Composable
internal actual fun rememberThemeChoice(): ThemeChoice {
    val context = LocalContext.current.applicationContext
    return remember(context) { themeChoiceIn(context.getSharedPreferences("braindance", Context.MODE_PRIVATE)) }
}

/**
 * The theme as [preferences] keep it. A value that is not text reads as no choice, so the legacy flag or the system's
 * theme decides, as for any other unknown one: `getString` would throw on it, and the app would not start.
 */
internal fun themeChoiceIn(preferences: SharedPreferences): ThemeChoice {
    val legacyLight = preferences.all[LIGHT_THEME_KEY] as? Boolean
    val mode = ThemeMode.restore(preferences.all[THEME_KEY] as? String, legacyLight)
    return ThemeChoice(mode) { choice ->
        preferences.edit { putString(THEME_KEY, choice.storedValue) }
    }
}
