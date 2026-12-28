// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.giveaways

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.giveaway_details_added
import dev.vladleesi.braindanceapp.resources.giveaway_details_claimed_by
import dev.vladleesi.braindanceapp.resources.giveaway_details_claimed_count
import dev.vladleesi.braindanceapp.resources.giveaway_details_ended
import dev.vladleesi.braindanceapp.resources.giveaway_details_ends
import dev.vladleesi.braindanceapp.resources.giveaway_details_in_days
import dev.vladleesi.braindanceapp.resources.giveaway_details_no_end_date
import dev.vladleesi.braindanceapp.resources.giveaway_details_platforms
import dev.vladleesi.braindanceapp.resources.giveaway_details_title
import dev.vladleesi.braindanceapp.resources.giveaway_details_today
import dev.vladleesi.braindanceapp.resources.giveaway_details_tomorrow
import dev.vladleesi.braindanceapp.resources.giveaway_details_view_on_gamerpower
import dev.vladleesi.braindanceapp.ui.components.SurfaceCard
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.icons.ArrowUpRight
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.formatShortDate
import dev.vladleesi.braindanceapp.utils.twoDigits
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val StepNumberWidth = 28.dp
private val StepNumberSize = 20.sp
private val SourceIconSize = 18.dp

/** Until when a giveaway runs: a [label], a [value] such as "Tomorrow", and the [date] when the value is not one. */
internal class EndsFact(
    val label: StringResource,
    val value: String,
    val date: String?,
)

/** When a giveaway with this [ending] ends or ended. Null when it is over and nobody knows since when. */
@Composable
internal fun endsFact(ending: GiveawayEnding): EndsFact? {
    val ends = Res.string.giveaway_details_ends
    return when (ending) {
        GiveawayEnding.OpenEnded -> EndsFact(ends, stringResource(Res.string.giveaway_details_no_end_date), date = null)
        is GiveawayEnding.Ended ->
            ending.date?.let { date ->
                EndsFact(Res.string.giveaway_details_ended, date.formatShortDate(), date = null)
            }
        is GiveawayEnding.EndsOn -> {
            val value =
                when (val days = ending.daysLeft) {
                    0 -> stringResource(Res.string.giveaway_details_today)
                    1 -> stringResource(Res.string.giveaway_details_tomorrow)
                    else -> pluralStringResource(Res.plurals.giveaway_details_in_days, days, days)
                }
            EndsFact(ends, value, ending.date.formatShortDate())
        }
    }
}

/**
 * The giveaway's facts as a card, "Details" at its head: when it ends, how many players claimed it, when it
 * was added, and every platform and store it is for. Rows with nothing to say are left out.
 */
@Composable
fun GiveawayFactsCard(
    ending: GiveawayEnding,
    claimedCount: Int,
    addedOn: LocalDate?,
    platformNames: List<String>,
    modifier: Modifier = Modifier,
) {
    SurfaceCard(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = Dimens.space5, vertical = Dimens.space3)) {
            Text(
                text = stringResource(Res.string.giveaway_details_title),
                style = productType.h3Mobile,
                modifier = Modifier.padding(vertical = Dimens.space2).semantics { heading() },
            )
            endsFact(ending)?.let { ends ->
                CardLine()
                FactRow(label = stringResource(ends.label), value = ends.value, supportingText = ends.date)
            }
            if (claimedCount > 0) {
                CardLine()
                FactRow(
                    label = stringResource(Res.string.giveaway_details_claimed_by),
                    value =
                        stringResource(
                            Res.string.giveaway_details_claimed_count,
                            claimedCount.withThousandsSeparators(),
                        ),
                )
            }
            addedOn?.let { date ->
                CardLine()
                FactRow(label = stringResource(Res.string.giveaway_details_added), value = date.formatShortDate())
            }
            if (platformNames.isNotEmpty()) {
                CardLine()
                FactRow(
                    label = stringResource(Res.string.giveaway_details_platforms),
                    value = platformNames.joinToString(", "),
                )
            }
        }
    }
}

@Composable
private fun CardLine() {
    Spacer(Modifier.fillMaxWidth().height(Dimens.one).background(line))
}

/** A [label] on the start and its [value] on the end, with optional [supportingText] under the value. */
@Composable
private fun FactRow(
    label: String,
    value: String,
    supportingText: String? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {}
                .padding(vertical = 13.dp),
    ) {
        // The label and the value share a baseline; the supporting text hangs under the value.
        Text(
            text = label,
            style = productType.label.copy(fontWeight = FontWeight.Normal),
            color = textMuted,
            modifier = Modifier.alignByBaseline(),
        )
        Spacer(Modifier.width(Dimens.space4))
        Column(modifier = Modifier.weight(1f).alignByBaseline(), horizontalAlignment = Alignment.End) {
            Text(
                text = value,
                style = productType.label,
                textAlign = TextAlign.End,
            )
            supportingText?.let { text ->
                Text(
                    text = text,
                    style = productType.caption,
                    color = textMuted,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

/** A titled block of the page, such as the description or the claim steps. */
@Composable
fun GiveawaySection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space3)) {
        Text(
            text = title,
            style = productType.h2Mobile,
            color = foreground,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

/**
 * The claim instructions as numbered steps. A single step is plain text, since a lone number would suggest more to
 * come. The text can be selected, for example to copy a code.
 */
@Composable
fun ClaimSteps(
    steps: List<String>,
    modifier: Modifier = Modifier,
) {
    SelectionContainer(modifier = modifier) {
        if (steps.size == 1) {
            Text(text = steps.single(), style = MaterialTheme.typography.body2, color = foreground)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space3)) {
                steps.forEachIndexed { index, step ->
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        StepNumber(number = index + 1)
                        Text(
                            text = step,
                            style = MaterialTheme.typography.body2,
                            color = foreground,
                            modifier = Modifier.weight(1f).padding(top = Dimens.micro),
                        )
                    }
                }
            }
        }
    }
}

/** A step's quiet numeral, "01". Screen readers skip it, since the steps are read in order. */
@Composable
private fun StepNumber(number: Int) {
    Text(
        text = twoDigits(number),
        style = productType.numeral(StepNumberSize),
        color = textMuted,
        modifier = Modifier.widthIn(min = StepNumberWidth).clearAndSetSemantics {},
    )
}

/** Opens the giveaway's page on GamerPower, where its data comes from, so the source is credited where it is used. */
@Composable
fun GiveawaySourceButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TonalButton(onClick = onClick, modifier = modifier) {
        Text(
            text = stringResource(Res.string.giveaway_details_view_on_gamerpower),
            style = MaterialTheme.typography.subtitle1,
        )
        Spacer(Modifier.width(Dimens.space2))
        // The label already says where it goes; the icon only marks that it leaves the app.
        Icon(imageVector = ArrowUpRight, contentDescription = null, modifier = Modifier.size(SourceIconSize))
    }
}

@Preview
@Composable
internal fun GiveawayFactsCardPreview() {
    BraindanceTheme {
        Box(modifier = Modifier.background(background).padding(Dimens.space4)) {
            GiveawayFactsCard(
                ending = GiveawayEnding.EndsOn(date = LocalDate.parse("2026-11-20"), daysLeft = 3),
                claimedCount = 12_500,
                addedOn = LocalDate.parse("2026-11-12"),
                platformNames = listOf("PC", "Epic Games Store"),
            )
        }
    }
}

@Preview
@Composable
internal fun ClaimStepsPreview() {
    BraindanceTheme {
        Column(
            modifier = Modifier.background(background).padding(Dimens.space4),
            verticalArrangement = Arrangement.spacedBy(Dimens.space8),
        ) {
            GiveawaySection(title = "How to claim") {
                ClaimSteps(
                    steps =
                        listOf(
                            "Click the button to visit the giveaway page.",
                            "Log in to your Epic Games Store account.",
                            "Click the button to add the game to your library.",
                        ),
                )
            }
            GiveawaySourceButton(onClick = {})
        }
    }
}
