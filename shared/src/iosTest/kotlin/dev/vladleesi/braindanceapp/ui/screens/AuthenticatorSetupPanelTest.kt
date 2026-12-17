// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountPanel
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountUiState
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * What the authenticator setup draws for a link, at both layouts: the code only for a link core's rule accepts, and the
 * key always, since it is the accessible alternative. The rule itself is tested in core.
 */
@OptIn(ExperimentalTestApi::class)
class AuthenticatorSetupPanelTest {
    private val actions = AccountActions(viewModel = null, credentials = null, emailSupport = {})

    private fun ComposeUiTest.show(
        link: String,
        width: Dp,
    ) {
        val panel = AccountPanel.AuthenticatorSetup(secret = SECRET, otpauthUri = link)
        setContent {
            BraindanceTheme {
                Box(Modifier.width(width)) { Panel(panel, "ann@example.test", AccountUiState(panel = panel), actions) }
            }
        }
    }

    private fun ComposeUiTest.codes() = onAllNodesWithContentDescription(QR_DESCRIPTION).fetchSemanticsNodes().size

    private fun ComposeUiTest.hasText(text: String) =
        onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun wideAUsualLinkShowsTheCodeAndBothSteps() =
        runComposeUiTest {
            show(USUAL_LINK, WIDE)

            assertEquals(1, codes())
            onNodeWithText("Scan the code with your authenticator app.").assertExists()
            onNodeWithText("Enter the 6-digit code the app shows.").assertExists()
            onNodeWithText("Can't scan? Enter the key by hand").assertExists()
        }

    @Test
    fun wideALinkThatIsNotOneToDrawShowsTheKeyAndOneStep() {
        REFUSED_LINKS.forEach { link ->
            runComposeUiTest {
                show(link, WIDE)

                assertEquals(0, codes(), link)
                assertEquals(false, hasText("Scan the code"), link)
                assertEquals(false, hasText("Can't scan?"), "the key is not behind a disclosure: $link")
                onNodeWithText("Enter the 6-digit code the app shows.").assertExists()
                assertEquals(true, hasText("JBSW Y3DP EHPK 3PXP"), link)
            }
        }
    }

    @Test
    fun narrowAUsualLinkShowsTheKeyFirstAndTheCodeOnRequest() =
        runComposeUiTest {
            show(USUAL_LINK, NARROW)

            assertEquals(true, hasText("JBSW Y3DP EHPK 3PXP"))
            assertEquals(0, codes(), "the code is for another device, behind its disclosure")
            onNodeWithText("Show the QR code for another device").performClick()
            waitForIdle()

            assertEquals(1, codes())
        }

    @Test
    fun narrowALinkThatIsNotOneToDrawShowsTheKeyAndNoDisclosure() {
        REFUSED_LINKS.forEach { link ->
            runComposeUiTest {
                show(link, NARROW)

                assertEquals(true, hasText("JBSW Y3DP EHPK 3PXP"), link)
                assertEquals(0, codes(), link)
                assertEquals(false, hasText("Show the QR code"), link)
            }
        }
    }

    @Test
    fun aNewSetupInTheSameSlotDrawsItsOwnCodeAndNotTheOldOnes() =
        runComposeUiTest {
            var panel by mutableStateOf(AccountPanel.AuthenticatorSetup(secret = SECRET, otpauthUri = USUAL_LINK))
            setContent {
                BraindanceTheme {
                    Box(Modifier.width(WIDE)) {
                        Panel(panel, "ann@example.test", AccountUiState(panel = panel), actions)
                    }
                }
            }
            assertEquals(1, codes())

            // The same kind of step, replaced in place by one whose link is not drawn. Nothing of the first stays.
            panel = AccountPanel.AuthenticatorSetup(secret = SECRET, otpauthUri = LONG_LINK)
            waitForIdle()
            assertEquals(0, codes(), "the code of the earlier link is gone")

            panel = AccountPanel.AuthenticatorSetup(secret = SECRET, otpauthUri = USUAL_LINK)
            waitForIdle()
            assertEquals(1, codes(), "and a link to draw gets its code again")
        }

    private companion object {
        const val SECRET = "JBSWY3DPEHPK3PXP"
        const val QR_DESCRIPTION = "QR code with your authenticator app setup"
        const val USUAL_LINK =
            "otpauth://totp/Braindance%3Aplayer%40example.test?secret=JBSWY3DPEHPKJBSWY3DPEHPK3PXP3PXP" +
                "&issuer=Braindance&algorithm=SHA1&digits=6&period=30"
        val LONG_LINK = "otpauth://totp/x?secret=" + "A".repeat(600)
        val REFUSED_LINKS = listOf(LONG_LINK, "https://example.test/setup", "OTPAUTH://totp/x")
        val WIDE = 800.dp
        val NARROW = 360.dp
    }
}
