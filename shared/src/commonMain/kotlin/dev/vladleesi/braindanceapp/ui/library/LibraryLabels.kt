// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.Composable
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_card_not_in_library
import dev.vladleesi.braindanceapp.resources.library_card_on_wishlist
import dev.vladleesi.braindanceapp.resources.library_chip_all
import dev.vladleesi.braindanceapp.resources.library_sort_added
import dev.vladleesi.braindanceapp.resources.library_sort_list_order
import dev.vladleesi.braindanceapp.resources.library_sort_name
import dev.vladleesi.braindanceapp.resources.library_sort_release
import dev.vladleesi.braindanceapp.resources.library_status_backlog
import dev.vladleesi.braindanceapp.resources.library_status_completed
import dev.vladleesi.braindanceapp.resources.library_status_dropped
import dev.vladleesi.braindanceapp.resources.library_status_paused
import dev.vladleesi.braindanceapp.resources.library_status_playing
import dev.vladleesi.braindanceapp.resources.library_status_wishlist
import dev.vladleesi.braindanceapp.resources.library_tab_lists
import dev.vladleesi.braindanceapp.resources.library_tab_wishlist
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The status as the player reads it. */
internal fun LibraryStatus.nameResource(): StringResource =
    when (this) {
        LibraryStatus.Playing -> Res.string.library_status_playing
        LibraryStatus.Completed -> Res.string.library_status_completed
        LibraryStatus.Backlog -> Res.string.library_status_backlog
        LibraryStatus.Paused -> Res.string.library_status_paused
        LibraryStatus.Dropped -> Res.string.library_status_dropped
        LibraryStatus.Wishlist -> Res.string.library_status_wishlist
    }

@Composable
internal fun LibraryStatus.label(): String = stringResource(nameResource())

/** The status behind a section that shows one, such as Playing, or null for the others. */
internal fun LibrarySection.status(): LibraryStatus? =
    when (this) {
        LibrarySection.Playing -> LibraryStatus.Playing
        LibrarySection.Completed -> LibraryStatus.Completed
        LibrarySection.Backlog -> LibraryStatus.Backlog
        LibrarySection.Paused -> LibraryStatus.Paused
        LibrarySection.Dropped -> LibraryStatus.Dropped
        LibrarySection.All, LibrarySection.Wishlist, LibrarySection.Lists -> null
    }

/** The name of a section in a tab, a chip, or a sentence. */
@Composable
internal fun LibrarySection.label(): String =
    when (this) {
        LibrarySection.All -> stringResource(Res.string.library_chip_all)
        LibrarySection.Wishlist -> stringResource(Res.string.library_tab_wishlist)
        LibrarySection.Lists -> stringResource(Res.string.library_tab_lists)
        else -> checkNotNull(status()).label()
    }

/** How a card says where its game stands in a list, where the status alone is not what the section shows. */
@Composable
internal fun GameStanding.label(): String? =
    when (this) {
        GameStanding.NotInLibrary -> stringResource(Res.string.library_card_not_in_library)
        GameStanding.OnWishlist -> stringResource(Res.string.library_card_on_wishlist)
        is GameStanding.InCollection -> status?.label()
    }

/** The sort as the sort button and its menu name it. */
@Composable
internal fun LibrarySort.label(onList: Boolean): String =
    stringResource(
        when {
            this == LibrarySort.Added && onList -> Res.string.library_sort_list_order
            this == LibrarySort.Added -> Res.string.library_sort_added
            this == LibrarySort.Name -> Res.string.library_sort_name
            else -> Res.string.library_sort_release
        },
    )
