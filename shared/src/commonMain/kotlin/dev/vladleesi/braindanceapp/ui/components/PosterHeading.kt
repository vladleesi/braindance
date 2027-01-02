// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.brandTrail
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.utils.lineBox

private val PosterSize = 44.sp
private const val LINE_STEP = 0.94f

/**
 * The poster headline: bold italic capitals in white on an Ink banner, its [lines] broken by hand, the last one with
 * the logo's echo behind it. It stands only on Ink, since the echo's colors need a dark ground. A line never wraps and
 * a word is never cut: when the widest line does not fit, as with large text, the whole headline gets smaller.
 *
 * Screen readers get one heading in sentence case, the [lines] joined.
 */
@Composable
internal fun PosterHeading(
    lines: List<String>,
    modifier: Modifier = Modifier,
    size: TextUnit = PosterSize,
    echoStep: Dp = Dimens.trailSm,
) {
    val sentence = lines.joinToString(" ")
    BoxWithConstraints(
        modifier.fillMaxWidth().clearAndSetSemantics {
            text = AnnotatedString(sentence)
            heading()
        },
    ) {
        val style = fittingStyle(lines, productType.poster.copy(fontSize = size), maxWidth - echoStep * brandTrail.size)
        Column {
            lines.forEachIndexed { index, line ->
                val echo = index == lines.lastIndex
                var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
                Text(
                    text = line.uppercase(),
                    style = style,
                    color = heroText,
                    softWrap = false,
                    maxLines = 1,
                    onTextLayout = { layout = it },
                    modifier =
                        if (echo) {
                            Modifier.lineBox(style.fontSize, LINE_STEP).drawBehind {
                                val letters = layout ?: return@drawBehind
                                brandTrail.indices.reversed().forEach { copy ->
                                    val offset = echoStep.toPx() * (copy + 1)
                                    drawText(letters, color = brandTrail[copy], topLeft = Offset(offset, offset))
                                }
                            }
                        } else {
                            Modifier.lineBox(style.fontSize, LINE_STEP)
                        },
                )
            }
        }
    }
}

/** [style], or a smaller copy of it in which the widest of [lines] is no wider than [room]. */
@Composable
private fun fittingStyle(
    lines: List<String>,
    style: TextStyle,
    room: Dp,
): TextStyle {
    val measurer = rememberTextMeasurer()
    val roomPx = with(LocalDensity.current) { room.toPx() }
    return remember(measurer, lines, style, roomPx) {
        val widest = lines.maxOf { measurer.measure(it.uppercase(), style, softWrap = false, maxLines = 1).size.width }
        if (widest <= roomPx) style else style.copy(fontSize = style.fontSize * (roomPx / widest))
    }
}

@Preview(widthDp = 360)
@Composable
internal fun PosterHeadingPreview() {
    BraindanceTheme {
        Column(Modifier.background(hero).padding(Dimens.space5)) {
            PosterHeading(lines = listOf("Discover", "your next", "obsession."))
        }
    }
}
