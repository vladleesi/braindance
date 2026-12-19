// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.vladleesi.braindanceapp.ui.components.home.GameCard
import dev.vladleesi.braindanceapp.ui.components.home.GameCardModel
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import kotlin.test.Test
import kotlin.test.assertEquals

/** The plate a card shows when its art cannot be shown. */
@OptIn(ExperimentalTestApi::class)
class FallbackPlateTest {
    @Test
    fun aCardWithItsTitleBesideTheArtShowsThePlateWithTheTitleAsItsTextAndNotOnIt() =
        runComposeUiTest {
            setContent {
                BraindanceTheme {
                    GameCard(
                        card = GameCardModel(id = 1942, title = "Game Without Cover", backgroundImageUrl = ""),
                        onClick = {},
                        showTitle = true,
                        modifier = Modifier.width(Dimens.gameCardWidth),
                    )
                }
            }

            onNodeWithContentDescription("Image: Game Without Cover", useUnmergedTree = true).assertExists()
            val shown = onAllNodes(hasText("Game Without Cover"), useUnmergedTree = true).fetchSemanticsNodes()
            assertEquals(1, shown.size, "the title shows once, beside the plate")
        }
}
