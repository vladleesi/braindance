// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import dev.vladleesi.braindanceapp.data.repository.LibraryReadFailure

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
