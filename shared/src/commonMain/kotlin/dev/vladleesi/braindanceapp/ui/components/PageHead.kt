// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.text
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens

private val HeadToNote = 10.dp

/**
 * What a deeper page shows under its back bar: the page [above] as a running head that leads there, and a [note] under
 * it, such as the page's count.
 */
@Composable
internal fun PageHead(
    above: PageAbove,
    modifier: Modifier = Modifier,
    note: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.padding(top = Dimens.space1),
        verticalArrangement = Arrangement.spacedBy(HeadToNote),
    ) {
        RunningHead(text = above.name, onClick = above.open)
        note?.invoke()
    }
}

@Preview(widthDp = 358)
@Composable
internal fun PageHeadPreview() {
    BraindanceTheme {
        PageHead(above = PageAbove("Home", open = {})) { CountText(count = "33", word = "games") }
    }
}
