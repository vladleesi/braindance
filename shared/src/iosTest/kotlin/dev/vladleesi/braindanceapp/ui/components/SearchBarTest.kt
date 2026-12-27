// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import Close
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SearchBarTest {
    @Test
    fun placeholderGivesWayToTheQueryAndSearchSubmitsIt() =
        runComposeUiTest {
            val submitted = mutableListOf<String>()
            setContent {
                BraindanceTheme {
                    SearchBar(
                        state = remember { TextFieldState() },
                        onSearch = { submitted += it },
                        placeholder = PLACEHOLDER,
                    )
                }
            }

            onNodeWithText(PLACEHOLDER).assertIsDisplayed()
            val field = onNode(hasSetTextAction())
            field.performTextInput("Hollow Knight")
            onNodeWithText(PLACEHOLDER).assertDoesNotExist()
            field.performImeAction()

            assertEquals(listOf("Hollow Knight"), submitted)
        }

    @Test
    fun clearButtonIsANamedButtonThatEmptiesTheQuery() =
        runComposeUiTest {
            val query = TextFieldState("Hades")
            setContent {
                BraindanceTheme {
                    SearchBar(
                        state = query,
                        onSearch = {},
                        placeholder = PLACEHOLDER,
                        trailingIcon = {
                            if (query.text.isNotEmpty()) {
                                SearchFieldIcon(imageVector = Close, label = CLEAR, onClick = { query.clearText() })
                            }
                        },
                    )
                }
            }

            onNodeWithContentDescription(CLEAR)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                .performClick()

            assertEquals("", query.text.toString())
            onNodeWithText(PLACEHOLDER).assertIsDisplayed()
            onNodeWithContentDescription(CLEAR).assertDoesNotExist()
        }

    private companion object {
        const val PLACEHOLDER = "Search games"
        const val CLEAR = "Clear search"
    }
}
