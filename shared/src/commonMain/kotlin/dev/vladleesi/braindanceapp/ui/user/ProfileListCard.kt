// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.user

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.data.profile.ProfileList
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_games_count
import dev.vladleesi.braindanceapp.resources.library_name_with_count
import dev.vladleesi.braindanceapp.ui.components.SurfaceCard
import dev.vladleesi.braindanceapp.ui.components.cardClickable
import dev.vladleesi.braindanceapp.ui.library.CoverStack
import dev.vladleesi.braindanceapp.ui.library.CoverStackSpec
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val CardGap = 14.dp
private const val MAX_COVERS = 4

/** The library's cover stack at the profile's size, each cover ringed with the card's own color. */
@Composable
private fun profileCoverStack() =
    CoverStackSpec(
        width = 60.dp,
        height = 80.dp,
        step = 44.dp,
        ring = 3.dp,
        ringColor = surface,
        emptyIconSize = 24.dp,
    )

/**
 * A list on a profile, as WebMUser draws it: the covers stacked on top, each ringed with the card's color, then the
 * name and how many games it has. The card is one button named "{name}, {n games}", and the covers are decoration.
 */
@Composable
internal fun ProfileListCard(
    list: ProfileList,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val games =
        pluralStringResource(Res.plurals.library_games_count, list.gameCount, list.gameCount.withThousandsSeparators())
    val named = stringResource(Res.string.library_name_with_count, list.name, games)
    val interactionSource = remember { MutableInteractionSource() }
    SurfaceCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier
                    .cardClickable(interactionSource, onClick)
                    .clearAndSetSemantics { contentDescription = named }
                    .padding(Dimens.space4),
            verticalArrangement = Arrangement.spacedBy(CardGap),
        ) {
            CoverStack(list.coverUrls.take(MAX_COVERS), spec = profileCoverStack())
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.micro)) {
                Text(
                    text = list.name,
                    style =
                        productType.label.copy(
                            fontSize = 17.sp,
                            lineHeight = 26.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.01).sp,
                        ),
                    color = foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = games,
                    style = productType.caption.copy(fontSize = 13.sp, lineHeight = 20.sp),
                    color = textMuted,
                )
            }
        }
    }
}
