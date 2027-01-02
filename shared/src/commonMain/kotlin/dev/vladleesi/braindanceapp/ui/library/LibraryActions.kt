// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import Check
import Heart
import HeartFilled
import Plus
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.Text
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_details_add_to_collection
import dev.vladleesi.braindanceapp.resources.game_details_on_wishlist
import dev.vladleesi.braindanceapp.resources.game_details_wishlist
import dev.vladleesi.braindanceapp.resources.library_hero_add_to_list
import dev.vladleesi.braindanceapp.resources.library_hero_add_to_wishlist
import dev.vladleesi.braindanceapp.resources.library_hero_choose_status
import dev.vladleesi.braindanceapp.resources.library_hero_failed
import dev.vladleesi.braindanceapp.resources.library_hero_in_collection
import dev.vladleesi.braindanceapp.resources.library_hero_sign_in_tail
import dev.vladleesi.braindanceapp.resources.library_hero_signed_out
import dev.vladleesi.braindanceapp.resources.library_sign_in
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.canvas
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.icons.ChevronDown
import dev.vladleesi.braindanceapp.ui.style.icons.Info
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.ui.style.trailMagenta
import dev.vladleesi.braindanceapp.utils.placeholder
import org.jetbrains.compose.resources.stringResource

/** What the hero's library buttons do. Each is a command: the screen decides where it leads. */
internal class GameLibraryCommands(
    val openStatus: () -> Unit,
    val openLists: () -> Unit,
    val toggleWishlist: () -> Unit,
    val signIn: () -> Unit,
    val retry: () -> Unit,
)

private val NoteIconSize = 15.dp
private val TrailRoom = 6.dp

// About as wide as the three pills, so they wrap as the pills will.
private val WaitAddWidth = 222.dp
private val WaitWishlistWidth = 112.dp
private val WaitListWidth = 128.dp

/**
 * Your row in the hero, by [state]. Outside the collection it is "Add to collection", sliced, which opens the
 * picker's statuses, and the wishlist's pill, which toggles in place: an outline heart, or a pink one and "On
 * wishlist". In the collection one strong pill names the status with its icon and the wishlist has none. "Add to list"
 * comes last. While [switching] to another version the game on screen is not the one the state is for, so three
 * placeholders in the pills' sizes stand in with nothing to press. A guest's pills lead to sign-in, with a line under
 * them. Share is in the top bar on every size. [primaryFocus] is the first pill's and [listsFocus] the lists pill's, so
 * the picker can give focus back to the one that opened it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GameLibraryActions(
    state: GameLibraryState,
    switching: Boolean,
    commands: GameLibraryCommands,
    primaryFocus: FocusRequester,
    listsFocus: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val shown = if (switching) GameLibraryState.Unknown else state
    if (shown == GameLibraryState.Unknown) {
        FlowRow(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
            verticalArrangement = Arrangement.spacedBy(Dimens.space2),
        ) {
            WaitingPill(WaitAddWidth, Modifier.padding(end = TrailRoom, bottom = Dimens.micro))
            WaitingPill(WaitWishlistWidth)
            WaitingPill(WaitListWidth)
        }
        return
    }
    if (shown == GameLibraryState.Failed) {
        HeroPill(
            text = stringResource(Res.string.library_hero_failed),
            onClick = commands.retry,
            modifier = modifier,
        )
        return
    }
    val signedOut = shown == GameLibraryState.SignedOut
    val onWishlist = shown == GameLibraryState.OnWishlist
    val addToCollection = stringResource(Res.string.game_details_add_to_collection)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space3 - Dimens.micro)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
            verticalArrangement = Arrangement.spacedBy(Dimens.space2),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            CollectionPill(shown, addToCollection, commands, primaryFocus)
            if (shown !is GameLibraryState.InCollection) {
                val word =
                    if (onWishlist) Res.string.game_details_on_wishlist else Res.string.game_details_wishlist
                // On the wishlist the visible words are the name, and its state says it is on.
                val described = if (onWishlist) null else stringResource(Res.string.library_hero_add_to_wishlist)
                HeroPill(
                    text = stringResource(word),
                    onClick = if (signedOut) commands.signIn else commands.toggleWishlist,
                    icon = if (onWishlist) HeartFilled else Heart,
                    iconTint = if (onWishlist) trailMagenta else null,
                    contentDescription = described,
                    role = if (signedOut) Role.Button else Role.Checkbox,
                    modifier =
                        Modifier.semantics {
                            if (!signedOut) toggleableState = ToggleableState(onWishlist)
                        },
                )
            }
            HeroPill(
                text = stringResource(Res.string.library_hero_add_to_list),
                onClick = if (signedOut) commands.signIn else commands.openLists,
                icon = Plus,
                modifier = Modifier.focusRequester(listsFocus),
            )
        }
        if (signedOut) SignedOutNote(onSignIn = commands.signIn)
    }
}

/** A placeholder in the shape of a pill [width] wide. */
@Composable
private fun WaitingPill(
    width: Dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier.size(width, Dimens.touchMin).placeholder(visible = true, shape = CornerShapes.pill))
}

/**
 * The first pill. In the collection it names the status and opens the picker's statuses. Before that it is the sliced
 * "Add to collection", which opens them too, or leads a guest to sign-in.
 */
@Composable
private fun CollectionPill(
    state: GameLibraryState,
    addToCollection: String,
    commands: GameLibraryCommands,
    primaryFocus: FocusRequester,
) {
    if (state is GameLibraryState.InCollection) {
        val statusName = state.status?.label()
        HeroPill(
            text = statusName ?: addToCollection,
            onClick = commands.openStatus,
            icon = state.status?.icon() ?: Check,
            strong = true,
            chevron = true,
            contentDescription = statusName?.let { stringResource(Res.string.library_hero_in_collection, it) },
            modifier = Modifier.focusRequester(primaryFocus),
        )
    } else {
        val signedOut = state == GameLibraryState.SignedOut
        PrimaryButton(
            text = addToCollection,
            onClick = if (signedOut) commands.signIn else commands.openStatus,
            leadingIcon = Plus,
            trailingIcon = ChevronDown,
            contentDescription = if (signedOut) null else stringResource(Res.string.library_hero_choose_status),
            minHeight = Dimens.touchMin,
            contentPadding = PaddingValues(start = Dimens.space3 + Dimens.micro, end = Dimens.space3 + Dimens.micro),
            // The trail hangs past the pill, so the next one keeps its 8 dp from it.
            modifier = Modifier.padding(end = TrailRoom, bottom = Dimens.micro).focusRequester(primaryFocus),
        )
    }
}

/** "Signed out. Sign in to save it.", with Sign in a link. */
@Composable
private fun SignedOutNote(onSignIn: () -> Unit) {
    val linkColor = foreground
    val link =
        remember(linkColor) {
            val style =
                SpanStyle(color = linkColor, fontWeight = FontWeight.Medium, textDecoration = TextDecoration.Underline)
            TextLinkStyles(style = style, hoveredStyle = style, focusedStyle = style)
        }
    val lead = stringResource(Res.string.library_hero_signed_out)
    val action = stringResource(Res.string.library_sign_in)
    val tail = stringResource(Res.string.library_hero_sign_in_tail)
    val text =
        remember(lead, action, tail) {
            buildAnnotatedString {
                append("$lead ")
                withLink(LinkAnnotation.Clickable(tag = "sign-in", styles = link) { onSignIn() }) { append(action) }
                append(" $tail")
            }
        }
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space2 - Dimens.micro), verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = Info,
            contentDescription = null,
            tint = textMuted,
            modifier = Modifier.padding(top = Dimens.micro).size(NoteIconSize),
        )
        Text(text = text, style = productType.caption.copy(fontSize = 13.sp), color = textMuted)
    }
}

private val NoCommands = GameLibraryCommands({}, {}, {}, {}, {})

@Preview
@Composable
internal fun GameLibraryActionsPreview() {
    BraindanceTheme {
        Column(
            modifier = Modifier.background(canvas).padding(Dimens.space4),
            verticalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            val focus = remember { FocusRequester() }
            val other = remember { FocusRequester() }
            GameLibraryActions(GameLibraryState.NotInLibrary, false, NoCommands, focus, other)
            GameLibraryActions(GameLibraryState.OnWishlist, false, NoCommands, focus, other)
            GameLibraryActions(GameLibraryState.InCollection(LibraryStatus.Playing), false, NoCommands, focus, other)
            GameLibraryActions(GameLibraryState.SignedOut, false, NoCommands, focus, other)
            GameLibraryActions(GameLibraryState.Unknown, false, NoCommands, focus, other)
            GameLibraryActions(GameLibraryState.Failed, false, NoCommands, focus, other)
        }
    }
}
