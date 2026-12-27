// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** The key the version whose What's new was opened is kept under in the app's preferences, and in the web app's too. */
internal const val CHANGELOG_SEEN_KEY = "braindance.changelogSeen"

/**
 * The version whose What's new page was last opened on this device, which decides whether What's new in Settings wears
 * the New tag. It is a device setting and not account data, so signing out or in changes nothing about it. A device
 * that never opened it has none, so the tag shows on a first run, and an update that brings a new version brings the
 * tag back.
 */
@Stable
internal class ChangelogSeen(
    initialVersion: String?,
    private val save: (String) -> Unit,
) {
    var version by mutableStateOf(initialVersion)
        private set

    /** Whether [current]'s notes have not been opened yet. */
    fun isNew(current: String): Boolean = version != current

    /** Records that [current]'s notes were opened, once. */
    fun markSeen(current: String) {
        if (version == current) return
        version = current
        save(current)
    }
}

internal val LocalChangelogSeen = staticCompositionLocalOf<ChangelogSeen> { error("No changelog record provided") }

@Composable
internal expect fun rememberChangelogSeen(): ChangelogSeen
