// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.library

import Library
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_banner_offline
import dev.vladleesi.braindanceapp.resources.library_banner_pending
import dev.vladleesi.braindanceapp.resources.library_banner_stale
import dev.vladleesi.braindanceapp.resources.library_discover
import dev.vladleesi.braindanceapp.resources.library_empty_body
import dev.vladleesi.braindanceapp.resources.library_empty_title
import dev.vladleesi.braindanceapp.resources.library_failed
import dev.vladleesi.braindanceapp.resources.library_guest_body
import dev.vladleesi.braindanceapp.resources.library_guest_title
import dev.vladleesi.braindanceapp.resources.library_sign_in
import dev.vladleesi.braindanceapp.resources.library_try_again
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.icons.AlertCircle
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val PREVIEW_PENDING = 3
private val IconTileSize = 56.dp
private val IconSize = 28.dp
private val BannerIconSize = 20.dp

/**
 * A block that fills a Library page's place, centred both ways: an icon tile, the optional [title] as a heading, the
 * [body], and the [actions] under it, each as wide as the block. The page's empty, guest, failure and not-found states
 * all use it. It has no card around it, as the design has none on a phone. In a grid that says how much room is left
 * ([LocalLibraryFreeHeight]) the block stands in the middle of that room, and when the room is shorter than the block,
 * as at a large text size, it is as tall as it needs and the page scrolls.
 */
@Composable
internal fun LibraryMessageBlock(
    body: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    actions: @Composable ColumnScope.() -> Unit = {},
) {
    val freeHeight = LocalLibraryFreeHeight.current
    val known = freeHeight != null && freeHeight != Dp.Unspecified
    // The grid that holds the block already insets it to the page column, so the block adds no gutter of its own.
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (known) Modifier.heightIn(min = freeHeight) else Modifier)
                // Until the first layout says how much room there is, the block would draw at the top and then move.
                .then(if (freeHeight == Dp.Unspecified) Modifier.alpha(0f) else Modifier),
        contentAlignment = if (known) Alignment.Center else Alignment.TopCenter,
    ) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = Dimens.readableTextWidth)
                    .fillMaxWidth()
                    .padding(top = Dimens.space12, bottom = Dimens.space8),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.space3),
        ) {
            Box(
                modifier = Modifier.size(IconTileSize).background(control, CornerShapes.row),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Library, contentDescription = null, tint = foreground, modifier = Modifier.size(IconSize))
            }
            if (title != null) {
                Text(
                    text = title,
                    style = productType.h3,
                    color = foreground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
            }
            Text(text = body, style = productType.bodySmall, color = textMuted, textAlign = TextAlign.Center)
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = Dimens.space2),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Dimens.space2),
                content = actions,
            )
        }
    }
}

/** What a guest sees: the way to sign in, and the way to find games. */
@Composable
internal fun LibraryGuestBlock(
    onSignIn: () -> Unit,
    onDiscover: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LibraryMessageBlock(
        title = stringResource(Res.string.library_guest_title),
        body = stringResource(Res.string.library_guest_body),
        modifier = modifier,
    ) {
        PrimaryButton(
            text = stringResource(Res.string.library_sign_in),
            onClick = onSignIn,
            modifier = Modifier.fillMaxWidth(),
        )
        TonalButton(onClick = onDiscover, modifier = Modifier.fillMaxWidth()) {
            Text(text = stringResource(Res.string.library_discover), style = productType.label)
        }
    }
}

/** What a player with nothing in the library sees. */
@Composable
internal fun LibraryEverythingEmptyBlock(
    onDiscover: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LibraryMessageBlock(
        title = stringResource(Res.string.library_empty_title),
        body = stringResource(Res.string.library_empty_body),
        modifier = modifier,
    ) {
        PrimaryButton(
            text = stringResource(Res.string.library_discover),
            onClick = onDiscover,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** The first answer could not be read. */
@Composable
internal fun LibraryFailureBlock(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    message: String = stringResource(Res.string.library_failed),
) {
    LibraryMessageBlock(body = message, modifier = modifier) {
        TonalButton(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
            Text(text = stringResource(Res.string.library_try_again), style = productType.label)
        }
    }
}

/** Why the shown page may be out of date. */
internal sealed interface LibraryBannerKind {
    /** The device is offline with [pending] changes waiting. */
    data class Pending(
        val pending: Int,
    ) : LibraryBannerKind

    /** The device is offline and nothing waits. */
    data object LastSynced : LibraryBannerKind

    /** A refresh failed for another reason. */
    data object Stale : LibraryBannerKind
}

/** A quiet line above the content. It is plain text, not an announcement: it is there when the page opens. */
@Composable
internal fun LibraryBanner(
    kind: LibraryBannerKind,
    modifier: Modifier = Modifier,
) {
    val text =
        when (kind) {
            is LibraryBannerKind.Pending ->
                pluralStringResource(
                    Res.plurals.library_banner_pending,
                    kind.pending,
                    kind.pending.withThousandsSeparators(),
                )
            LibraryBannerKind.LastSynced -> stringResource(Res.string.library_banner_offline)
            LibraryBannerKind.Stale -> stringResource(Res.string.library_banner_stale)
        }
    Row(
        modifier = modifier.fillMaxWidth().background(control, CornerShapes.row).padding(Dimens.space3),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = AlertCircle,
            contentDescription = null,
            tint = textMuted,
            modifier = Modifier.padding(top = Dimens.micro).size(BannerIconSize),
        )
        Text(text = text, style = productType.label, color = foreground)
    }
}

@Preview
@Composable
internal fun LibraryStatesDarkPreview() {
    BraindanceTheme {
        Column(Modifier.padding(Dimens.space4), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
            LibraryGuestBlock(onSignIn = {}, onDiscover = {})
            LibraryBanner(LibraryBannerKind.Pending(PREVIEW_PENDING))
            LibraryBanner(LibraryBannerKind.Stale)
        }
    }
}

@Preview
@Composable
internal fun LibraryStatesLightPreview() {
    BraindanceTheme(darkTheme = false) {
        Column(Modifier.padding(Dimens.space4), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
            LibraryGuestBlock(onSignIn = {}, onDiscover = {})
            LibraryBanner(LibraryBannerKind.LastSynced)
            LibraryFailureBlock(onRetry = {})
        }
    }
}
