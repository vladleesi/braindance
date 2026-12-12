// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.about_storyline
import dev.vladleesi.braindanceapp.resources.game_facts_title
import dev.vladleesi.braindanceapp.ui.components.ExpandableText
import dev.vladleesi.braindanceapp.ui.components.InfoCard
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.divider
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.text
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.ui.viewmodels.FactLabel
import dev.vladleesi.braindanceapp.ui.viewmodels.GameFact
import dev.vladleesi.braindanceapp.ui.viewmodels.GameFactsModel
import dev.vladleesi.braindanceapp.ui.viewmodels.GameWebsiteLinks
import dev.vladleesi.braindanceapp.ui.viewmodels.label
import dev.vladleesi.braindanceapp.utils.placeholder
import org.jetbrains.compose.resources.stringResource

private val LabelWidth = 104.dp

/**
 * The About card: the game's credits and modes as a definition list, then its websites and community pages. A fact the
 * API has no data for is left out. [onOpenLink] receives a link already checked as a safe HTTPS address.
 */
@Composable
internal fun GameAbout(
    facts: GameFactsModel,
    websiteLinks: GameWebsiteLinks,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: Boolean = false,
) {
    InfoCard(
        title = stringResource(Res.string.game_facts_title),
        modifier = modifier.placeholder(visible = placeholder, shape = CornerShapes.large),
    ) {
        if (!facts.isEmpty) {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space3 - Dimens.micro)) {
                facts.rows.forEach { fact -> FactRow(fact) }
            }
        }
        if (!facts.isEmpty && !websiteLinks.isEmpty) {
            Row(Modifier.fillMaxWidth().height(Dimens.one).background(divider)) {}
        }
        AboutLinks(websiteLinks = websiteLinks, onOpenLink = onOpenLink)
    }
}

@Composable
private fun FactRow(fact: GameFact) {
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space3)) {
        Text(
            text = stringResource(fact.label),
            style = productType.label.copy(fontWeight = FontWeight.Normal),
            color = textMuted,
            modifier = Modifier.width(LabelWidth),
        )
        Text(
            text = fact.value,
            style = productType.label,
            color = text,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun GameStoryline(
    storyline: String,
    modifier: Modifier = Modifier,
    placeholder: Boolean = false,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space3)) {
        Text(
            stringResource(Res.string.about_storyline),
            style = productType.h2Mobile,
            modifier = Modifier.semantics { heading() },
        )
        ExpandableText(text = storyline, placeholder = placeholder)
    }
}

@Preview(widthDp = 320)
@Composable
internal fun GameAboutPreview() {
    BraindanceTheme {
        GameAbout(
            facts =
                GameFactsModel(
                    rows =
                        listOf(
                            GameFact(FactLabel.Developer, "CD Projekt Red"),
                            GameFact(FactLabel.Series, "The Witcher"),
                            GameFact(FactLabel.Perspective, "Third person"),
                        ),
                ),
            websiteLinks = GameWebsiteLinks(),
            onOpenLink = {},
            modifier = Modifier.padding(Dimens.space4),
        )
    }
}

@Preview
@Composable
internal fun GameStorylinePreview() {
    BraindanceTheme { GameStoryline("A cartographer must navigate a city whose streets change every night.") }
}
