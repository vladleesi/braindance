// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.AuthProblem.PasskeyNotSaved.Reason
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlin.test.Test

/** The words of a failure that happened on the device, and the code line a player can quote to support. */
@OptIn(ExperimentalTestApi::class)
class ProblemTextTest {
    private val liveRegion = SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)

    @Test
    fun aDeviceFailureShowsItsWordsAndItsCodeInsideTheLiveRegion() =
        runComposeUiTest {
            setContent { BraindanceTheme { ProblemText(AuthProblem.GoogleFailed("NoCredential")) } }

            onNode(liveRegion).assertIsDisplayed()
            onNode(liveRegion and hasAnyDescendant(hasText(GOOGLE_FAILED))).assertIsDisplayed()
            onNode(liveRegion and hasAnyDescendant(hasText("Error code: NoCredential"))).assertIsDisplayed()
        }

    @Test
    fun everyPasskeyReasonHasItsOwnWordsAndTheCode() =
        runComposeUiTest {
            var problem by mutableStateOf<AuthProblem?>(null)
            setContent { BraindanceTheme { ProblemText(problem) } }
            val words =
                mapOf(
                    Reason.ScreenLock to "Set a screen lock on this device to save a passkey, then try again.",
                    Reason.DeviceNotSetUp to
                        "This device isn't set up to save passkeys. Turn on a screen lock and a password manager in " +
                        "Settings, then try again.",
                    Reason.NotSupportedHere to "This device cannot add passkeys. Add one from your phone or computer.",
                    Reason.Interrupted to "Saving the passkey was interrupted. Try again.",
                    Reason.Other to "The passkey didn't work. Try again or use another way.",
                )

            words.forEach { (reason, expected) ->
                problem = AuthProblem.PasskeyNotSaved(reason, "SecurityError")
                waitForIdle()

                onNode(hasText(expected)).assertIsDisplayed()
                onNode(hasText("Error code: SecurityError")).assertIsDisplayed()
            }
        }

    @Test
    fun aClosedGoogleSheetShowsItsWordsAndNoCodeLine() =
        runComposeUiTest {
            setContent { BraindanceTheme { ProblemText(AuthProblem.GoogleClosed) } }

            onNode(hasText(GOOGLE_CLOSED)).assertIsDisplayed()
            onAllNodesWithText("Error code", substring = true).assertCountEquals(0)
        }

    @Test
    fun aProblemThatIsNotOnTheDeviceShowsNoCodeLine() =
        runComposeUiTest {
            setContent { BraindanceTheme { ProblemText(AuthProblem.InvalidCredentials) } }

            onAllNodesWithText("Error code", substring = true).assertCountEquals(0)
        }

    private companion object {
        const val GOOGLE_FAILED =
            "Google sign-in didn't work on this device. Try again later, or use Braindance on the web."
        const val GOOGLE_CLOSED =
            "Google sign-in closed before it finished. If you didn't close it, try again later or use Braindance on " +
                "the web."
    }
}
