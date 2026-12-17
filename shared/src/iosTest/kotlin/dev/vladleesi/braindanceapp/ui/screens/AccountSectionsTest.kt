// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountDeviceRow
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountHeading
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountMethodRow
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountPasskeyRow
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountPasskeys
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountSecurityRow
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * What the Account page's sections say for the rows they are given: the words of each kind, which pills a row has, and
 * that the pills stop while the page is busy. The rows themselves are decided in core and tested there.
 */
@OptIn(ExperimentalTestApi::class)
class AccountSectionsTest {
    private val actions = AccountActions(viewModel = null, credentials = null, emailSupport = {})

    private fun ComposeUiTest.show(content: @Composable () -> Unit) {
        setContent { BraindanceTheme { Column { content() } } }
    }

    private fun method(
        method: AccountMethodRow.Method,
        title: AccountMethodRow.Title,
        detail: AccountMethodRow.Detail,
        action: AccountMethodRow.Action,
        address: String? = null,
    ) = AccountMethodRow(method, title, detail, address, action, identityId = "id")

    @Test
    fun theHeaderNamesTheAccountAndHowThisDeviceSignedIn() =
        runComposeUiTest {
            val words =
                mapOf(
                    AccountHeading.SignInMethod.Password to "Signed in with email and password",
                    AccountHeading.SignInMethod.Google to "Signed in with Google",
                    AccountHeading.SignInMethod.Apple to "Signed in with Apple",
                    AccountHeading.SignInMethod.Passkey to "Signed in with a passkey",
                )
            var heading by mutableStateOf(AccountHeading("ann@example.test", AccountHeading.SignInMethod.Password))
            show { AccountHeader(heading) }

            onNodeWithText("ann@example.test").assertExists()
            words.forEach { (signedInWith, expected) ->
                heading = AccountHeading("ann@example.test", signedInWith)
                waitForIdle()
                onNodeWithText(expected).assertExists()
            }
        }

    @Test
    fun aHeaderWithoutAKnownMethodSaysNothingAboutIt() =
        runComposeUiTest {
            show { AccountHeader(AccountHeading("Ann", signedInWith = null)) }

            onNodeWithText("Ann").assertExists()
            assertEquals(0, onAllNodesWithText("Signed in with", substring = true).fetchSemanticsNodes().size)
        }

    @Test
    fun eachMethodRowHasItsTitleDetailAndAction() =
        runComposeUiTest {
            val rows =
                listOf(
                    method(
                        AccountMethodRow.Method.Email,
                        AccountMethodRow.Title.EmailAndPassword,
                        AccountMethodRow.Detail.Address,
                        AccountMethodRow.Action.ChangePassword,
                        address = "ann@example.test",
                    ),
                    method(
                        AccountMethodRow.Method.Google,
                        AccountMethodRow.Title.Google,
                        AccountMethodRow.Detail.Connected,
                        AccountMethodRow.Action.Remove,
                    ),
                )
            show { MethodsSection(rows, busy = false, actions = actions) }

            listOf(
                "Sign-in methods",
                "Email and password",
                "ann@example.test",
                "Change password",
                "Google",
                "Connected",
                "Remove",
            ).forEach { onNodeWithText(it).assertExists() }
        }

    @Test
    fun theOtherMethodWordsAreTheOnesTheStringsHold() =
        runComposeUiTest {
            val rows =
                listOf(
                    method(
                        AccountMethodRow.Method.Email,
                        AccountMethodRow.Title.EmailNoPassword,
                        AccountMethodRow.Detail.NotAdded,
                        AccountMethodRow.Action.AddEmail,
                    ),
                    method(
                        AccountMethodRow.Method.Email,
                        AccountMethodRow.Title.EmailNoPassword,
                        AccountMethodRow.Detail.NotConnected,
                        AccountMethodRow.Action.SetPassword,
                    ),
                    method(
                        AccountMethodRow.Method.Google,
                        AccountMethodRow.Title.Google,
                        AccountMethodRow.Detail.NotConnected,
                        AccountMethodRow.Action.Connect,
                    ),
                    method(
                        AccountMethodRow.Method.Apple,
                        AccountMethodRow.Title.Apple,
                        AccountMethodRow.Detail.Connected,
                        AccountMethodRow.Action.Remove,
                    ),
                )
            show { MethodsSection(rows, busy = false, actions = actions) }

            assertEquals(2, onAllNodesWithText("Email (no password)").fetchSemanticsNodes().size)
            listOf("Not added", "Add email address", "Set a password", "Connect", "Apple", "Not connected")
                .forEach { onAllNodesWithText(it)[0].assertExists() }
        }

    @Test
    fun theSecurityCardListsTheAuthenticatorAndItsRecoveryCodes() =
        runComposeUiTest {
            val rows =
                listOf(
                    AccountSecurityRow(
                        AccountSecurityRow.Kind.Authenticator,
                        true,
                        null,
                        AccountSecurityRow.Action.TurnOff,
                    ),
                    AccountSecurityRow(
                        AccountSecurityRow.Kind.RecoveryCodes,
                        true,
                        8,
                        AccountSecurityRow.Action.NewCodes,
                    ),
                )
            show { SecuritySection(rows, busy = false, actions = actions) }

            listOf(
                "Authenticator app",
                "On. Asks for a code from your phone when you sign in.",
                "Turn off",
                "Recovery codes",
                "8 left",
                "Get new codes",
            ).forEach { onNodeWithText(it).assertExists() }
        }

    @Test
    fun withTheAuthenticatorOffOnlySetUpIsThere() =
        runComposeUiTest {
            val rows =
                listOf(
                    AccountSecurityRow(
                        AccountSecurityRow.Kind.Authenticator,
                        false,
                        null,
                        AccountSecurityRow.Action.SetUp,
                    ),
                )
            show { SecuritySection(rows, busy = false, actions = actions) }

            onNodeWithText("Off. Adds a code from your phone when you sign in.").assertExists()
            onNodeWithText("Set up").assertExists()
            assertEquals(0, onAllNodesWithText("Recovery codes").fetchSemanticsNodes().size)
        }

    private fun passkey(
        id: String,
        kind: AccountPasskeyRow.Kind = AccountPasskeyRow.Kind.Synced,
        marksThisDevice: Boolean = false,
        lastUsedOn: LocalDate? = null,
    ) = AccountPasskeyRow(id, "Passkey $id", kind, marksThisDevice, LocalDate(2026, 12, 1), lastUsedOn)

    @Test
    fun aPasskeyRowSaysWhereItLivesWhenItWasAddedAndWhetherItWasUsed() =
        runComposeUiTest {
            val passkeys =
                AccountPasskeys(
                    rows =
                        listOf(
                            passkey("a", marksThisDevice = true),
                            passkey("b", AccountPasskeyRow.Kind.SecurityKey, lastUsedOn = LocalDate(2026, 12, 8)),
                            passkey("c", AccountPasskeyRow.Kind.ThisDevice),
                            passkey("d", AccountPasskeyRow.Kind.DeviceOnly),
                        ),
                    add = AccountPasskeys.Add.Hidden,
                    note = null,
                )
            show { PasskeysSection(passkeys, busy = false, actions = actions) }

            onNodeWithText("This device · Synced passkey · Added Dec 1, 2026\nNot used yet").assertExists()
            onNodeWithText("Security key · Added Dec 1, 2026\nLast used Dec 8, 2026").assertExists()
            onNodeWithText("This device · Added Dec 1, 2026\nNot used yet").assertExists()
            onNodeWithText("This device only · Added Dec 1, 2026\nNot used yet").assertExists()
            listOf("a", "b", "c", "d").forEach { onNodeWithContentDescription("Remove Passkey $it").assertExists() }
            assertEquals(0, onAllNodesWithText("Add passkey").fetchSemanticsNodes().size, "Add is hidden")
        }

    @Test
    fun addIsThereWithItsNoteWhenOffered() =
        runComposeUiTest {
            val notes =
                mapOf(
                    AccountPasskeys.Note.NoneYet to
                        "Sign in with your fingerprint, face, or screen lock. No password needed.",
                    AccountPasskeys.Note.Opening to "Opening…",
                    AccountPasskeys.Note.Saving to "Saving…",
                )
            var passkeys by mutableStateOf(
                AccountPasskeys(emptyList(), AccountPasskeys.Add.Offered, notes.keys.first()),
            )
            show { PasskeysSection(passkeys, busy = false, actions = actions) }

            notes.forEach { (note, words) ->
                passkeys = AccountPasskeys(emptyList(), AccountPasskeys.Add.Offered, note)
                waitForIdle()

                onNodeWithText("Add passkey").assertExists()
                onNodeWithText(words).assertExists()
                onNodeWithText("Add").assertIsEnabled()
            }
        }

    @Test
    fun anUnsupportedBrowserSaysSoWithoutAddOrRemove() =
        runComposeUiTest {
            show {
                PasskeysSection(AccountPasskeys(emptyList(), AccountPasskeys.Add.Unsupported, null), false, actions)
            }

            onNodeWithText("This device cannot add passkeys. Add one from your phone or computer.").assertExists()
            assertEquals(0, onAllNodesWithText("Add").fetchSemanticsNodes().size)
        }

    @Test
    fun anUnreadListOffersTryAgainInsteadOfAdd() =
        runComposeUiTest {
            show { PasskeysSection(AccountPasskeys(emptyList(), AccountPasskeys.Add.Unread, null), false, actions) }

            onNodeWithText("We couldn't load your passkeys.").assertExists()
            onNodeWithText("Try again").assertIsEnabled()
            assertEquals(0, onAllNodesWithText("Add passkey").fetchSemanticsNodes().size)
        }

    @Test
    fun devicesKeepTheirOrderAndOnlyOtherDevicesCanBeSignedOut() =
        runComposeUiTest {
            val devices =
                listOf(
                    AccountDeviceRow("a", "Pixel 9", current = true, activeNow = true, lastActiveOn = null),
                    AccountDeviceRow(
                        "b",
                        null,
                        current = false,
                        activeNow = false,
                        lastActiveOn = LocalDate(2026, 12, 5),
                    ),
                    AccountDeviceRow("c", "iPad", current = false, activeNow = true, lastActiveOn = null),
                    AccountDeviceRow("d", "Old phone", current = false, activeNow = false, lastActiveOn = null),
                )
            show { DevicesSection(devices, busy = false, actions = actions) }

            onNodeWithText("Pixel 9").assertExists()
            onNodeWithText("This device").assertExists()
            onNodeWithText("Unknown device").assertExists()
            onNodeWithText("Last active Dec 5, 2026").assertExists()
            onNodeWithText("iPad").assertExists()
            assertEquals(2, onAllNodesWithText("Active now").fetchSemanticsNodes().size)
            onNodeWithText("Old phone").assertExists()
            listOf("iPad", "Old phone", "Unknown device").forEach {
                onNodeWithContentDescription("Sign out $it").assertExists()
            }
            assertEquals(
                3,
                onAllNodesWithContentDescription("Sign out", substring = true).fetchSemanticsNodes().size,
                "none for the current device",
            )
        }

    @Test
    fun everyPillStopsWhileThePageIsBusy() =
        runComposeUiTest {
            val rows =
                listOf(
                    method(
                        AccountMethodRow.Method.Google,
                        AccountMethodRow.Title.Google,
                        AccountMethodRow.Detail.NotConnected,
                        AccountMethodRow.Action.Connect,
                    ),
                )
            val security =
                listOf(
                    AccountSecurityRow(
                        AccountSecurityRow.Kind.Authenticator,
                        false,
                        null,
                        AccountSecurityRow.Action.SetUp,
                    ),
                )
            val passkeys = AccountPasskeys(listOf(passkey("a")), AccountPasskeys.Add.Offered, null)
            val devices = listOf(AccountDeviceRow("b", "iPad", current = false, activeNow = true, lastActiveOn = null))
            show {
                MethodsSection(rows, busy = true, actions = actions)
                SecuritySection(security, busy = true, actions = actions)
                PasskeysSection(passkeys, busy = true, actions = actions)
                DevicesSection(devices, busy = true, actions = actions)
            }

            listOf("Connect", "Set up", "Add").forEach { onNodeWithText(it).assertIsNotEnabled() }
            listOf("Remove Passkey a", "Sign out iPad").forEach {
                onNodeWithContentDescription(it).assertIsNotEnabled()
            }
        }

    @Test
    fun aPillThatNamesItsItemIsOneButtonAnnouncedOnceWithTheFullName() =
        runComposeUiTest {
            val passkeys = AccountPasskeys(listOf(passkey("a")), AccountPasskeys.Add.Hidden, null)
            val devices = listOf(AccountDeviceRow("b", "iPad", current = false, activeNow = true, lastActiveOn = null))
            show {
                PasskeysSection(passkeys, busy = false, actions = actions)
                DevicesSection(devices, busy = false, actions = actions)
            }

            listOf("Remove Passkey a", "Sign out iPad").forEach { name ->
                onNodeWithContentDescription(name)
                    .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                    .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Text))
                    .assertHasClickAction()
            }
            listOf("Remove", "Sign out").forEach { word ->
                assertEquals(0, onAllNodesWithText(word).fetchSemanticsNodes().size, "$word is not read a second time")
            }
        }

    @Test
    fun theOtherPillsAndTheCurrentDeviceTagKeepTheirOwnWordsAndAreNotRenamed() =
        runComposeUiTest {
            val passkeys = AccountPasskeys(emptyList(), AccountPasskeys.Add.Offered, null)
            val devices =
                listOf(AccountDeviceRow("a", "Pixel 9", current = true, activeNow = true, lastActiveOn = null))
            show {
                PasskeysSection(passkeys, busy = false, actions = actions)
                PasskeysSection(AccountPasskeys(emptyList(), AccountPasskeys.Add.Unread, null), false, actions)
                DevicesSection(devices, busy = false, actions = actions)
            }

            listOf("Add", "Try again", "This device").forEach { word ->
                onNodeWithText(word).assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
            }
        }
}
