// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted

private val CountSize = 20.sp

/**
 * A section's [title] with how many it holds beside it as a quiet numeral. Screen readers hear one heading, the title
 * and then [spokenCount], such as "2 events". Without a count above zero it is the title alone.
 */
@Composable
internal fun CountHeading(
    title: String,
    count: Int,
    spokenCount: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier.clearAndSetSemantics {
                heading()
                text = AnnotatedString(if (count > 0) "$title, $spokenCount" else title)
            },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = productType.h2Mobile, modifier = Modifier.weight(1f, fill = false))
        if (count > 0) Text(count.toString(), style = productType.numeral(CountSize), color = textMuted)
    }
}

@Preview
@Composable
internal fun CountHeadingPreview() {
    BraindanceTheme {
        Column(Modifier.background(background).padding(Dimens.space4)) {
            CountHeading(title = "Live and upcoming", count = 2, spokenCount = "2 events")
        }
    }
}
