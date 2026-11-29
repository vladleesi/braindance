// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.navigation.externalLink
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_details_screen_links
import dev.vladleesi.braindanceapp.resources.game_details_screen_socials
import dev.vladleesi.braindanceapp.resources.game_details_screen_where_to_buy
import dev.vladleesi.braindanceapp.resources.ic_platform_logo_playstation
import dev.vladleesi.braindanceapp.resources.ic_store_logo_steam
import dev.vladleesi.braindanceapp.ui.components.ButtonMinHeight
import dev.vladleesi.braindanceapp.ui.components.ButtonSize
import dev.vladleesi.braindanceapp.ui.components.LinkDivider
import dev.vladleesi.braindanceapp.ui.components.SurfaceCard
import dev.vladleesi.braindanceapp.ui.components.TonalIconButton
import dev.vladleesi.braindanceapp.ui.components.TonalLabelButton
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.icons.BlueskyLogo
import dev.vladleesi.braindanceapp.ui.style.icons.BookOpen
import dev.vladleesi.braindanceapp.ui.style.icons.DiscordLogo
import dev.vladleesi.braindanceapp.ui.style.icons.FacebookLogo
import dev.vladleesi.braindanceapp.ui.style.icons.Globe
import dev.vladleesi.braindanceapp.ui.style.icons.InstagramLogo
import dev.vladleesi.braindanceapp.ui.style.icons.RedditLogo
import dev.vladleesi.braindanceapp.ui.style.icons.TwitchLogo
import dev.vladleesi.braindanceapp.ui.style.icons.XLogo
import dev.vladleesi.braindanceapp.ui.style.icons.YouTubeLogo
import dev.vladleesi.braindanceapp.ui.style.secondaryText
import dev.vladleesi.braindanceapp.ui.viewmodels.GameWebsite
import dev.vladleesi.braindanceapp.ui.viewmodels.GameWebsiteLinks
import dev.vladleesi.braindanceapp.ui.viewmodels.GameWebsiteType
import dev.vladleesi.braindanceapp.utils.StoreTypeModel
import dev.vladleesi.braindanceapp.utils.placeholder
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

private val TileMinWidth = 60.dp

// Labeled compact buttons are shorter than the 48 dp touch target Material keeps around them, and the spare height
// lands between rows. Take it out of their row spacing, so rows are [Dimens.small] apart, like the buttons within a
// row. The tiles fill that height, so they need no such correction.
private val RowGap = (Dimens.small - (ButtonMinHeight - ButtonSize.Compact.minHeight)).coerceAtLeast(0.dp)

/**
 * A game's links on one card: where to buy it, then its websites, then icon-only tiles for its community and social
 * pages. Every link carries an icon. [onOpenLink] receives a link already checked as a safe HTTPS address.
 */
@Composable
internal fun GameLinks(
    stores: List<StoreTypeModel>,
    websiteLinks: GameWebsiteLinks,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: Boolean = false,
) {
    SurfaceCard(modifier.fillMaxWidth().placeholder(visible = placeholder, shape = CornerShapes.large)) {
        Column(Modifier.padding(Dimens.medium)) {
            if (stores.isNotEmpty()) {
                LinkGroup(Res.string.game_details_screen_where_to_buy) {
                    LinkPills {
                        stores.forEach { store ->
                            LinkButton(
                                text = store.name,
                                icon = vectorResource(store.image),
                                url = store.url,
                                onOpenLink = onOpenLink,
                                enabled = !placeholder,
                            )
                        }
                    }
                }
            }
            if (stores.isNotEmpty() && !websiteLinks.isEmpty) {
                Column {
                    Spacer(Modifier.height(Dimens.medium))
                    LinkDivider(inset = 0.dp)
                    Spacer(Modifier.height(Dimens.medium))
                }
            }
            if (!websiteLinks.isEmpty) {
                LinkGroup(Res.string.game_details_screen_links) {
                    if (websiteLinks.websites.isNotEmpty()) {
                        LinkPills {
                            websiteLinks.websites.forEach { website ->
                                LinkButton(
                                    text = stringResource(website.type.label),
                                    icon = website.type.icon,
                                    url = website.url,
                                    onOpenLink = onOpenLink,
                                    enabled = !placeholder,
                                )
                            }
                        }
                    }
                    if (websiteLinks.socials.isNotEmpty()) {
                        Text(
                            text = stringResource(Res.string.game_details_screen_socials),
                            style = MaterialTheme.typography.subtitle2,
                            color = secondaryText,
                            modifier = Modifier.padding(top = Dimens.tiny).semantics { heading() },
                        )
                        LinkTiles { cell ->
                            websiteLinks.socials.forEach { website ->
                                val open = { onOpenLink(website.url) }
                                TonalIconButton(
                                    icon = website.type.icon,
                                    contentDescription = stringResource(website.type.label),
                                    onClick = open,
                                    modifier = if (placeholder) cell else cell.externalLink(open),
                                    enabled = !placeholder,
                                    size = ButtonSize.Compact,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A labeled link that also opens as a real link in the browser, so it can be opened in a new tab. */
@Composable
private fun LinkButton(
    text: String,
    icon: ImageVector,
    url: String,
    onOpenLink: (String) -> Unit,
    enabled: Boolean,
) {
    val open = { onOpenLink(url) }
    TonalLabelButton(
        text = text,
        icon = icon,
        onClick = open,
        modifier = if (enabled) Modifier.externalLink(open) else Modifier,
        enabled = enabled,
        size = ButtonSize.Compact,
    )
}

@Composable
private fun LinkGroup(
    title: StringResource,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.small)) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.h3,
            modifier = Modifier.padding(bottom = Dimens.tiny).semantics { heading() },
        )
        content()
    }
}

/** Labeled links at their natural width, wrapping to the next row when the card is narrow. */
@Composable
private fun LinkPills(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.small),
        verticalArrangement = Arrangement.spacedBy(RowGap),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

/** Equal-width tiles, as many per row as fit at [TileMinWidth]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkTiles(content: @Composable FlowRowScope.(Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val gap = Dimens.small
        val columns = ((maxWidth + gap) / (TileMinWidth + gap)).toInt().coerceAtLeast(1)
        // Round down in pixels so all columns and their gaps fit even at fractional display density.
        val cellWidth = with(density) { ((constraints.maxWidth - gap.roundToPx() * (columns - 1)) / columns).toDp() }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
            itemVerticalAlignment = Alignment.CenterVertically,
            maxItemsInEachRow = columns,
        ) {
            content(Modifier.width(cellWidth).fillMaxRowHeight())
        }
    }
}

private val GameWebsiteType.icon: ImageVector
    get() =
        when (this) {
            GameWebsiteType.Official -> Globe
            GameWebsiteType.FanWiki, GameWebsiteType.Wikipedia -> BookOpen
            GameWebsiteType.Facebook -> FacebookLogo
            GameWebsiteType.X -> XLogo
            GameWebsiteType.Twitch -> TwitchLogo
            GameWebsiteType.Instagram -> InstagramLogo
            GameWebsiteType.YouTube -> YouTubeLogo
            GameWebsiteType.Reddit -> RedditLogo
            GameWebsiteType.Discord -> DiscordLogo
            GameWebsiteType.Bluesky -> BlueskyLogo
        }

@Preview(name = "Compact", widthDp = 360)
@Preview(name = "Wide", widthDp = 640)
@Composable
internal fun GameLinksPreview() {
    BraindanceTheme {
        GameLinks(
            stores =
                listOf(
                    StoreTypeModel("Steam", Res.drawable.ic_store_logo_steam, "https://example.com/store"),
                    StoreTypeModel(
                        "PlayStation",
                        Res.drawable.ic_platform_logo_playstation,
                        "https://example.com/ps",
                    ),
                ),
            websiteLinks =
                GameWebsiteLinks(
                    websites =
                        listOf(
                            GameWebsite(GameWebsiteType.Official, "https://example.com/game"),
                            GameWebsite(GameWebsiteType.Wikipedia, "https://example.com/wiki"),
                        ),
                    socials =
                        listOf(
                            GameWebsite(GameWebsiteType.YouTube, "https://example.com/videos"),
                            GameWebsite(GameWebsiteType.Discord, "https://example.com/community"),
                            GameWebsite(GameWebsiteType.Instagram, "https://example.com/photos"),
                            GameWebsite(GameWebsiteType.X, "https://example.com/news"),
                            GameWebsite(GameWebsiteType.Twitch, "https://example.com/live"),
                            GameWebsite(GameWebsiteType.Reddit, "https://example.com/forum"),
                        ),
                ),
            onOpenLink = {},
            modifier = Modifier.padding(Dimens.medium),
        )
    }
}
