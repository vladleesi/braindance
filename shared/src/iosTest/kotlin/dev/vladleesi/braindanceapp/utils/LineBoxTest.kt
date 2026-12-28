// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class LineBoxTest {
    /** Text told to be shorter than its font moves down and is cut, as the last line of a full column was. */
    @Test
    fun aFullParentDoesNotSquashTheLetters() =
        runComposeUiTest {
            var line = IntSize.Zero
            var letters = IntSize.Zero
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f)) {
                    Box(Modifier.height(20.dp)) {
                        Box(
                            Modifier
                                .onSizeChanged { line = it }
                                .lineBox(20.sp, lineHeight = 1f)
                                .onSizeChanged { letters = it }
                                .height(30.dp),
                        )
                    }
                }
            }
            waitForIdle()

            assertEquals(20, line.height, "the line takes its line height")
            assertEquals(30, letters.height, "the letters keep the font's height")
        }
}
