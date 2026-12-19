// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

import dev.vladleesi.braindanceapp.data.library.LibraryStatus

/** What a notice says. Screens turn it into words. */
sealed interface LibraryNoticeContent {
    data class AddedToStatus(
        val status: LibraryStatus,
    ) : LibraryNoticeContent

    data class MovedToStatus(
        val status: LibraryStatus,
    ) : LibraryNoticeContent

    data class MovedFromWishlist(
        val status: LibraryStatus,
    ) : LibraryNoticeContent

    data object AddedToWishlist : LibraryNoticeContent

    data object RemovedFromWishlist : LibraryNoticeContent

    data object RemovedFromCollection : LibraryNoticeContent

    data class AddedToList(
        val listId: String,
        val listName: String,
    ) : LibraryNoticeContent

    data class RemovedFromList(
        val listName: String,
    ) : LibraryNoticeContent

    data class ListDeleted(
        val listName: String,
    ) : LibraryNoticeContent

    data class Failed(
        val failure: LibraryFailure,
    ) : LibraryNoticeContent
}
