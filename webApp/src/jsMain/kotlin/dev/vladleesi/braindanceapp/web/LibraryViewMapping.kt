// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryNotice
import dev.vladleesi.braindanceapp.data.library.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.ReleasePrecision
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.toWebPath
import dev.vladleesi.braindanceapp.ui.library.LibraryAccount
import dev.vladleesi.braindanceapp.ui.library.ListFormProblem
import dev.vladleesi.braindanceapp.ui.library.NewListResult
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection as CoreLibrarySection

// The views of the library screens. Every value is ready to show: counts come as numbers with their formatted text,
// dates are written out, and every closed set is an enum whose names the web app maps to its own strings.

internal fun NewListResult.toView(): NewListView =
    NewListView(id, problem?.toKey(), id?.let { AppPage.LibraryList(it).toWebPath() })

internal fun LibraryNotice.toView(): LibraryNoticeView {
    var status: LibraryStatus? = null
    var name: String? = null
    var listId: String? = null
    var count: Int? = null
    val kind =
        when (val content = content) {
            is LibraryNoticeContent.AddedToStatus -> NoticeKind.AddedToStatus.also { status = content.status }
            is LibraryNoticeContent.MovedToStatus -> NoticeKind.MovedToStatus.also { status = content.status }
            is LibraryNoticeContent.MovedFromWishlist -> NoticeKind.MovedFromWishlist.also { status = content.status }
            LibraryNoticeContent.AddedToWishlist -> NoticeKind.AddedToWishlist
            LibraryNoticeContent.RemovedFromWishlist -> NoticeKind.RemovedFromWishlist
            LibraryNoticeContent.RemovedFromCollection -> NoticeKind.RemovedFromCollection
            is LibraryNoticeContent.AddedToList ->
                NoticeKind.AddedToList.also {
                    name = content.listName
                    listId = content.listId
                }
            is LibraryNoticeContent.RemovedFromList -> NoticeKind.RemovedFromList.also { name = content.listName }
            is LibraryNoticeContent.ListDeleted -> NoticeKind.ListDeleted.also { name = content.listName }
            is LibraryNoticeContent.Failed ->
                when (val failure = content.failure) {
                    LibraryFailure.Network -> NoticeKind.FailedNetwork
                    LibraryFailure.TooManyRequests -> NoticeKind.FailedTooManyRequests
                    LibraryFailure.Unavailable -> NoticeKind.FailedUnavailable
                    LibraryFailure.GameNotAddable -> NoticeKind.FailedGameNotAddable
                    LibraryFailure.ListGone -> NoticeKind.FailedListGone
                    is LibraryFailure.LibraryFull -> NoticeKind.FailedLibraryFull.also { count = failure.games }
                    is LibraryFailure.ListFull ->
                        NoticeKind.FailedListFull.also {
                            count = failure.gamesPerList
                            name = failure.listName
                        }
                    is LibraryFailure.ListItemsFull ->
                        NoticeKind.FailedListItemsFull.also {
                            count =
                                failure.listGamesTotal
                        }
                    is LibraryFailure.ListLimit -> NoticeKind.FailedListLimit.also { count = failure.lists }
                    // Also DatesNotSaved and ChangeNotSaved, which only the phones raise: naming them here would ship
                    // them to the web.
                    else -> NoticeKind.FailedOther
                }
        }
    return LibraryNoticeView(
        id = id,
        kind = kind,
        status = status?.toKey(),
        name = name,
        listPath = listId?.let { AppPage.LibraryList(it).toWebPath() },
        count = count,
        countText = count?.withThousandsSeparators(),
        canUndo = canUndo,
    )
}

internal fun LibraryStatus.toKey(): LibraryStatusKey = LibraryStatusKey.valueOf(name)

internal fun LibraryStatusKey.toStatus(): LibraryStatus = LibraryStatus.valueOf(name)

internal fun LibrarySort.toKey(): LibrarySortKey = LibrarySortKey.valueOf(name)

internal fun LibrarySortKey.toSort(): LibrarySort = LibrarySort.valueOf(name)

internal fun LibraryAccount.toKind(): LibraryAccountKind = LibraryAccountKind.valueOf(name)

internal fun ListFormProblem.toKey(): ListProblemKey = ListProblemKey.valueOf(name)

internal fun GameStanding.toKind(): StandingKind =
    when (this) {
        GameStanding.NotInLibrary -> StandingKind.NotInLibrary
        GameStanding.OnWishlist -> StandingKind.OnWishlist
        is GameStanding.InCollection -> StandingKind.InCollection
    }

internal fun LibraryReadFailure.toErrorKind(): ErrorKind =
    when (this) {
        LibraryReadFailure.Network -> ErrorKind.Network
        LibraryReadFailure.NotFound -> ErrorKind.NotFound
        LibraryReadFailure.TooManyRequests -> ErrorKind.RateLimited
        LibraryReadFailure.Unavailable -> ErrorKind.Server
        LibraryReadFailure.SignedOut, LibraryReadFailure.Unreadable -> ErrorKind.Unknown
    }

internal fun sectionOf(status: LibraryStatus): CoreLibrarySection =
    when (status) {
        LibraryStatus.Playing -> CoreLibrarySection.Playing
        LibraryStatus.Completed -> CoreLibrarySection.Completed
        LibraryStatus.Backlog -> CoreLibrarySection.Backlog
        LibraryStatus.Paused -> CoreLibrarySection.Paused
        LibraryStatus.Dropped -> CoreLibrarySection.Dropped
        LibraryStatus.Wishlist -> CoreLibrarySection.Wishlist
    }

internal fun ReleasePrecision?.toKind(): ReleaseKind =
    when (this) {
        ReleasePrecision.Day -> ReleaseKind.Day
        ReleasePrecision.Month -> ReleaseKind.Month
        ReleasePrecision.Quarter -> ReleaseKind.Quarter
        ReleasePrecision.Year -> ReleaseKind.Year
        null -> ReleaseKind.ToBeAnnounced
    }

/** The game ID as the web app's Int, or null for one that does not fit, which no page of the app opens. */
internal fun Long.toIntOrNullId(): Int? = takeIf { it in 1..Int.MAX_VALUE }?.toInt()

internal const val MAX_COVERS = 4
