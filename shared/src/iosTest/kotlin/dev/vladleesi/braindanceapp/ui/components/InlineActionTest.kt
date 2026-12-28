// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.productType
import kotlin.test.Test
import kotlin.test.assertTrue

/** iOS draws an underline in the text style's color, so a color given beside the style leaves a black line. */
@OptIn(ExperimentalTestApi::class)
class InlineActionTest {
    @Test
    fun theUnderlineHasTheTextsColor() =
        runComposeUiTest {
            setContent {
                BraindanceTheme {
                    Box(Modifier.background(Color.White).testTag("link")) {
                        InlineAction(
                            label = AnnotatedString("What is Braindance?"),
                            onClick = {},
                            style = productType.label.copy(textDecoration = TextDecoration.Underline),
                            color = Color.Red,
                        )
                    }
                }
            }
            waitForIdle()

            // Red text on white keeps the red channel full everywhere, softened edges included.
            val pixels = onNodeWithTag("link").captureToImage().toPixelMap()
            val colors = (0 until pixels.height).flatMap { y -> (0 until pixels.width).map { x -> pixels[x, y] } }
            assertTrue(colors.any { it.green < 0.5f }, "the link is drawn")
            assertTrue(colors.all { it.red > 0.9f }, "nothing in the link is darker than its color")
        }
}
