// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

@Stable
internal class ThemeChoice(
    initialMode: ThemeMode,
    private val save: (ThemeMode) -> Unit,
) {
    var mode by mutableStateOf(initialMode)
        private set

    fun choose(mode: ThemeMode) {
        if (mode == this.mode) return
        this.mode = mode
        save(mode)
    }
}

internal val LocalThemeChoice = staticCompositionLocalOf<ThemeChoice> { error("No app theme choice provided") }

@Composable
internal expect fun rememberThemeChoice(): ThemeChoice
