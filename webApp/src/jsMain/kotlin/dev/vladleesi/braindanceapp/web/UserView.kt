// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.profile.ProfileOverview
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.ui.profile.OpenList
import dev.vladleesi.braindanceapp.ui.profile.PublicProfileState
import dev.vladleesi.braindanceapp.utils.formatShortDate
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import kotlin.js.JsExport

/** What a public profile page is doing. */
@JsExport
enum class UserPhase {
    Loading,
    Ready,

    /** One answer for a profile that does not exist and one that is private. */
    NotAvailable,

    /** The player's own profile while it is off. */
    OwnPrivate,
    Failed,
}

/** A status chip on the Games tab: [status] null is "All". It selects, so it is no link. */
@JsExport
class UserStatusChip internal constructor(
    val status: LibraryStatusKey?,
    val count: Int,
    val countText: String,
)

/**
 * Someone's public profile, or one part of it. The header and the tab counts come with every page. [gamesCount] and
 * [wishlistCountText] are null when the owner keeps that part off, and the page leaves out the tab. [shareUrl] is the
 * link to this page. [results] holds the Games tab or the open list, [wishlistResults] and [listResults] the other
 * tabs, so each keeps its own while another shows. A profile that is not available gives no name, so nothing of it can
 * leak.
 */
@JsExport
class UserView internal constructor(
    state: PublicProfileState,
    page: AppPage.User,
    origins: WebOrigins,
) {
    private val ready = state as? PublicProfileState.Ready
    private val overview: ProfileOverview? = ready?.overview
    private val own = (state as? PublicProfileState.OwnPrivate)?.profile

    val phase: UserPhase =
        when (state) {
            PublicProfileState.Loading -> UserPhase.Loading
            PublicProfileState.NotAvailable -> UserPhase.NotAvailable
            is PublicProfileState.OwnPrivate -> UserPhase.OwnPrivate
            is PublicProfileState.Failed -> UserPhase.Failed
            is PublicProfileState.Ready -> UserPhase.Ready
        }
    val error: ErrorKind? = (state as? PublicProfileState.Failed)?.failure?.toErrorKind()

    /** The handle as the profile spells it. Until it is read, the link's. */
    val handle: String = overview?.header?.handle ?: own?.handle ?: page.handle
    val name: String? = overview?.header?.name ?: own?.let { it.displayName ?: it.handle }
    val bio: String? = overview?.header?.bio ?: own?.bio
    val joinedText: String? = overview?.header?.joined
    val isOwn: Boolean = ready?.isOwn == true || own != null
    val gamesCount: Int? = overview?.games?.counts?.total
    val gamesCountText: String? = gamesCount?.withThousandsSeparators()
    val wishlistCountText: String? = overview?.wishlist?.count?.withThousandsSeparators()
    val listsCountText: String? = overview?.listCount?.withThousandsSeparators()
    val playing: Array<UserCard> =
        overview
            ?.games
            ?.playing
            .orEmpty()
            .map(::UserCard)
            .toTypedArray()
    val completed: Array<UserCard> =
        overview
            ?.games
            ?.completed
            .orEmpty()
            .map(::UserCard)
            .toTypedArray()
    val wishlist: Array<UserCard> =
        overview
            ?.wishlist
            ?.games
            .orEmpty()
            .map(::UserCard)
            .toTypedArray()
    val lists: Array<UserListCard> =
        overview
            ?.lists
            .orEmpty()
            .map { UserListCard(handle, it) }
            .toTypedArray()
    val statuses: Array<UserStatusChip> =
        overview?.games?.counts?.let { counts ->
            val byStatus =
                mapOf(
                    LibraryStatus.Playing to counts.playing,
                    LibraryStatus.Completed to counts.completed,
                    LibraryStatus.Backlog to counts.backlog,
                    LibraryStatus.Paused to counts.paused,
                    LibraryStatus.Dropped to counts.dropped,
                )
            arrayOf(UserStatusChip(null, counts.total, counts.total.withThousandsSeparators())) +
                LibraryStatus.collection.map { status ->
                    val count = byStatus.getValue(status)
                    UserStatusChip(status.toKey(), count, count.withThousandsSeparators())
                }
        } ?: emptyArray()
    val status: LibraryStatusKey? = ready?.status?.toKey()
    val results: UserResults? = ready?.let { UserResults(it.games) }
    val wishlistResults: UserResults? = ready?.let { UserResults(it.wishlist) }
    val listResults: UserListResults? = ready?.let { UserListResults(handle, it.lists) }

    /** The open list's header: [listPhase] is None when no list is open. */
    val listPhase: UserListPhase =
        when (ready?.list) {
            null, OpenList.None -> UserListPhase.None
            OpenList.Loading -> UserListPhase.Loading
            OpenList.NotAvailable -> UserListPhase.NotAvailable
            is OpenList.Shown -> UserListPhase.Shown
        }
    private val list = (ready?.list as? OpenList.Shown)?.list
    val listName: String? = list?.name
    val listDescription: String? = list?.description
    val listCount: Int? = list?.gameCount
    val listCountText: String? = listCount?.withThousandsSeparators()
    val listUpdatedText: String? = list?.updatedOn?.formatShortDate()

    /**
     * The link to this page: the profile, a part of it, or the open list. Null when it would not open it again, and for
     * a list until its first page has answered, because the link holds the ID that answer names and never the address
     * as it was typed.
     */
    val shareUrl: String? =
        if (page.listId == null) {
            origins.shareUrl(AppPage.User(handle, ready?.tab ?: page.section))
        } else {
            list?.let { origins.shareUrl(AppPage.User(handle, ready?.tab ?: page.section, it.linkId)) }
        }
}

/** The state of the list a profile page has open. */
@JsExport
enum class UserListPhase {
    None,
    Loading,
    Shown,
    NotAvailable,
}
