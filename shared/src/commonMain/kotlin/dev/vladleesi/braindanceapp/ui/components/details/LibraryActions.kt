// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.details

import Check
import Heart
import HeartFilled
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_details_add_to_collection
import dev.vladleesi.braindanceapp.resources.game_details_collection_toast
import dev.vladleesi.braindanceapp.resources.game_details_collections_coming_soon
import dev.vladleesi.braindanceapp.resources.game_details_in_collection
import dev.vladleesi.braindanceapp.resources.game_details_on_wishlist
import dev.vladleesi.braindanceapp.resources.game_details_wishlist
import dev.vladleesi.braindanceapp.resources.game_details_wishlist_toast
import dev.vladleesi.braindanceapp.ui.components.ButtonPalette
import dev.vladleesi.braindanceapp.ui.components.ComingSoonNote
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.TonalIconButton
import dev.vladleesi.braindanceapp.ui.components.TonalLabelButton
import dev.vladleesi.braindanceapp.ui.components.rememberComingSoonAction
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.hero
import org.jetbrains.compose.resources.stringResource

/**
 * Where a game sits in the user's library. A game is in the collection or on the wishlist, never both, so the two
 * actions cannot contradict each other.
 */
enum class LibraryStatus {
    None,
    Collection,
    Wishlist,
}

/** The two library actions of the game details hero. */
enum class LibraryAction {
    Collection,
    Wishlist,
}

/**
 * The status a press of [action] leads to. Pressing the active action removes the game again. Adding a wishlisted
 * game to the collection takes it off the wishlist; a game in the collection cannot be wishlisted, so the wishlist
 * press leaves it there.
 */
fun LibraryStatus.after(action: LibraryAction): LibraryStatus =
    when (action) {
        LibraryAction.Collection ->
            if (this ==
                LibraryStatus.Collection
            ) {
                LibraryStatus.None
            } else {
                LibraryStatus.Collection
            }
        LibraryAction.Wishlist ->
            when (this) {
                LibraryStatus.None -> LibraryStatus.Wishlist
                LibraryStatus.Wishlist -> LibraryStatus.None
                LibraryStatus.Collection -> LibraryStatus.Collection
            }
    }

/** What the library actions show; the screen that owns the user's library provides it. */
sealed interface LibraryActionsState {
    /** Accounts and collections do not exist yet: both actions are shown disabled and marked "Coming soon". */
    data object Unavailable : LibraryActionsState

    /**
     * The game's [status]. While [saving] is set, that action's change is underway: [status] already shows the
     * result, so the press has immediate feedback, and both actions wait until the change completes.
     */
    data class Ready(
        val status: LibraryStatus,
        val saving: LibraryAction? = null,
    ) : LibraryActionsState
}

/**
 * The hero's library actions: the main action, Add to collection, and the wishlist beside it. While accounts and
 * collections do not exist ([LibraryActionsState.Unavailable]) both stay enabled: pressing one shows a short message,
 * and one muted line under them says why. They are never disabled, since a greyed-out control reads as broken.
 *
 * With [fillWidth], for phones, the main action takes the row's free width and the wishlist is a round icon button;
 * otherwise both keep their natural width and the wishlist is labelled. [onStatusChange] receives the status the user
 * chose. The actions are for the Ink hero, so they use its colors in both themes.
 */
@Composable
fun LibraryActions(
    state: LibraryActionsState,
    fillWidth: Boolean,
    onStatusChange: (LibraryStatus) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ready = state as? LibraryActionsState.Ready
    val status = ready?.status ?: LibraryStatus.None
    val comingSoon = ready == null
    val collectionToast = rememberComingSoonAction(stringResource(Res.string.game_details_collection_toast))
    val wishlistToast = rememberComingSoonAction(stringResource(Res.string.game_details_wishlist_toast))
    val inCollection = status == LibraryStatus.Collection
    val onWishlist = status == LibraryStatus.Wishlist
    val collectionLabel =
        stringResource(
            if (inCollection) Res.string.game_details_in_collection else Res.string.game_details_add_to_collection,
        )
    val wishlistLabel =
        stringResource(if (onWishlist) Res.string.game_details_on_wishlist else Res.string.game_details_wishlist)
    val collectionState = ready.actionState(LibraryAction.Collection)
    val wishlistState = ready.actionState(LibraryAction.Wishlist)
    val onCollectionClick = {
        if (comingSoon) collectionToast() else onStatusChange(status.after(LibraryAction.Collection))
    }
    val onWishlistClick = {
        if (comingSoon) wishlistToast() else onStatusChange(status.after(LibraryAction.Wishlist))
    }
    Column(
        modifier = modifier,
        // The note sits 10 dp under the buttons on desktop and 8 dp on phones.
        verticalArrangement = Arrangement.spacedBy(if (fillWidth) Dimens.space2 else Dimens.space2 + Dimens.micro),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PrimaryButton(
                text = collectionLabel,
                onClick = onCollectionClick,
                palette = ButtonPalette.OnDarkBackground,
                enabled = collectionState != ActionState.Disabled,
                loading = collectionState == ActionState.Saving,
                leadingIcon = if (inCollection) Check else null,
                modifier = if (fillWidth) Modifier.weight(1f) else Modifier,
            )
            if (fillWidth) {
                TonalIconButton(
                    icon = if (onWishlist) HeartFilled else Heart,
                    contentDescription = wishlistLabel,
                    onClick = onWishlistClick,
                    enabled = wishlistState != ActionState.Disabled,
                    shape = CircleShape,
                    palette = ButtonPalette.OnDarkBackground,
                    modifier = Modifier.size(Dimens.controlXl),
                )
            } else {
                TonalLabelButton(
                    text = wishlistLabel,
                    icon = if (onWishlist) HeartFilled else Heart,
                    onClick = onWishlistClick,
                    enabled = wishlistState != ActionState.Disabled,
                    palette = ButtonPalette.OnDarkBackground,
                )
            }
        }
        if (comingSoon) {
            ComingSoonNote(
                text = stringResource(Res.string.game_details_collections_coming_soon),
                onHero = true,
                modifier = if (fillWidth) Modifier.align(Alignment.CenterHorizontally) else Modifier,
            )
        }
    }
}

/** Whether one action can be pressed now, is saving, or waits. */
private enum class ActionState {
    Enabled,
    Saving,
    Disabled,
}

/**
 * [action]'s state: enabled while accounts are unavailable (a null state), so the press explains itself; disabled
 * while the other action saves; and the wishlist is disabled for a game in the collection, which cannot be wishlisted.
 */
private fun LibraryActionsState.Ready?.actionState(action: LibraryAction): ActionState =
    when {
        this == null -> ActionState.Enabled
        saving == action -> ActionState.Saving
        saving != null -> ActionState.Disabled
        action == LibraryAction.Wishlist && status == LibraryStatus.Collection -> ActionState.Disabled
        else -> ActionState.Enabled
    }

@Preview
@Composable
internal fun LibraryActionsPreview() {
    BraindanceTheme {
        Column(
            modifier = Modifier.padding(Dimens.space4).background(hero),
            verticalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            LibraryActions(state = LibraryActionsState.Unavailable, fillWidth = false, onStatusChange = {})
            LibraryActions(
                state = LibraryActionsState.Ready(LibraryStatus.Wishlist),
                fillWidth = true,
                onStatusChange = {},
            )
        }
    }
}
