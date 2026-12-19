// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.library

import Check
import Heart
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.label
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_card_to_be_announced
import dev.vladleesi.braindanceapp.resources.library_card_unavailable_body
import dev.vladleesi.braindanceapp.ui.style.icons.Clock
import dev.vladleesi.braindanceapp.ui.style.icons.Dropped
import dev.vladleesi.braindanceapp.ui.style.icons.Pause
import dev.vladleesi.braindanceapp.ui.style.icons.Play
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryItem
import org.jetbrains.compose.resources.stringResource

/**
 * The words that open a row's second line, before when the game was added, and the small icon in front of them. The
 * line wraps only between this and the date, so neither is cut in the middle.
 */
internal class LibraryRowLead(
    val text: String?,
    val icon: ImageVector?,
)

private fun LibraryStatus.icon(): ImageVector =
    when (this) {
        LibraryStatus.Playing -> Play
        LibraryStatus.Completed -> Check
        LibraryStatus.Backlog -> Clock
        LibraryStatus.Paused -> Pause
        LibraryStatus.Dropped -> Dropped
        LibraryStatus.Wishlist -> Heart
    }

/**
 * What a row says before the date. A wishlist row starts with when the game comes out. The status follows, with its
 * icon. A list page also says where a game stands outside the collection, which no other page needs to say. A game
 * IGDB no longer lists says so instead.
 */
@Composable
internal fun LibraryItem.rowLead(
    showRelease: Boolean,
    onList: Boolean,
): LibraryRowLead {
    if (facts == null) return LibraryRowLead(stringResource(Res.string.library_card_unavailable_body), icon = null)
    val release =
        if (showRelease) facts?.release?.label() ?: stringResource(Res.string.library_card_to_be_announced) else null
    val where = standing
    val status = (where as? GameStanding.InCollection)?.status
    val standingText =
        when {
            status != null -> status.label()
            onList -> where.label()
            else -> null
        }
    val showsWishlistHeart = onList && where == GameStanding.OnWishlist
    val icon =
        when {
            status != null -> status.icon()
            showsWishlistHeart -> Heart
            else -> null
        }
    return LibraryRowLead(listOfNotNull(release, standingText).joinToString(" · ").ifEmpty { null }, icon)
}
