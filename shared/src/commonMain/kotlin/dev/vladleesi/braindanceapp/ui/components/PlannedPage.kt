// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.text
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens

/**
 * A main tab whose feature is on its way, such as Releases and News: its head with the "Coming soon" tag beside the
 * title, and [content] under it, which insets itself so its rows can scroll through the page gutter.
 */
@Suppress("LongParameterList")
@Composable
internal fun PlannedPage(
    title: String,
    kicker: String,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
    kickerActions: (@Composable RowScope.() -> Unit)? = null,
    action: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    TopBarLayout(
        bar = {
            Column {
                SpacerStatusBarInsets()
                TopLevelTopAppBar(
                    title = title,
                    kicker = kicker,
                    onProfileClick = onProfileClick,
                    kickerActions = kickerActions,
                    titleNote = { ComingSoonLabel() },
                    actions = action,
                )
            }
        },
        modifier = modifier,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = Dimens.space2, bottom = Dimens.space4),
            verticalArrangement = Arrangement.spacedBy(Dimens.space6),
            content = content,
        )
    }
}

/** A planned page's filters: the first is the one in use, and any other says with its [note] that it is on its way. */
@Composable
internal fun PlannedChips(
    labels: List<String>,
    note: (label: String) -> String,
) {
    val gutter = pageGutter()
    Row(
        modifier = Modifier.pageWidth(gutter).horizontalScroll(rememberScrollState()).padding(horizontal = gutter),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == 0
            Chip(
                text = label,
                selected = selected,
                onClick = if (selected) null else rememberComingSoonAction(note(label)),
                minHeight = PlannedChipHeight,
            )
        }
    }
}

/** The height of a filter that is on its way. A press reaches the 48 dp target around it. */
internal val PlannedChipHeight = 40.dp

@Preview(widthDp = 390)
@Composable
internal fun PlannedPagePreview() {
    BraindanceTheme {
        PlannedPage(title = "News", kicker = "From your sources", onProfileClick = {}) {
            PlannedChips(labels = listOf("For you", "Latest", "Saved"), note = { it })
            PlannedPanel(
                title = "Your news feed",
                description = "Gaming news from the sources you choose will appear here.",
                modifier = Modifier.pageColumn(pageGutter()),
            )
        }
    }
}
