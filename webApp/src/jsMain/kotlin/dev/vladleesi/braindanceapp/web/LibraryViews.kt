// SPDX-License-Identifier: MPL-2.0

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryFailure
import dev.vladleesi.braindanceapp.data.repository.LibraryNotice
import dev.vladleesi.braindanceapp.data.repository.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.repository.LibraryReadFailure
import dev.vladleesi.braindanceapp.data.repository.LibrarySort
import dev.vladleesi.braindanceapp.data.repository.LibrarySummary
import dev.vladleesi.braindanceapp.data.repository.ListSummary
import dev.vladleesi.braindanceapp.data.repository.ReleasePrecision
import dev.vladleesi.braindanceapp.data.repository.label
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.toWebPath
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryAccount
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryItem
import dev.vladleesi.braindanceapp.ui.viewmodels.ListFormProblem
import dev.vladleesi.braindanceapp.ui.viewmodels.NewListResult
import dev.vladleesi.braindanceapp.ui.viewmodels.PagerMore
import dev.vladleesi.braindanceapp.ui.viewmodels.PagerPhase
import dev.vladleesi.braindanceapp.ui.viewmodels.PagerState
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import kotlin.js.JsExport
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection as CoreLibrarySection

// The views of the library screens. Every value is ready to show: counts come as numbers with their formatted text,
// dates are written out, and every closed set is an enum whose names the web app maps to its own strings.

/** A status a game can have in the library, in the order the picker lists them. */
@JsExport
enum class LibraryStatusKey {
    Playing,
    Completed,
    Backlog,
    Paused,
    Dropped,
    Wishlist,
}

/** How a shelf or list is ordered. On a list, [Added] is the order games were put on it. */
@JsExport
enum class LibrarySortKey {
    Added,
    Name,
    Release,
}

/**
 * Whether the library can show anything: the session is unknown, it could not be read, nobody is signed in, or someone
 * is.
 */
@JsExport
enum class LibraryAccountKind {
    Unknown,
    Unreadable,
    SignedOut,
    SignedIn,
}

/** Where a game stands, as a card says it. */
@JsExport
enum class StandingKind {
    NotInLibrary,
    OnWishlist,

    /** In the collection. [LibraryCard.status] is the status, or null for one this app does not know. */
    InCollection,
}

/** How a release date reads on a card. */
@JsExport
enum class ReleaseKind {
    Day,
    Month,
    Quarter,
    Year,

    /** No date is known. The web app writes "To be announced". */
    ToBeAnnounced,
}

/** What is wrong with a list's name or description, or why it cannot be saved. */
@JsExport
enum class ListProblemKey {
    Name,
    Description,
    AtLimit,
    NotAvailable,
}

/** The result of making a list: its [id] when it is on its way, otherwise what is [problem]. */
@JsExport
class NewListView internal constructor(
    val id: String?,
    val problem: ListProblemKey?,
    /** The list's address, when it is on its way. */
    val path: String?,
)

internal fun NewListResult.toView(): NewListView =
    NewListView(id, problem?.toKey(), id?.let { AppPage.LibraryList(it).toWebPath() })

/** A game on a library page, as a card that opens its page at [path]. A game IGDB no longer knows has no path. */
@JsExport
class LibraryCard internal constructor(
    item: LibraryItem,
    context: ViewContext,
) {
    val id: Int? = item.gameId.toIntOrNullId()

    /** Null for a game IGDB no longer knows: its card says it is unavailable and offers to remove it. */
    val title: String? = item.facts?.name
    val path: String? = id?.takeIf { item.facts != null }?.let { AppPage.Game(it).toWebPath() }
    val image: ImageSources? = item.facts?.let { facts -> facts.coverUrl?.takeIf { !facts.adult } }?.let(::coverSources)
    val adult: Boolean = item.facts?.adult == true
    val standing: StandingKind = item.standing.toKind()
    val status: LibraryStatusKey? = (item.standing as? GameStanding.InCollection)?.status?.toKey()
    val releaseKind: ReleaseKind =
        item.facts
            ?.release
            ?.precision
            .toKind()
    val releaseText: String? = item.facts?.release?.label()
}

/** A status with how many games have it, as a link to its page. */
@JsExport
class StatusCount internal constructor(
    val status: LibraryStatusKey,
    val count: Int,
    val countText: String,
    val path: String,
)

/** A list as a link to its page, with up to four covers of its first games. */
@JsExport
class ListLink internal constructor(
    list: ListSummary,
) {
    val id: String = list.id
    val name: String = list.name
    val path: String = AppPage.LibraryList(list.id).toWebPath()
    val count: Int = list.gameCount
    val countText: String = list.gameCount.withThousandsSeparators()
    val covers: Array<ImageSources> =
        list.coverUrls
            .mapNotNull(::coverSources)
            .take(MAX_COVERS)
            .toTypedArray()
}

/** What the side column and the overview show: the counts of every part, and the player's lists with their limits. */
@JsExport
class OverviewView internal constructor(
    summary: LibrarySummary,
) {
    val statuses: Array<StatusCount> =
        LibraryStatus.collection
            .map { status ->
                val count = summary.counts[status] ?: 0
                StatusCount(status.toKey(), count, count.withThousandsSeparators(), sectionOf(status).path)
            }.toTypedArray()
    val collectionCount: Int = summary.collectionTotal
    val collectionCountText: String = summary.collectionTotal.withThousandsSeparators()
    val wishlistCount: Int = summary.wishlistCount
    val wishlistCountText: String = summary.wishlistCount.withThousandsSeparators()
    val lists: Array<ListLink> = summary.lists.map(::ListLink).toTypedArray()

    /** Whether the player may make another list. */
    val canCreateList: Boolean = summary.lists.size < summary.caps.lists
    val maxLists: Int = summary.caps.lists
    val maxGamesPerList: Int = summary.caps.gamesPerList
    val maxGames: Int = summary.caps.games
    val isEmpty: Boolean = summary.collectionTotal == 0 && summary.wishlistCount == 0 && summary.lists.isEmpty()
}

/** The loaded games of a shelf or list, with the search and sort that produced them. */
@JsExport
class LibraryResults internal constructor(
    state: PagerState<LibraryItem>,
    context: ViewContext,
) {
    val phase: LoadStatus =
        when (state.phase) {
            PagerPhase.Loading -> LoadStatus.Loading
            is PagerPhase.Failed -> LoadStatus.Failed
            PagerPhase.Ready -> if (state.items.isEmpty()) LoadStatus.Empty else LoadStatus.Ready
        }
    val error: ErrorKind? = (state.phase as? PagerPhase.Failed)?.failure?.toErrorKind()
    val cards: Array<LibraryCard> = state.items.map { LibraryCard(it, context) }.toTypedArray()
    val total: Int = state.total
    val totalText: String = state.total.withThousandsSeparators()
    val loadedCount: Int = state.items.size
    val loadedCountText: String = state.items.size.withThousandsSeparators()
    val more: MoreKind =
        when (state.more) {
            PagerMore.None -> MoreKind.None
            PagerMore.Available -> MoreKind.Available
            PagerMore.Loading -> MoreKind.Loading
            is PagerMore.Failed -> MoreKind.Failed
        }
    val moreError: ErrorKind? = (state.more as? PagerMore.Failed)?.failure?.toErrorKind()

    /** A new sort or search is loading behind the cards that show. */
    val reloading: Boolean = state.reloading

    /** A reload behind the page failed, and the page kept what it showed. */
    val reloadFailed: Boolean = state.reloadFailed
    val sort: LibrarySortKey = state.sort.toKey()

    /** What the search field holds. */
    val searchText: String = state.searchText

    /** The cleaned search the cards answer, or null when there is none. */
    val query: String? = state.query
}

/** What a list's header shows. */
@JsExport
class ListHeaderView internal constructor(
    val id: String,
    val name: String,
    val description: String?,
    val count: Int,
    val countText: String,
)

/** One game's library buttons. */
@JsExport
enum class GameLibraryKind {
    Unknown,
    SignedOut,
    Failed,
    NotInLibrary,
    OnWishlist,
    InCollection,
}

/** The picker's phase. */
@JsExport
enum class PickerKind {
    Closed,
    Loading,
    Failed,
    Open,
}

/** A list in the picker. */
@JsExport
class PickerListView internal constructor(
    val id: String,
    val name: String,
    val count: Int,
    val countText: String,
    val ticked: Boolean,
)

/** What a notice says, as a closed set. Each kind's words, with the values that fill them, are the web app's. */
@JsExport
enum class NoticeKind {
    AddedToStatus,
    MovedToStatus,
    MovedFromWishlist,
    AddedToWishlist,
    RemovedFromWishlist,
    RemovedFromCollection,
    AddedToList,
    RemovedFromList,
    ListDeleted,
    FailedNetwork,
    FailedTooManyRequests,
    FailedUnavailable,
    FailedGameNotAddable,
    FailedListGone,
    FailedLibraryFull,
    FailedListFull,
    FailedListItemsFull,
    FailedListLimit,
    FailedOther,
}

/**
 * The latest library notice. [status] names the status of the status kinds, [name] the list of the list kinds,
 * [listPath] the list that "View list" opens, and [count] with [countText] the limit a cap notice names, when known.
 */
@JsExport
@Suppress("LongParameterList")
class LibraryNoticeView internal constructor(
    val id: Int,
    val kind: NoticeKind,
    val status: LibraryStatusKey?,
    val name: String?,
    val listPath: String?,
    val count: Int?,
    val countText: String?,
    val canUndo: Boolean,
)

/** The limits the library's text fields keep. Kotlin cleans every value again before it is sent. */
@JsExport
class LibraryFormRules internal constructor() {
    val maxName: Int = LibraryRules.MAX_NAME_LENGTH
    val maxDescription: Int = LibraryRules.MAX_DESCRIPTION_LENGTH
    val maxSearch: Int = LibraryRules.MAX_SEARCH_LENGTH
}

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
                    LibraryFailure.Other -> NoticeKind.FailedOther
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

private fun sectionOf(status: LibraryStatus): CoreLibrarySection =
    when (status) {
        LibraryStatus.Playing -> CoreLibrarySection.Playing
        LibraryStatus.Completed -> CoreLibrarySection.Completed
        LibraryStatus.Backlog -> CoreLibrarySection.Backlog
        LibraryStatus.Paused -> CoreLibrarySection.Paused
        LibraryStatus.Dropped -> CoreLibrarySection.Dropped
        LibraryStatus.Wishlist -> CoreLibrarySection.Wishlist
    }

private fun ReleasePrecision?.toKind(): ReleaseKind =
    when (this) {
        ReleasePrecision.Day -> ReleaseKind.Day
        ReleasePrecision.Month -> ReleaseKind.Month
        ReleasePrecision.Quarter -> ReleaseKind.Quarter
        ReleasePrecision.Year -> ReleaseKind.Year
        null -> ReleaseKind.ToBeAnnounced
    }

/** The game ID as the web app's Int, or null for one that does not fit, which no page of the app opens. */
private fun Long.toIntOrNullId(): Int? = takeIf { it in 1..Int.MAX_VALUE }?.toInt()

private const val MAX_COVERS = 4
