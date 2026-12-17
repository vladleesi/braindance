// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.library

import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.vladleesi.braindanceapp.persistence.library.LibrarySync

/**
 * Tells the library's sync when the app comes to the foreground and when it leaves it. [hosts] is the one the app
 * shares, so every window of the process counts in the same place.
 */
@Composable
internal fun LibraryForeground(
    sync: LibrarySync,
    hosts: ForegroundHosts,
) {
    LifecycleStartEffect(sync, hosts) {
        hosts.start(sync)
        onStopOrDispose { hosts.stop(sync) }
    }
}
