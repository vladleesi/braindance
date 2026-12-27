// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.material.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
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
    fun removingOneOfTwoCoversLeavesTheScreenCovered() {
        val cover = ModalCover()
        val first = cover.cover()
        val second = cover.cover()
        cover.uncover(first)
        assertTrue(cover.isCovered, "the second dialog is still open")
        cover.uncover(second)
        assertFalse(cover.isCovered)
    }

    @Test
    fun removingACoverTwiceChangesNothing() {
        val cover = ModalCover()
        val first = cover.cover()
        val second = cover.cover()
        cover.uncover(first)
        cover.uncover(first)
        assertTrue(cover.isCovered, "a second removal of one token must not take the other dialog's cover")
        cover.uncover(second)
        assertFalse(cover.isCovered)
        cover.cover()
        assertTrue(cover.isCovered, "no leftover deficit hides a new dialog")
    }

    @Test
    fun withoutAProviderADialogDoesNotCrashAndNothingReadsCovered() =
        runComposeUiTest {
            val owner =
                object : NavigationEventDispatcherOwner {
                    override val navigationEventDispatcher = NavigationEventDispatcher()
                }
            var seenCover: ModalCover? = ModalCover()
            setContent {
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                    BraindanceTheme {
                        seenCover = LocalModalCover.current
                        AppDialog(title = "Title", onDismissRequest = {}, actions = {}) { Text("Body") }
                    }
                }
            }
            waitForIdle()
            assertNull(seenCover)
            onNodeWithText("Body").assertExists()
        }
}
