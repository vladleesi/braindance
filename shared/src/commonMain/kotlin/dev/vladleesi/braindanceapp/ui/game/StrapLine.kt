// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.hero_developed_by
import dev.vladleesi.braindanceapp.resources.hero_released
import dev.vladleesi.braindanceapp.resources.hero_released_developed
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.ui.style.heroDivider
import dev.vladleesi.braindanceapp.ui.style.heroTextMuted
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.utils.placeholder
import org.jetbrains.compose.resources.stringResource

private const val STRAP_LINES = 2
private val StrapRuleMinWidth = Dimens.space6
private val StrapRuleHeight = Dimens.micro
private val StrapGap = Dimens.space4

/**
 * The date and the developer in capitals, as "DATE / DEVELOPER", then a 2 dp rule to the end of the line. Either alone
 * shows alone, and a game with neither shows no line. A long developer name wraps to a second line and is cut after
 * it. Screen readers get a sentence ("Released Oct 29, 2026, developed by S-Game.") in place of the capitals and the
 * slash. It is for the Ink hero, so it uses its colors in both themes.
 */
@Composable
internal fun StrapLine(
    releaseDate: String?,
    developer: String?,
    modifier: Modifier = Modifier,
    placeholder: Boolean = false,
) {
    val date = releaseDate?.takeIf { it.isNotBlank() }
    val maker = developer?.takeIf { it.isNotBlank() }
    if (date == null && maker == null) return
    val text = listOfNotNull(date, maker).joinToString(" / ")
    val spoken =
        when {
            date != null && maker != null -> stringResource(Res.string.hero_released_developed, date, maker)
            date != null -> stringResource(Res.string.hero_released, date)
            else -> stringResource(Res.string.hero_developed_by, maker.orEmpty())
        }
    BoxWithConstraints(
        modifier =
            modifier.fillMaxWidth().semantics(mergeDescendants = true) {
                contentDescription =
                    spoken
            },
    ) {
        // The words may take the line but for the rule's least width and its gap.
        val textMax = maxWidth - StrapRuleMinWidth - StrapGap
        Row(horizontalArrangement = Arrangement.spacedBy(StrapGap), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = text.uppercase(),
                style =
                    productType.caption.copy(
                        fontSize = 12.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.16.em,
                    ),
                color = heroTextMuted,
                maxLines = STRAP_LINES,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .widthIn(max = textMax)
                        .placeholder(visible = placeholder, shape = CornerShapes.small)
                        .clearAndSetSemantics {},
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(StrapRuleHeight)
                    .background(heroDivider)
                    .clearAndSetSemantics {},
            )
        }
    }
}

@Preview
@Composable
internal fun StrapLinePreview() {
    BraindanceTheme {
        Column(
            modifier = Modifier.background(hero).padding(Dimens.space4),
            verticalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            StrapLine(releaseDate = "Oct 29, 2026", developer = "S-Game")
            StrapLine(releaseDate = "Oct 29, 2026", developer = "Northwind Interactive Entertainment Studios Co., Ltd.")
            StrapLine(releaseDate = "Nov 4, 2026", developer = null)
        }
    }
}
