// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import dev.vladleesi.braindanceapp.navigation.externalLink
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_details_screen_socials
import dev.vladleesi.braindanceapp.resources.game_details_screen_where_to_buy
import dev.vladleesi.braindanceapp.resources.ic_store_logo_steam
import dev.vladleesi.braindanceapp.ui.components.InfoCard
import dev.vladleesi.braindanceapp.ui.components.LinkPill
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.ui.viewmodels.GameWebsite
import dev.vladleesi.braindanceapp.ui.viewmodels.GameWebsiteLinks
import dev.vladleesi.braindanceapp.ui.viewmodels.GameWebsiteType
import dev.vladleesi.braindanceapp.utils.StoreTypeModel
import dev.vladleesi.braindanceapp.utils.placeholder
import org.jetbrains.compose.resources.stringResource

/**
 * Where the game is sold, as one pill per store. [onOpenLink] receives a link already checked as a safe HTTPS address.
 * The pills are also real links on the Web, so they open in a new tab.
 */
@Composable
internal fun WhereToBuyCard(
    stores: List<StoreTypeModel>,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: Boolean = false,
) {
    InfoCard(
        title = stringResource(Res.string.game_details_screen_where_to_buy),
        modifier = modifier.placeholder(visible = placeholder, shape = CornerShapes.large),
    ) {
        Pills {
            stores.forEach { store ->
                val open = { onOpenLink(store.url) }
                LinkPill(
                    text = store.name,
                    onClick = open,
                    modifier = if (placeholder) Modifier else Modifier.externalLink(open),
                )
            }
        }
    }
}

/** The game's websites as filled pills, then its community and social pages as outlined ones. */
@Composable
internal fun AboutLinks(
    websiteLinks: GameWebsiteLinks,
    onOpenLink: (String) -> Unit,
    placeholder: Boolean,
) {
    if (websiteLinks.websites.isNotEmpty()) {
        Pills {
            websiteLinks.websites.forEach { website -> WebsitePill(website, onOpenLink, placeholder, outlined = false) }
        }
    }
    if (websiteLinks.socials.isNotEmpty()) {
        Text(
            text = stringResource(Res.string.game_details_screen_socials),
            style = productType.meta,
            color = textMuted,
            modifier = Modifier.padding(top = Dimens.space1).semantics { heading() },
        )
        Pills {
            websiteLinks.socials.forEach { website -> WebsitePill(website, onOpenLink, placeholder, outlined = true) }
        }
    }
}

@Composable
private fun WebsitePill(
    website: GameWebsite,
    onOpenLink: (String) -> Unit,
    placeholder: Boolean,
    outlined: Boolean,
) {
    val open = { onOpenLink(website.url) }
    LinkPill(
        text = stringResource(website.type.label),
        onClick = open,
        outlined = outlined,
        modifier = if (placeholder) Modifier else Modifier.externalLink(open),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Pills(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        verticalArrangement = Arrangement.spacedBy(Dimens.space2),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

@Preview
@Composable
internal fun WhereToBuyCardPreview() {
    BraindanceTheme {
        WhereToBuyCard(
            stores =
                listOf(
                    StoreTypeModel("Steam", Res.drawable.ic_store_logo_steam, "https://example.com/store"),
                    StoreTypeModel("Epic Games", Res.drawable.ic_store_logo_steam, "https://example.com/epic"),
                ),
            onOpenLink = {},
            modifier = Modifier.padding(Dimens.space4),
        )
    }
}

@Preview
@Composable
internal fun AboutLinksPreview() {
    BraindanceTheme {
        InfoCard(title = "About", modifier = Modifier.padding(Dimens.space4)) {
            AboutLinks(
                websiteLinks =
                    GameWebsiteLinks(
                        websites = listOf(GameWebsite(GameWebsiteType.Official, "https://example.com/game")),
                        socials = listOf(GameWebsite(GameWebsiteType.Reddit, "https://example.com/forum")),
                    ),
                onOpenLink = {},
                placeholder = false,
            )
        }
    }
}
