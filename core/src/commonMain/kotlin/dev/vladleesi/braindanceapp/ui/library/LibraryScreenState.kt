// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.LibrarySummary
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.ui.common.PagerState

/** What a library page shows. [pager] is null on the lists overview, which shows [summary] alone. */
data class LibraryScreenState(
    val account: LibraryAccount,
    val section: LibrarySection,
    val summary: LibrarySummary?,
    /** The overview could not be read, so counts and lists are missing. */
    val summaryFailed: Boolean,
    val pager: PagerState<LibraryItem>?,
)
