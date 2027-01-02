// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/** Asks the app's toast host to say that a game's log was saved. The library's own notices go first. */
@Stable
internal class LogSavedNotice {
    private var saves by mutableIntStateOf(0)
    private var said by mutableIntStateOf(0)

    val isWaiting: Boolean get() = saves > said

    fun post() {
        saves++
    }

    fun done() {
        said = saves
    }
}

/** Null where no toast host listens, as in a preview. */
internal val LocalLogSavedNotice = compositionLocalOf<LogSavedNotice?> { null }
