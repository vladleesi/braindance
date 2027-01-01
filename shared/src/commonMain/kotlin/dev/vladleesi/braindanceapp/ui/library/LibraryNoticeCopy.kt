// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.Composable
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryNoticeContent
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_notice_added_to_list
import dev.vladleesi.braindanceapp.resources.library_notice_added_to_status
import dev.vladleesi.braindanceapp.resources.library_notice_added_to_wishlist
import dev.vladleesi.braindanceapp.resources.library_notice_change_not_saved
import dev.vladleesi.braindanceapp.resources.library_notice_dates_not_saved
import dev.vladleesi.braindanceapp.resources.library_notice_failed_items_full
import dev.vladleesi.braindanceapp.resources.library_notice_failed_items_full_unknown
import dev.vladleesi.braindanceapp.resources.library_notice_failed_library_full
import dev.vladleesi.braindanceapp.resources.library_notice_failed_library_full_unknown
import dev.vladleesi.braindanceapp.resources.library_notice_failed_list_full
import dev.vladleesi.braindanceapp.resources.library_notice_failed_list_full_unknown
import dev.vladleesi.braindanceapp.resources.library_notice_failed_list_gone
import dev.vladleesi.braindanceapp.resources.library_notice_failed_list_limit
import dev.vladleesi.braindanceapp.resources.library_notice_failed_list_limit_unknown
import dev.vladleesi.braindanceapp.resources.library_notice_failed_network
import dev.vladleesi.braindanceapp.resources.library_notice_failed_not_addable
import dev.vladleesi.braindanceapp.resources.library_notice_failed_other
import dev.vladleesi.braindanceapp.resources.library_notice_failed_too_many
import dev.vladleesi.braindanceapp.resources.library_notice_list_deleted
import dev.vladleesi.braindanceapp.resources.library_notice_moved_from_wishlist
import dev.vladleesi.braindanceapp.resources.library_notice_moved_to_status
import dev.vladleesi.braindanceapp.resources.library_notice_removed_from_collection
import dev.vladleesi.braindanceapp.resources.library_notice_removed_from_list
import dev.vladleesi.braindanceapp.resources.library_notice_removed_from_wishlist
import dev.vladleesi.braindanceapp.resources.library_notice_this_list
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import org.jetbrains.compose.resources.stringResource

/** The words of a notice, as the web app's toast says them. Numbers carry thousands separators. */
@Composable
internal fun LibraryNoticeContent.text(): String =
    when (this) {
        is LibraryNoticeContent.AddedToStatus ->
            stringResource(Res.string.library_notice_added_to_status, status.label())
        is LibraryNoticeContent.MovedToStatus ->
            stringResource(Res.string.library_notice_moved_to_status, status.label())
        is LibraryNoticeContent.MovedFromWishlist ->
            stringResource(Res.string.library_notice_moved_from_wishlist, status.label())
        LibraryNoticeContent.AddedToWishlist -> stringResource(Res.string.library_notice_added_to_wishlist)
        LibraryNoticeContent.RemovedFromWishlist -> stringResource(Res.string.library_notice_removed_from_wishlist)
        LibraryNoticeContent.RemovedFromCollection ->
            stringResource(Res.string.library_notice_removed_from_collection)
        is LibraryNoticeContent.AddedToList -> stringResource(Res.string.library_notice_added_to_list, listName)
        is LibraryNoticeContent.RemovedFromList ->
            stringResource(Res.string.library_notice_removed_from_list, listName)
        is LibraryNoticeContent.ListDeleted -> stringResource(Res.string.library_notice_list_deleted, listName)
        is LibraryNoticeContent.Failed -> failure.text()
    }

@Composable
private fun LibraryFailure.text(): String =
    when (this) {
        LibraryFailure.Network -> stringResource(Res.string.library_notice_failed_network)
        LibraryFailure.TooManyRequests -> stringResource(Res.string.library_notice_failed_too_many)
        LibraryFailure.Unavailable, LibraryFailure.Other -> stringResource(Res.string.library_notice_failed_other)
        LibraryFailure.DatesNotSaved -> stringResource(Res.string.library_notice_dates_not_saved)
        LibraryFailure.ChangeNotSaved -> stringResource(Res.string.library_notice_change_not_saved)
        LibraryFailure.GameNotAddable -> stringResource(Res.string.library_notice_failed_not_addable)
        LibraryFailure.ListGone -> stringResource(Res.string.library_notice_failed_list_gone)
        is LibraryFailure.LibraryFull -> {
            val cap = games
            if (cap == null) {
                stringResource(Res.string.library_notice_failed_library_full_unknown)
            } else {
                stringResource(Res.string.library_notice_failed_library_full, cap.withThousandsSeparators())
            }
        }
        is LibraryFailure.ListFull -> {
            val name = listName ?: stringResource(Res.string.library_notice_this_list)
            val cap = gamesPerList
            if (cap == null) {
                stringResource(Res.string.library_notice_failed_list_full_unknown, name)
            } else {
                stringResource(Res.string.library_notice_failed_list_full, name, cap.withThousandsSeparators())
            }
        }
        is LibraryFailure.ListItemsFull -> {
            val cap = listGamesTotal
            if (cap == null) {
                stringResource(Res.string.library_notice_failed_items_full_unknown)
            } else {
                stringResource(Res.string.library_notice_failed_items_full, cap.withThousandsSeparators())
            }
        }
        is LibraryFailure.ListLimit -> {
            val cap = lists
            if (cap == null) {
                stringResource(Res.string.library_notice_failed_list_limit_unknown)
            } else {
                stringResource(Res.string.library_notice_failed_list_limit, cap.withThousandsSeparators())
            }
        }
    }
