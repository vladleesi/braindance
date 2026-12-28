// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.text
import dev.vladleesi.braindanceapp.ui.style.textMuted

private val NumberSize = 16.sp
private val WordGap = 3.sp
private const val NUMBER_TRACKING = -0.03

/** A count with its word, such as "33 games": the number as an italic numeral, the word quiet, read as one phrase. */
@Composable
internal fun CountText(
    count: String,
    word: String,
    modifier: Modifier = Modifier,
) {
    val number =
        SpanStyle(
            color = text,
            fontSize = NumberSize,
            fontStyle = FontStyle.Italic,
            fontWeight = FontWeight.Bold,
            letterSpacing = NUMBER_TRACKING.em,
        )
    Text(
        text =
            buildAnnotatedString {
                withStyle(number) { append(count) }
                // Wider than a space, so the italic number does not touch the word.
                withStyle(SpanStyle(letterSpacing = WordGap)) { append(" ") }
                append(word)
            },
        style = productType.meta.copy(fontWeight = FontWeight.Normal),
        color = textMuted,
        modifier = modifier,
    )
}

@Preview
@Composable
internal fun CountTextPreview() {
    BraindanceTheme {
        Column(Modifier.background(background).padding(Dimens.space4)) {
            CountText(count = "33", word = "games")
        }
    }
}
