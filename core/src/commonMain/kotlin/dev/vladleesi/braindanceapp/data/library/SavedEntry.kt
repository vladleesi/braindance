// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.library

import io.ktor.client.request.get

/** An entry written, and whether the write created it (201) or changed one (200). */
data class SavedEntry(
    val entry: LibraryEntry,
    val created: Boolean,
)
