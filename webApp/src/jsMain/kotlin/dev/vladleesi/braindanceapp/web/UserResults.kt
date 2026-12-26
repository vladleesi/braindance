// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.profile.ProfileGame
import dev.vladleesi.braindanceapp.data.profile.ProfileList
import dev.vladleesi.braindanceapp.ui.common.PagerMore
import dev.vladleesi.braindanceapp.ui.common.PagerPhase
import dev.vladleesi.braindanceapp.ui.common.PagerState
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import kotlin.js.JsExport

/** The loaded games of a profile's Games or Wishlist tab or of one of its lists, with the sort that produced them. */
@JsExport
class UserResults internal constructor(
    state: PagerState<ProfileGame>,
) {
    val phase: LoadStatus = state.phase.toLoadStatus(state.items.isEmpty())
    val error: ErrorKind? = (state.phase as? PagerPhase.Failed)?.failure?.toErrorKind()
    val cards: Array<UserCard> = state.items.map(::UserCard).toTypedArray()
    val total: Int = state.total
    val totalText: String = state.total.withThousandsSeparators()
    val loadedCountText: String = state.items.size.withThousandsSeparators()
    val more: MoreKind = state.more.toKind()
    val moreError: ErrorKind? = (state.more as? PagerMore.Failed)?.failure?.toErrorKind()

    /** A new sort or chip is loading behind the cards that show. */
    val reloading: Boolean = state.reloading

    /** A reload behind the page failed, and the page kept what it showed. */
    val reloadFailed: Boolean = state.reloadFailed
    val sort: LibrarySortKey = state.sort.toKey()
}

/** The loaded lists of a profile's Lists tab. */
@JsExport
class UserListResults internal constructor(
    handle: String,
    state: PagerState<ProfileList>,
) {
    val phase: LoadStatus = state.phase.toLoadStatus(state.items.isEmpty())
    val error: ErrorKind? = (state.phase as? PagerPhase.Failed)?.failure?.toErrorKind()
    val cards: Array<UserListCard> = state.items.map { UserListCard(handle, it) }.toTypedArray()
    val total: Int = state.total
    val totalText: String = state.total.withThousandsSeparators()
    val loadedCountText: String = state.items.size.withThousandsSeparators()
    val more: MoreKind = state.more.toKind()
    val moreError: ErrorKind? = (state.more as? PagerMore.Failed)?.failure?.toErrorKind()
}

private fun PagerPhase.toLoadStatus(empty: Boolean): LoadStatus =
    when (this) {
        PagerPhase.Loading -> LoadStatus.Loading
        is PagerPhase.Failed -> LoadStatus.Failed
        PagerPhase.Ready -> if (empty) LoadStatus.Empty else LoadStatus.Ready
    }

private fun PagerMore.toKind(): MoreKind =
    when (this) {
        PagerMore.None -> MoreKind.None
        PagerMore.Available -> MoreKind.Available
        PagerMore.Loading -> MoreKind.Loading
        is PagerMore.Failed -> MoreKind.Failed
    }
