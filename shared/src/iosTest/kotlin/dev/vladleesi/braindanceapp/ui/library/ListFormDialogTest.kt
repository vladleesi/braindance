// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The New list and Edit list dialog has a close X in its header and says what the description is for. */
@OptIn(ExperimentalTestApi::class)
class ListFormDialogTest {
    @Test
    fun theCloseXInTheHeaderDismissesWithoutSaving() =
        runComposeUiTest {
            var dismissed = 0
            var submitted = 0
            with(ScreenHarness()) {
                show {
                    ListFormDialog(
                        mode = ListFormMode.New,
                        initialName = "",
                        initialDescription = "",
                        onSubmit = { _, _, _ ->
                            submitted += 1
                            null
                        },
                        onDismiss = { dismissed += 1 },
                    )
                }
            }
            waitForIdle()

            onNodeWithContentDescription("Close").assertIsDisplayed().performClick()

            assertEquals(1, dismissed)
            assertEquals(0, submitted)
        }

    @Test
    fun theEditDialogHasTheCloseXToo() =
        runComposeUiTest {
            with(ScreenHarness()) {
                show {
                    ListFormDialog(ListFormMode.Edit, "Co-op nights", "", onSubmit = {
                        _,
                        _,
                        _,
                        ->
                        null
                    }, onDismiss = {})
                }
            }
            waitForIdle()

            onNodeWithContentDescription("Close").assertIsDisplayed()
        }

    @Test
    fun theEmptyDescriptionAsksWhatTheListIsForAndTheWordsLeaveWhenTyping() =
        runComposeUiTest {
            with(ScreenHarness()) {
                show {
                    ListFormDialog(ListFormMode.New, "", "", onSubmit = { _, _, _ -> null }, onDismiss = {})
                }
            }
            waitForIdle()
            onNodeWithText("What is this list for?").assertIsDisplayed()

            val fields = onAllNodes(hasSetTextAction())
            fields[fields.fetchSemanticsNodes().size - 1].performTextInput("Games for four")
            waitForIdle()

            val placeholder = hasText("What is this list for?")
            assertEquals(0, onAllNodes(placeholder).fetchSemanticsNodes().size)
        }
}
