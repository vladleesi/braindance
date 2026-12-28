// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.events

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.DarkAppColors
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.heroTextMuted
import dev.vladleesi.braindanceapp.ui.style.plateTonesDark
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.utils.formatShortMonth
import dev.vladleesi.braindanceapp.utils.label
import dev.vladleesi.braindanceapp.utils.twoDigits
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

private val DaySize = 64.sp
private val DayToMonth = 14.dp
private val RuleWidth = 44.dp

/** The day an event's [startDateIso] names, or null when there is none, so its card keeps the plate for pictures. */
internal fun plateDate(startDateIso: String): LocalDate? = runCatching { LocalDate.parse(startDateIso) }.getOrNull()

/**
 * The picture of an event with no logo: its [day] as a large numeral, with the month, a rule and the weekday beside
 * it, on Ink in both themes. It is only a look, since the card's line and the event's page say the date.
 */
@Composable
internal fun DatePlate(
    day: LocalDate,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxSize()
                .background(DarkAppColors.surface)
                .border(Dimens.one, DarkAppColors.line, CornerShapes.small)
                .clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(DayToMonth, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = twoDigits(day.day), style = productType.numeral(DaySize), color = heroText)
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
            Text(text = day.formatShortMonth().uppercase(), style = productType.strap, color = heroText)
            Box(Modifier.size(width = RuleWidth, height = Dimens.micro).background(plateTonesDark.mark))
            Text(
                text = stringResource(day.dayOfWeek.label),
                style = productType.caption,
                color = heroTextMuted,
            )
        }
    }
}

@Preview
@Composable
internal fun DatePlatePreview() {
    BraindanceTheme {
        Box(Modifier.size(width = 260.dp, height = 146.dp)) { DatePlate(LocalDate.parse("2026-12-09")) }
    }
}
