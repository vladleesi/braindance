// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.about_complete
import dev.vladleesi.braindanceapp.resources.about_duration
import dev.vladleesi.braindanceapp.resources.about_extra
import dev.vladleesi.braindanceapp.resources.about_hours
import dev.vladleesi.braindanceapp.resources.about_main
import dev.vladleesi.braindanceapp.resources.about_players
import dev.vladleesi.braindanceapp.ui.components.InfoCard
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.text
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.ui.viewmodels.GamePlayTimes
import dev.vladleesi.braindanceapp.ui.viewmodels.PlayTime
import dev.vladleesi.braindanceapp.utils.placeholder
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val BarHeight = 6.dp
private val BarShape = RoundedCornerShape(3.dp)

/**
 * Time to beat as neutral bars: each estimate's label and hours over a [control] track filled with the text color. The
 * bar's length is data, so it is never colored and never uses the trail.
 */
@Composable
internal fun TimeToBeatCard(
    playTimes: GamePlayTimes,
    modifier: Modifier = Modifier,
    placeholder: Boolean = false,
) {
    InfoCard(title = stringResource(Res.string.about_duration), modifier = modifier) {
        Column(
            modifier = Modifier.placeholder(visible = placeholder, shape = CornerShapes.small),
            verticalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            playTimes.estimates.forEach { PlayTimeRow(it) }
            playTimes.sampleCount?.let { count ->
                Text(
                    text = pluralStringResource(Res.plurals.about_players, count, count),
                    style = productType.caption,
                    color = textMuted,
                )
            }
        }
    }
}

@Composable
private fun PlayTimeRow(playTime: PlayTime) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
        Row(
            modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = stringResource(playTime.label),
                style = productType.label.copy(fontWeight = FontWeight.Normal),
                color = textMuted,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(Res.string.about_hours, playTime.hours),
                style = productType.label.copy(fontWeight = FontWeight.SemiBold),
                color = text,
            )
        }
        Box(Modifier.fillMaxWidth().height(BarHeight).background(control, BarShape)) {
            Box(
                Modifier
                    .fillMaxWidth(playTime.relativeLength)
                    .fillMaxHeight()
                    .background(text, BarShape),
            )
        }
    }
}

private val PreviewPlayTimes =
    GamePlayTimes(
        estimates =
            listOf(
                PlayTime(Res.string.about_main, hours = 18, relativeLength = 0.34f),
                PlayTime(Res.string.about_extra, hours = 34, relativeLength = 0.64f),
                PlayTime(Res.string.about_complete, hours = 53, relativeLength = 1f),
            ),
        sampleCount = 2,
    )

@Preview(widthDp = 320)
@Composable
internal fun TimeToBeatCardPreview() {
    BraindanceTheme { TimeToBeatCard(PreviewPlayTimes, modifier = Modifier.padding(Dimens.space4)) }
}
