// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.routes.UserSection
import dev.vladleesi.braindanceapp.ui.library.LibraryListState
import kotlin.js.JsExport

/**
 * One of the player's lists. [header] is null until it is known. [notFound] is true for a list that is unknown,
 * deleted, or another account's, which all look the same. [shareUrl] is the list's link once the list is known: its
 * public address when the list and the profile are public, and otherwise a link that opens the list only for its owner.
 */
@JsExport
class LibraryListView internal constructor(
    state: LibraryListState,
    origins: WebOrigins,
) {
    val account: LibraryAccountKind = state.account.toKind()
    val header: ListHeaderView? = state.header?.let(::ListHeaderView)
    val overview: OverviewView? = state.summary?.let(::OverviewView)
    val notFound: Boolean = state.notFound

    /** Grows with every change of account, so a form opened for the account before can be told from a new one. */
    val accountChanges: Int = state.accountChanges
    val shareUrl: String? =
        state.header
            ?.takeUnless { state.notFound }
            ?.let { header ->
                // A public list on a profile that is on is shared by its public address, which anyone can open.
                // The address holds only the first 8 characters of the ID when no other list starts with them.
                val page =
                    state.publicHandle?.let { handle -> AppPage.User(handle, UserSection.Lists, state.linkId) }
                        ?: AppPage.LibraryList(header.id)
                origins.shareUrl(page)
            }
    val results: LibraryResults = LibraryResults(state.pager)
}
