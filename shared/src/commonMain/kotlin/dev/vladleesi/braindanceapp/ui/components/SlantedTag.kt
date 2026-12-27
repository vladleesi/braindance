// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.brandInk
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.signalYellow
import kotlin.math.tan

/** The design's tag leans 12.5 degrees. */
private const val LEAN_DEGREES = 12.5
private const val DEGREES_TO_RADIANS = 0.017453292519943295
private val TagHeight = 22.dp
private val TagRing = 1.5.dp
private val NewTagHeight = 20.dp

/** A parallelogram that leans right, as the design's slanted tag: the top edge shifts by the lean over the height. */
internal object ParallelogramShape : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val shift = size.height * tan(LEAN_DEGREES * DEGREES_TO_RADIANS).toFloat()
        val path =
            Path().apply {
                moveTo(shift, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width - shift, size.height)
                lineTo(0f, size.height)
                close()
            }
        return Outline.Generic(path)
    }
}

/**
 * The slanted outlined tag over a game's title, such as "Early access": 22 dp tall, a 1.5 dp ring in the hero's text
 * color on Ink, and its words in upright italic capitals. Italic is synthesised, since the app has no italic font file.
 * It is for the Ink hero, so it uses its colors in both themes.
 */
@Composable
internal fun SlantedTag(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .height(TagHeight)
                .background(hero, ParallelogramShape)
                .border(TagRing, heroText, ParallelogramShape)
                .padding(horizontal = Dimens.space3 - Dimens.micro),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text.uppercase(),
            style =
                productType.caption.copy(
                    fontSize = 11.sp,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.05.em,
                ),
            color = heroText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The yellow tag beside What's new while this version's notes are unopened (WebMSettings): 20 dp tall, Ink words in
 * upright italic capitals on the trail's yellow in both themes. A screen reader hears [description] after the row's
 * name.
 */
@Composable
internal fun NewTag(
    text: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .height(NewTagHeight)
                .background(signalYellow, ParallelogramShape)
                .padding(horizontal = Dimens.space2)
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text.uppercase(),
            style =
                productType.caption.copy(
                    fontSize = 10.sp,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.05.em,
                ),
            color = brandInk,
            maxLines = 1,
        )
    }
}

@Preview
@Composable
internal fun SlantedTagPreview() {
    BraindanceTheme {
        Row(Modifier.background(hero).padding(Dimens.space4)) {
            SlantedTag(text = "Early access")
        }
    }
}
