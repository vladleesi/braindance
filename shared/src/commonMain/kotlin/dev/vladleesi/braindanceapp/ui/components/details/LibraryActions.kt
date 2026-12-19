// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.details

import Check
import Heart
import HeartFilled
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.tooling.preview.Preview
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_details_add_to_collection
import dev.vladleesi.braindanceapp.resources.game_details_on_wishlist
import dev.vladleesi.braindanceapp.resources.game_details_wishlist
import dev.vladleesi.braindanceapp.resources.library_hero_add_to_wishlist
import dev.vladleesi.braindanceapp.resources.library_hero_failed
import dev.vladleesi.braindanceapp.resources.library_hero_status_change
import dev.vladleesi.braindanceapp.ui.components.ButtonPalette
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.components.TonalIconButton
import dev.vladleesi.braindanceapp.ui.components.TonalLabelButton
import dev.vladleesi.braindanceapp.ui.components.library.label
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.viewmodels.GameLibraryState
import org.jetbrains.compose.resources.stringResource

/** What the hero's library buttons do. Each is a command: the screen decides where it leads. */
internal class GameLibraryCommands(
    val openPicker: () -> Unit,
    val toggleWishlist: () -> Unit,
    val signIn: () -> Unit,
    val retry: () -> Unit,
)

/**
 * The hero's library buttons for the game shown now, by [state]. While [switching] to another version the game on
 * screen is not the one the state is for, so they are a placeholder of the same height with nothing to press. A game
 * not in the collection offers Add to collection, which opens the picker, and the wishlist beside it, a toggle. A game
 * in the collection shows its status in place of both, and opens the picker. A guest's buttons lead to sign-in.
 * [primaryFocus] is the main button's, so the picker can give focus back to it whichever of the two it is.
 *
 * With [fillWidth], for phones, the main button takes the row's free width and the wishlist is a round icon button;
 * otherwise both keep their natural width. The buttons are for the Ink hero, so they use its colors in both themes.
 */
@Composable
internal fun GameLibraryActions(
    state: GameLibraryState,
    switching: Boolean,
    fillWidth: Boolean,
    commands: GameLibraryCommands,
    primaryFocus: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val shown = if (switching) GameLibraryState.Unknown else state
    when (shown) {
        GameLibraryState.Unknown -> Box(modifier.heightIn(min = Dimens.controlXl).fillMaxWidth())
        GameLibraryState.Failed ->
            TonalButton(
                onClick = commands.retry,
                palette = ButtonPalette.OnDarkBackground,
                modifier = modifier.fillMaxWidth(),
            ) {
                Text(text = stringResource(Res.string.library_hero_failed), style = productType.label)
            }
        GameLibraryState.SignedOut ->
            ActionRow(
                modifier = modifier,
                fillWidth = fillWidth,
                primary = {
                    PrimaryButton(
                        text = stringResource(Res.string.game_details_add_to_collection),
                        onClick = commands.signIn,
                        palette = ButtonPalette.OnDarkBackground,
                        modifier = it.focusRequester(primaryFocus),
                    )
                },
                wishlist = {
                    WishlistButton(
                        on = false,
                        toggles = false,
                        fillWidth = fillWidth,
                        onClick = commands.signIn,
                    )
                },
            )
        GameLibraryState.NotInLibrary, GameLibraryState.OnWishlist ->
            ActionRow(
                modifier = modifier,
                fillWidth = fillWidth,
                primary = {
                    PrimaryButton(
                        text = stringResource(Res.string.game_details_add_to_collection),
                        onClick = commands.openPicker,
                        palette = ButtonPalette.OnDarkBackground,
                        modifier = it.focusRequester(primaryFocus),
                    )
                },
                wishlist = {
                    WishlistButton(
                        on = shown == GameLibraryState.OnWishlist,
                        toggles = true,
                        fillWidth = fillWidth,
                        onClick = commands.toggleWishlist,
                    )
                },
            )
        is GameLibraryState.InCollection -> {
            val status = shown.status
            val text = status?.label() ?: stringResource(Res.string.game_details_add_to_collection)
            val described = status?.let { stringResource(Res.string.library_hero_status_change, it.label()) } ?: text
            ActionRow(
                modifier = modifier,
                fillWidth = fillWidth,
                primary = {
                    PrimaryButton(
                        text = text,
                        onClick = commands.openPicker,
                        leadingIcon = Check,
                        palette = ButtonPalette.OnDarkBackground,
                        // A label in front of the visible "Playing" read it twice, so the label stands for the
                        // text. With no status the text is the label already.
                        contentDescription = described.takeIf { status != null },
                        modifier = it.focusRequester(primaryFocus),
                    )
                },
                wishlist = null,
            )
        }
    }
}

@Composable
private fun ActionRow(
    modifier: Modifier,
    fillWidth: Boolean,
    primary: @Composable (Modifier) -> Unit,
    wishlist: (@Composable () -> Unit)?,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        primary(if (fillWidth) Modifier.weight(1f) else Modifier)
        wishlist?.invoke()
    }
}

/**
 * The wishlist button: a round heart on phones and a labelled button on wide windows. For a signed-in player it is a
 * toggle, pressed while the game is on the wishlist. For a guest it is a button that leads to sign-in.
 */
@Composable
private fun WishlistButton(
    on: Boolean,
    toggles: Boolean,
    fillWidth: Boolean,
    onClick: () -> Unit,
) {
    val label = stringResource(if (on) Res.string.game_details_on_wishlist else Res.string.game_details_wishlist)
    val described = if (on) label else stringResource(Res.string.library_hero_add_to_wishlist)
    val semantics =
        Modifier.semantics {
            if (toggles) {
                role = Role.Checkbox
                toggleableState = ToggleableState(on)
            }
        }
    if (fillWidth) {
        TonalIconButton(
            icon = if (on) HeartFilled else Heart,
            contentDescription = described,
            onClick = onClick,
            shape = CircleShape,
            palette = ButtonPalette.OnDarkBackground,
            modifier = semantics.size(Dimens.controlXl),
        )
    } else {
        TonalLabelButton(
            text = label,
            icon = if (on) HeartFilled else Heart,
            onClick = onClick,
            palette = ButtonPalette.OnDarkBackground,
            modifier = semantics,
        )
    }
}

private val NoCommands = GameLibraryCommands({}, {}, {}, {})

@Preview
@Composable
internal fun GameLibraryActionsPreview() {
    BraindanceTheme {
        Column(
            modifier = Modifier.background(hero).padding(Dimens.space4),
            verticalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            val focus = remember { FocusRequester() }
            GameLibraryActions(GameLibraryState.NotInLibrary, false, fillWidth = false, NoCommands, focus)
            GameLibraryActions(GameLibraryState.OnWishlist, false, fillWidth = true, NoCommands, focus)
            GameLibraryActions(
                GameLibraryState.InCollection(LibraryStatus.Playing),
                false,
                fillWidth = true,
                NoCommands,
                focus,
            )
            GameLibraryActions(GameLibraryState.Failed, false, fillWidth = true, NoCommands, focus)
        }
    }
}
