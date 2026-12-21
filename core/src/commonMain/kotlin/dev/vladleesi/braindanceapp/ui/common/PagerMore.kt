// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.common

import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure

/** Whether more of the page's games follow the loaded ones. */
sealed interface PagerMore {
    data object None : PagerMore

    data object Available : PagerMore

    data object Loading : PagerMore

    data class Failed(
        val failure: LibraryReadFailure,
    ) : PagerMore
}
