// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.brandInk
import dev.vladleesi.braindanceapp.ui.style.brandWhite
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.signalYellow
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.ui.style.textMuted

private val OutlineRing = 1.5.dp
private const val INK_EDGE_ALPHA = 0.3f

// A tag on a picture: 10 dp from the top. A yellow one, or an ink one alone, hangs 6 dp over the left edge, and a
// second one sits 8 dp inside the right edge. The lean's half is taken out, as in [TagSize].
private val PictureTop = 10.dp
private val PictureHang = 8.5.dp
private val PictureEnd = 5.5.dp

/**
 * The one label of the app, such as a status, a rank or a kind: a slanted tag with its words upright in italic
 * capitals. It is information, not a control, so print reads as slanted and anything round can be pressed. [color] is
 * the ring and the words of an [TagTone.Outline] tag. A tag is one line while it fits, and a narrower column wraps it.
 *
 * Screen readers get [text] as it is written, not its capitals, or [description] when the words need more, such as
 * "Number 3" for a rank. Italic is synthesised, since the app has no italic font file.
 */
@Composable
internal fun Tag(
    text: String,
    modifier: Modifier = Modifier,
    tone: TagTone = TagTone.Outline,
    size: TagSize = TagSize.Regular,
    color: Color = textMuted,
    description: String? = null,
) {
    val shape =
        when (tone) {
            TagTone.Outline -> Modifier.border(OutlineRing, color, ParallelogramShape)
            TagTone.Yellow -> Modifier.background(signalYellow, ParallelogramShape)
            TagTone.Ink ->
                Modifier
                    .background(brandInk, ParallelogramShape)
                    .border(Dimens.one, brandWhite.copy(alpha = INK_EDGE_ALPHA), ParallelogramShape)
        }
    Box(
        modifier =
            modifier
                .heightIn(min = size.height)
                .then(shape)
                .padding(horizontal = size.sidePadding)
                .clearAndSetSemantics {
                    if (description == null) this.text = AnnotatedString(text) else contentDescription = description
                },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text.uppercase(),
            style =
                productType.caption.copy(
                    fontSize = size.textSize,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.05.em,
                ),
            color =
                when (tone) {
                    TagTone.Outline -> color
                    TagTone.Yellow -> brandInk
                    TagTone.Ink -> brandWhite
                },
        )
    }
}

/** Places a [Tag] over the left edge of a card's picture. */
internal fun Modifier.pictureTag(): Modifier = offset(x = -PictureHang, y = PictureTop)

/** Places a second [Tag] inside the right edge of a card's picture. The picture's box aligns it to the end. */
internal fun Modifier.pictureEndTag(): Modifier = offset(x = -PictureEnd, y = PictureTop)

@Preview
@Composable
internal fun TagPreview() {
    BraindanceTheme {
        Row(
            modifier = Modifier.background(surface).padding(Dimens.space4),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        ) {
            Tag(text = "Coming soon")
            Tag(text = "Soon", size = TagSize.Small)
            Tag(text = "07", tone = TagTone.Yellow, size = TagSize.Rank, description = "Number 7")
            Tag(text = "Ends tomorrow", tone = TagTone.Yellow)
            Tag(text = "Game", tone = TagTone.Ink)
        }
    }
}
