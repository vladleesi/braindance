// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.persistence.library.LibrarySync

/**
 * How many hosts of the app are visible, such as the windows of an iPad. The library's sync is told once when the first
 * one comes to the foreground and once when the last one leaves it: a second window starting or stopping changes
 * nothing for it. It is touched only on the main thread.
 */
internal class ForegroundHosts {
    private var started = 0

    fun start(sync: LibrarySync) {
        started += 1
        if (started == 1) sync.foreground()
    }

    fun stop(sync: LibrarySync) {
        if (started == 0) return
        started -= 1
        if (started == 0) sync.background()
    }
}
