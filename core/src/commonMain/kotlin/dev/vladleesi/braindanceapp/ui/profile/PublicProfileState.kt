// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.profile.OwnProfile
import dev.vladleesi.braindanceapp.data.profile.ProfileGame
import dev.vladleesi.braindanceapp.data.profile.ProfileList
import dev.vladleesi.braindanceapp.data.profile.ProfileOverview
import dev.vladleesi.braindanceapp.navigation.routes.UserSection
import dev.vladleesi.braindanceapp.ui.common.PagerState

/** What a public profile page shows. */
sealed interface PublicProfileState {
    /** The first read is on its way: the page shows placeholders the size of its content. */
    data object Loading : PublicProfileState

    /**
     * The page is not available. It is the one answer for a profile that does not exist and one that is private, so a
     * visitor cannot tell them apart.
     */
    data object NotAvailable : PublicProfileState

    /** The player's own profile while it is off: its header from their settings, and a notice. */
    data class OwnPrivate(
        val profile: OwnProfile,
    ) : PublicProfileState

    /** The first read failed: Try again reads it again. */
    data class Failed(
        val failure: LibraryReadFailure,
    ) : PublicProfileState

    /**
     * The profile. [isOwn] is true when the signed-in player is looking at their own, which adds Edit profile and the
     * Public tag. [tab] is the one that shows. [games] holds the Games tab or the open list's games, [wishlist] the
     * Wishlist tab, and [lists] the Lists tab. A tab that has not shown yet is loading. [list] is the open list's own
     * part.
     */
    data class Ready(
        val overview: ProfileOverview,
        val isOwn: Boolean,
        val tab: UserSection,
        /** The Games tab's chip, or null for every status. */
        val status: LibraryStatus?,
        val games: PagerState<ProfileGame>,
        val wishlist: PagerState<ProfileGame>,
        val lists: PagerState<ProfileList>,
        val list: OpenList,
    ) : PublicProfileState
}

/** The list a page has open, if any. */
sealed interface OpenList {
    /** No list is open. */
    data object None : OpenList

    /** The list's first page has not answered. */
    data object Loading : OpenList

    /** The list is private, deleted, or never was: the one answer for all three. */
    data object NotAvailable : OpenList

    data class Shown(
        val list: ProfileList,
    ) : OpenList
}
