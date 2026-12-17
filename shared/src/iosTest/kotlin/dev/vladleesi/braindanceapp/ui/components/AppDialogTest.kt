// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.material.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What other layers may ask of a dialog: that it says when it is on screen, so they hold back under it. */
@OptIn(ExperimentalTestApi::class)
class AppDialogTest {
    @Test
    fun aDialogCoversTheScreenForAsLongAsItIsShown() =
        runComposeUiTest {
            val cover = ModalCover()
            val shown = mutableStateOf(true)
            val owner =
                object : NavigationEventDispatcherOwner {
                    override val navigationEventDispatcher = NavigationEventDispatcher()
                }
            setContent {
                CompositionLocalProvider(
                    LocalModalCover provides cover,
                    LocalNavigationEventDispatcherOwner provides owner,
                ) {
                    BraindanceTheme {
                        if (shown.value) {
                            AppDialog(title = "Title", onDismissRequest = {}, actions = {}) { Text("Body") }
                            AppDialog(title = "Another", onDismissRequest = {}, actions = {}) { Text("Body") }
                        }
                    }
                }
            }
            waitForIdle()
            assertTrue(cover.isCovered)

            shown.value = false
            waitForIdle()

            assertFalse(cover.isCovered, "nothing holds back once the last dialog is gone")
        }

    @Test
    fun theCoverCountsEveryDialogOnce() {
        val cover = ModalCover()
        cover.enter()
        cover.enter()
        cover.leave()
        assertTrue(cover.isCovered)
        cover.leave()
        cover.leave()
        assertFalse(cover.isCovered)
        cover.enter()
        assertEquals(true, cover.isCovered)
    }
}
