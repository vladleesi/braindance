// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.surface

/** A screen's own [bar], which stays on screen, above [content] that scrolls under it and fills the rest. */
@Composable
fun TopBarLayout(
    bar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxSize()) {
        bar()
        Box(modifier = Modifier.weight(1f)) { content() }
    }
}

private val PreviewBlockHeight = 120.dp
private const val PREVIEW_BLOCK_COUNT = 8

@Preview(widthDp = 400, heightDp = 600)
@Composable
internal fun TopBarLayoutPreview() {
    BraindanceTheme {
        TopBarLayout(
            bar = { TopAppBar(title = "Title", showBackButton = true) },
            modifier = Modifier.background(background),
        ) {
            Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                repeat(PREVIEW_BLOCK_COUNT) {
                    Box(
                        modifier =
                            Modifier
                                .padding(Dimens.space4)
                                .fillMaxWidth()
                                .height(PreviewBlockHeight)
                                .background(surface),
                    )
                }
            }
        }
    }
}
