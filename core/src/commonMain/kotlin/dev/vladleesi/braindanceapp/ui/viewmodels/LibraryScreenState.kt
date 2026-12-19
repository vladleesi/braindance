// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import dev.vladleesi.braindanceapp.data.repository.LibrarySummary
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection

/** What a library page shows. [pager] is null on the lists overview, which shows [summary] alone. */
data class LibraryScreenState(
    val account: LibraryAccount,
    val section: LibrarySection,
    val summary: LibrarySummary?,
    /** The overview could not be read, so counts and lists are missing. */
    val summaryFailed: Boolean,
    val pager: PagerState<LibraryItem>?,
)
