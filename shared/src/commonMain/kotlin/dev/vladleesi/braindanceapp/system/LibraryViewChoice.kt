// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Whether the Library shows its games as a grid or as rows, for the whole device. It is a setting and not library
 * data: it is kept apart from the account, so signing out or in changes nothing about it.
 */
@Stable
internal class LibraryViewChoice(
    initialMode: LibraryViewMode,
    private val save: (LibraryViewMode) -> Unit,
) {
    var mode by mutableStateOf(initialMode)
        private set

    fun choose(mode: LibraryViewMode) {
        if (mode == this.mode) return
        this.mode = mode
        save(mode)
    }
}

internal val LocalLibraryViewChoice =
    staticCompositionLocalOf<LibraryViewChoice> { error("No Library view choice provided") }

@Composable
internal expect fun rememberLibraryViewChoice(): LibraryViewChoice
