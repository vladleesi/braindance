// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.input.ImeAction
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class AuthFieldsTest {
    @Test
    fun aCodeFieldKeepsOnlyTheFirstSixDigitsOfAPastedCode() =
        runComposeUiTest {
            val code = TextFieldState()
            setContent { BraindanceTheme { CodeField(code, busy = false, invalid = false, onDone = {}) } }

            onNode(hasSetTextAction()).performTextInput("12-34 5678")

            assertEquals("123456", code.text.toString())
        }

    @Test
    fun aPasteLongerThanTheLimitIsCutRatherThanRejected() =
        runComposeUiTest {
            val name = TextFieldState()
            setContent { BraindanceTheme { AuthTextField(state = name, label = LABEL, kind = AuthField.Handle) } }

            onNode(hasSetTextAction()).performTextInput("a".repeat(AuthField.Handle.maxLength + 20))

            assertEquals("a".repeat(AuthField.Handle.maxLength), name.text.toString())
        }

    @Test
    fun theDoneKeyFinishesTheStepOnce() =
        runComposeUiTest {
            var done = 0
            setContent {
                BraindanceTheme {
                    AuthTextField(
                        state = TextFieldState("correct horse battery staple"),
                        label = LABEL,
                        kind = AuthField.Password,
                        imeAction = ImeAction.Done,
                        onDone = { done++ },
                    )
                }
            }

            onNode(hasSetTextAction()).performImeAction()

            assertEquals(1, done)
        }

    @Test
    fun aReportedFieldReportsEditsButNotItsStartingText() =
        runComposeUiTest {
            val reported = mutableListOf<String>()
            setContent {
                BraindanceTheme {
                    val email = rememberReportedTextFieldState("you@example.co") { reported += it }
                    AuthTextField(state = email.state, label = LABEL, kind = AuthField.Email)
                }
            }
            waitForIdle()
            assertEquals(emptyList(), reported)

            onNode(hasSetTextAction()).performTextInput("m")
            waitForIdle()

            assertEquals(listOf("you@example.com"), reported)
        }

    @Test
    fun aTextReportedBeforeAnActionIsNotReportedAgainAfterIt() =
        runComposeUiTest {
            val reported = mutableListOf<String>()
            lateinit var email: ReportedTextFieldState
            setContent {
                BraindanceTheme {
                    email = rememberReportedTextFieldState("") { reported += it }
                    AuthTextField(state = email.state, label = LABEL, kind = AuthField.Email)
                }
            }

            // An edit and then an action in one go: the action reports before the edit's own report has run.
            runOnIdle {
                email.state.setTextAndPlaceCursorAtEnd("bad-address")
                email.report()
                reported += ACTION
            }
            waitForIdle()

            assertEquals(listOf("bad-address", ACTION), reported)
        }

    private companion object {
        const val ACTION = "continue"
        const val LABEL = "Field"
    }
}
