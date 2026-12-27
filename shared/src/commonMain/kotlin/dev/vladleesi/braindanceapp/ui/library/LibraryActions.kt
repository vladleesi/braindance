// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import Check
import Heart
import Plus
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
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
import dev.vladleesi.braindanceapp.resources.library_hero_on_wishlist_change
import dev.vladleesi.braindanceapp.resources.library_hero_sign_in_tail
import dev.vladleesi.braindanceapp.resources.library_hero_signed_out
import dev.vladleesi.braindanceapp.resources.library_sign_in
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.heroTextMuted
import dev.vladleesi.braindanceapp.ui.style.icons.Info
import dev.vladleesi.braindanceapp.ui.style.productType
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
private val WaitWidth = 196.dp
private val WaitShortWidth = 108.dp

/**
 * Your row in the hero, by [state]: one white pill that names where the game is for you and opens the picker's
 * statuses, then tonal pills. Before a choice it is "Add to collection" and "Wishlist", and "Add to list" after them.
 * On the wishlist it reads "On wishlist". In the collection it names the status with that status's icon. While
 * [switching] to another version the game on screen is not the one the state is for, so two placeholders in the pills'
 * sizes stand in with nothing to press. A guest's pills lead to sign-in, with a line under them. Share is in the top
 * bar on every size. [primaryFocus] is the white pill's and [listsFocus] the lists pill's, so the picker can give focus
 * back to the one that opened it. The pills use the Ink hero's colors in both themes.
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
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(Dimens.space2)) {
            Box(
                Modifier
                    .width(
                        WaitWidth,
                    ).heightIn(min = Dimens.touchMin)
                    .placeholder(visible = true, shape = CornerShapes.pill),
            )
            Box(
                Modifier
                    .width(
                        WaitShortWidth,
                    ).heightIn(min = Dimens.touchMin)
                    .placeholder(visible = true, shape = CornerShapes.pill),
            )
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
    val picked = shown == GameLibraryState.OnWishlist || shown is GameLibraryState.InCollection
    val addToCollection = stringResource(Res.string.game_details_add_to_collection)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space3 - Dimens.micro)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
            verticalArrangement = Arrangement.spacedBy(Dimens.space2),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            WhitePill(shown, addToCollection, commands, primaryFocus)
            if (!picked) {
                val wishlist = stringResource(Res.string.game_details_wishlist)
                val described = stringResource(Res.string.library_hero_add_to_wishlist)
                HeroPill(
                    text = wishlist,
                    onClick = if (signedOut) commands.signIn else commands.toggleWishlist,
                    icon = Heart,
                    contentDescription = described,
                    role = if (signedOut) Role.Button else Role.Checkbox,
                    modifier =
                        Modifier.semantics {
                            if (!signedOut) toggleableState = ToggleableState.Off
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

/** The white pill: where the game is for you, which opens the picker's statuses, or leads a guest to sign-in. */
@Composable
private fun WhitePill(
    state: GameLibraryState,
    addToCollection: String,
    commands: GameLibraryCommands,
    primaryFocus: FocusRequester,
) {
    when (state) {
        is GameLibraryState.InCollection -> {
            val statusName = state.status?.label()
            HeroPill(
                text = statusName ?: addToCollection,
                onClick = commands.openStatus,
                icon = state.status?.icon() ?: Check,
                white = true,
                chevron = true,
                contentDescription = statusName?.let { stringResource(Res.string.library_hero_in_collection, it) },
                modifier = Modifier.focusRequester(primaryFocus),
            )
        }
        GameLibraryState.OnWishlist ->
            HeroPill(
                text = stringResource(Res.string.game_details_on_wishlist),
                onClick = commands.openStatus,
                icon = Heart,
                white = true,
                chevron = true,
                contentDescription = stringResource(Res.string.library_hero_on_wishlist_change),
                modifier = Modifier.focusRequester(primaryFocus),
            )
        else -> {
            val signedOut = state == GameLibraryState.SignedOut
            HeroPill(
                text = addToCollection,
                onClick = if (signedOut) commands.signIn else commands.openStatus,
                icon = Plus,
                white = true,
                chevron = true,
                contentDescription = if (signedOut) null else stringResource(Res.string.library_hero_choose_status),
                modifier = Modifier.focusRequester(primaryFocus),
            )
        }
    }
}

/** "Signed out. Sign in to save it.", with Sign in a link. */
@Composable
private fun SignedOutNote(onSignIn: () -> Unit) {
    val link =
        remember {
            val style =
                SpanStyle(color = heroText, fontWeight = FontWeight.Medium, textDecoration = TextDecoration.Underline)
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
            tint = heroTextMuted,
            modifier = Modifier.padding(top = Dimens.micro).size(NoteIconSize),
        )
        Text(text = text, style = productType.caption.copy(fontSize = 13.sp), color = heroTextMuted)
    }
}

private val NoCommands = GameLibraryCommands({}, {}, {}, {}, {})

@Preview
@Composable
internal fun GameLibraryActionsPreview() {
    BraindanceTheme {
        Column(
            modifier = Modifier.background(hero).padding(Dimens.space4),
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
