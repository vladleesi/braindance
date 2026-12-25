// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.common

import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure

/** What the page of a shelf or a list is doing. */
sealed interface PagerPhase {
    /** The first page is on its way and there is nothing to show yet. */
    data object Loading : PagerPhase

    data object Ready : PagerPhase

    /** The first page could not be read, and there is nothing to show. */
    data class Failed(
        val failure: LibraryReadFailure,
    ) : PagerPhase
}
