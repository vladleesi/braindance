// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** The latest thing the library did or failed to do. [canUndo] is true while it can still be taken back. */
data class LibraryNotice(
    val id: Int,
    val content: LibraryNoticeContent,
    val canUndo: Boolean,
)
