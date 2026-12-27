// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryFailure

/** What dropping a change the server refused as invalid left: the notice to post, and the dates it moved back. */
internal class Discarded(
    val failure: LibraryFailure?,
    val changed: ChangedDates,
)
