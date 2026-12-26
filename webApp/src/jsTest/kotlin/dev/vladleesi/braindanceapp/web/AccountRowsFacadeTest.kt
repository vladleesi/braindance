// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.ui.auth.PlatformCredentials
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.browser.window
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock

/**
 * The Account page's rows as the page reads them, and the commands that act only on what those rows offer. The rules
 * that decide the rows are tested in core. Here are the shapes, the words of a date, and a guard per command. None of
 * it depends on the machine's time zone.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class AccountRowsFacadeTest : FacadeTest() {
    @Test
    fun theViewListsTheRowsTheViewModelDecidedInTheShapesThePageReads() =
        runFacadeTest {
            val screen =
                openAccount(
                    me =
                        meJson(
                            identities = listOf(EMAIL, GOOGLE, APPLE),
                            authenticator = true,
                            codesLeft = 3,
                            hasPassword = false,
                        ),
                    sessions = sessions(current = Clock.System.now().toString(), other = "2026-12-01T10:00:00Z"),
                    passkeys = PASSKEYS,
                )

            val view = screen.state.get()

            assertEquals(
                listOf(MethodKind.Email, MethodKind.Google),
                view.methods.map { it.kind },
                "Apple is never listed on the web, even when it is connected",
            )
            val email = view.methods[0]
            assertEquals(MethodTitleKind.EmailNoPassword, email.title)
            assertEquals(MethodDetailKind.Address, email.detail)
            assertEquals("ann@example.test", email.address)
            assertEquals(MethodActionKind.SetPassword, email.action)
            val google = view.methods[1]
            assertEquals(MethodTitleKind.Google, google.title)
            assertEquals(MethodDetailKind.Connected, google.detail, "no address to show")
            assertNull(google.address)
            assertEquals(MethodActionKind.Remove, google.action)
            assertEquals(
                listOf(SecurityRowKind.Authenticator, SecurityRowKind.RecoveryCodes),
                view.security.map { it.kind },
            )
            assertEquals(SecurityActionKind.TurnOff, view.security[0].action)
            assertEquals(3, view.security[1].recoveryCodesLeft)
            assertEquals(SignInMethodKind.Password, view.account?.signedInWith)
            assertEquals("ann@example.test", view.account?.label)
        }

    @Test
    fun passkeysShowTheirKindWhetherTheyMarkThisDeviceAndDatesAsWords() =
        runFacadeTest {
            val screen = openAccount(passkeys = PASSKEYS)

            val view = screen.state.get()

            assertEquals(listOf("pk-new", "pk-key", "pk-old"), view.passkeys.map { it.id }, "newest first")
            assertEquals(
                listOf(PasskeyKindKey.Synced, PasskeyKindKey.SecurityKey, PasskeyKindKey.DeviceOnly),
                view.passkeys.map { it.kind },
            )
            assertEquals(listOf(false, false, false), view.passkeys.map { it.marksThisDevice })
            val date = Regex("""[A-Z][a-z]{2} \d{1,2}, \d{4}""")
            view.passkeys.forEach { assertTrue(date.matches(it.addedOn.orEmpty()), "added ${it.addedOn}") }
            assertNull(view.passkeys[0].lastUsedOn)
            assertTrue(date.matches(view.passkeys[1].lastUsedOn.orEmpty()), "last used ${view.passkeys[1].lastUsedOn}")
            assertEquals(PasskeyAddKind.Offered, view.passkeyAdd)
            assertNull(view.passkeyNote, "passkeys are listed and nothing is under way")
        }

    @Test
    fun devicesShowActiveNowOrTheDayAndNothingAboutTheirIdentity() =
        runFacadeTest {
            val screen =
                openAccount(
                    sessions = sessions(current = Clock.System.now().toString(), other = "2026-12-01T10:00:00Z"),
                )

            val view = screen.state.get()

            assertEquals(listOf("s", "s2"), view.sessions.map { it.id })
            assertEquals(listOf(true, false), view.sessions.map { it.current })
            assertTrue(view.sessions[0].activeNow)
            assertNull(view.sessions[0].lastActiveOn)
            assertFalse(view.sessions[1].activeNow)
            assertTrue(Regex("""[A-Z][a-z]{2} \d{1,2}, \d{4}""").matches(view.sessions[1].lastActiveOn.orEmpty()))
            val text = JSON.stringify(view)
            assertFalse("identity-" in text, "no identity id is exported")
            assertFalse("secret-agent" in text, "no user agent is exported")
            assertFalse("\"u\"" in text, "no account id is exported")
        }

    @Test
    fun anUnreadListOffersTryAgainAndNoRows() =
        runFacadeTest {
            val screen = openAccount(passkeys = null)

            val view = screen.state.get()

            assertEquals(PasskeyAddKind.Unread, view.passkeyAdd)
            assertEquals(0, view.passkeys.size)
            assertNull(view.passkeyNote)
        }

    @Test
    fun aBrowserWithoutPasskeysSaysSoWhenThereAreNone() =
        runFacadeTest {
            val screen = openAccount(credentials = FakeCredentials(supportsPasskeys = false))

            assertEquals(PasskeyAddKind.Unsupported, screen.state.get().passkeyAdd)
        }

    @Test
    fun withNoPasskeysAddIsOfferedWithItsNote() =
        runFacadeTest {
            val view = openAccount().state.get()

            assertEquals(PasskeyAddKind.Offered, view.passkeyAdd)
            assertEquals(PasskeyNoteKind.NoneYet, view.passkeyNote)
            assertEquals(PasskeyStepKind.Idle, view.passkeyStep)
        }

    @Test
    fun beforeTheAccountIsReadNoRowIsListedAndEveryCommandIsRefused() =
        runFacadeTest {
            val screen = openAccount(settle = false, signIn = false)

            val view = screen.state.get()
            assertEquals(AccountPhase.Loading, view.phase)
            commandsOfEveryKind(screen)
            advanceUntilIdle()

            assertEquals(0, view.methods.size)
            assertEquals(PasskeyAddKind.Hidden, view.passkeyAdd)
            assertEquals(emptyList(), requests.filter { it.startsWith("POST /v1/me") || it.startsWith("DELETE") })
        }

    @Test
    fun aFailedReadLeavesNoRowAndEveryCommandIsRefused() =
        runFacadeTest {
            val screen = openAccount(me = null)
            assertEquals(AccountPhase.Failed, screen.state.get().phase)

            commandsOfEveryKind(screen)
            advanceUntilIdle()

            assertNull(screen.state.get().panel)
            assertEquals(emptyList(), requests.filter { it.startsWith("POST /v1/me") || it.startsWith("DELETE") })
        }

    private fun commandsOfEveryKind(screen: AccountScreen) {
        screen.showAddEmail()
        screen.showSetPassword()
        screen.showNewRecoveryCodes()
        screen.showDeleteAccount()
        screen.connectGoogle()
        screen.disconnect(MethodKind.Google)
        screen.startAuthenticatorSetup()
        screen.turnOffAuthenticator()
        screen.addPasskey()
        screen.removePasskey("pk-new")
        screen.revokeSession("s2")
    }

    @Test
    fun anEmailCanBeAddedOnlyWhenThereIsNone() =
        runFacadeTest {
            val without = openAccount(me = meJson(identities = emptyList()))
            without.showAddEmail()
            advanceUntilIdle()
            assertEquals(
                AccountPanelKind.AddEmail,
                without.state
                    .get()
                    .panel
                    ?.kind,
            )
        }

    @Test
    fun anEmailAlreadyAddedCannotBeAddedAgain() =
        runFacadeTest {
            val screen = openAccount(me = meJson(identities = listOf(EMAIL)))
            screen.showAddEmail()
            advanceUntilIdle()
            assertNull(screen.state.get().panel)
        }

    @Test
    fun aPasswordPanelNeedsAnEmailAndNamesWhetherItChangesOne() =
        runFacadeTest {
            val without = openAccount(me = meJson(identities = emptyList()))
            without.showSetPassword()
            advanceUntilIdle()
            assertNull(without.state.get().panel, "no email to set a password for")
        }

    @Test
    fun aPasswordIsChangedWhenOneIsSet() =
        runFacadeTest {
            val screen = openAccount(me = meJson(identities = listOf(EMAIL), hasPassword = true))
            screen.showSetPassword()
            advanceUntilIdle()
            assertEquals(
                AccountPanelKind.SetPassword,
                screen.state
                    .get()
                    .panel
                    ?.kind,
            )
            assertEquals(
                true,
                screen.state
                    .get()
                    .panel
                    ?.changing,
            )
        }

    @Test
    fun aPasswordIsSetWhenNoneIs() =
        runFacadeTest {
            val screen = openAccount(me = meJson(identities = listOf(EMAIL), hasPassword = false))
            screen.showSetPassword()
            advanceUntilIdle()
            assertEquals(
                AccountPanelKind.SetPassword,
                screen.state
                    .get()
                    .panel
                    ?.kind,
            )
            assertEquals(
                false,
                screen.state
                    .get()
                    .panel
                    ?.changing,
            )
        }

    @Test
    fun newRecoveryCodesAreNotAskedForWithoutAnAuthenticator() =
        runFacadeTest {
            val screen = openAccount(me = meJson(identities = listOf(EMAIL), authenticator = false))
            screen.showNewRecoveryCodes()
            advanceUntilIdle()
            assertNull(screen.state.get().panel)
        }

    @Test
    fun newRecoveryCodesAreAskedForWithAnAuthenticator() =
        runFacadeTest {
            val screen = openAccount(me = meJson(identities = listOf(EMAIL), authenticator = true, codesLeft = 2))
            screen.showNewRecoveryCodes()
            advanceUntilIdle()
            assertEquals(
                AccountPanelKind.ConfirmNewRecoveryCodes,
                screen.state
                    .get()
                    .panel
                    ?.kind,
            )
        }

    @Test
    fun theAuthenticatorIsSetUpWhenOffAndNotTurnedOff() =
        runFacadeTest {
            val screen = openAccount(me = meJson(identities = listOf(EMAIL), authenticator = false))
            screen.turnOffAuthenticator()
            advanceUntilIdle()
            assertEquals(0, requests.count { it.startsWith("DELETE") }, "nothing to turn off")
            screen.startAuthenticatorSetup()
            advanceUntilIdle()
            assertEquals(1, requestsTo("/v1/me/mfa/totp"), "set up")
        }

    @Test
    fun theAuthenticatorIsTurnedOffWhenOnAndNotSetUpAgain() =
        runFacadeTest {
            val screen = openAccount(me = meJson(identities = listOf(EMAIL), authenticator = true, codesLeft = 2))
            screen.startAuthenticatorSetup()
            advanceUntilIdle()
            assertEquals(0, requestsTo("/v1/me/mfa/totp"), "nothing to set up")
            screen.turnOffAuthenticator()
            advanceUntilIdle()
            assertEquals(1, requests.count { it.startsWith("DELETE /v1/me/mfa/totp") }, "turned off")
        }

    @Test
    fun googleIsConnectedWhenItsRowOffersConnect() =
        runFacadeTest {
            val credentials = FakeCredentials()
            val screen = openAccount(me = meJson(identities = listOf(EMAIL)), credentials = credentials)
            screen.connectGoogle()
            advanceUntilIdle()
            assertEquals(1, requestsTo("/v1/me/identities/google/link/start"))
            assertEquals(listOf(GOOGLE_URL), credentials.redirects)
        }

    @Test
    fun connectingGoogleReturnsToSecurityWhichStillReadsTheEarlierAccountAddressToo() =
        runFacadeTest {
            val screen = openAccount(me = meJson(identities = listOf(EMAIL)))
            screen.connectGoogle()
            advanceUntilIdle()

            assertEquals(1, linkStartBodies.size)
            assertTrue("\"return_to\":\"/settings/security\"" in linkStartBodies.single(), linkStartBodies.single())
        }

    @Test
    fun googleAlreadyConnectedIsNotConnectedAgain() =
        runFacadeTest {
            val screen = openAccount(me = meJson(identities = listOf(EMAIL, GOOGLE)))
            screen.connectGoogle()
            advanceUntilIdle()
            assertEquals(0, requestsTo("/v1/me/identities/google/link/start"))
        }

    @Test
    fun googleIsNotConnectedFromABrowserThatCannot() =
        runFacadeTest {
            val screen =
                openAccount(me = meJson(identities = listOf(EMAIL)), credentials = FakeCredentialsWithoutGoogle())
            screen.connectGoogle()
            advanceUntilIdle()
            assertEquals(0, requestsTo("/v1/me/identities/google/link/start"))
        }

    @Test
    fun theEmailRowAndAHiddenAppleRowHaveNoRemove() =
        runFacadeTest {
            val screen = openAccount(me = meJson(identities = listOf(EMAIL, GOOGLE, APPLE)))

            screen.disconnect(MethodKind.Email)
            screen.disconnect(MethodKind.Apple)
            advanceUntilIdle()

            assertEquals(0, requests.count { it.startsWith("DELETE") }, "email has no Remove and Apple is not listed")
        }

    @Test
    fun googleIsRemovedWithItsOwnIdentity() =
        runFacadeTest {
            val screen = openAccount(me = meJson(identities = listOf(EMAIL, GOOGLE, APPLE)))

            screen.disconnect(MethodKind.Google)
            advanceUntilIdle()

            assertEquals(
                listOf("DELETE /v1/me/identities/identity-google"),
                requests.filter { it.startsWith("DELETE") },
            )
        }

    @Test
    fun googleThatIsNotConnectedIsNotRemoved() =
        runFacadeTest {
            val screen = openAccount(me = meJson(identities = listOf(EMAIL)))

            screen.disconnect(MethodKind.Google)
            advanceUntilIdle()

            assertEquals(0, requests.count { it.startsWith("DELETE") })
        }

    @Test
    fun aPasskeyIsAddedWhenAddIsOffered() =
        runFacadeTest {
            val screen = openAccount()
            screen.addPasskey()
            advanceUntilIdle()
            assertEquals(1, requestsTo("/v1/me/passkeys/register/options"))
        }

    @Test
    fun aPasskeyIsNotAddedFromABrowserThatCannotMakeOne() =
        runFacadeTest {
            val screen = openAccount(credentials = FakeCredentials(supportsPasskeys = false))
            screen.addPasskey()
            advanceUntilIdle()
            assertEquals(0, requestsTo("/v1/me/passkeys/register/options"))
        }

    @Test
    fun aPasskeyIsNotAddedWhileTheListIsUnread() =
        runFacadeTest {
            val screen = openAccount(passkeys = null)
            screen.addPasskey()
            advanceUntilIdle()
            assertEquals(0, requestsTo("/v1/me/passkeys/register/options"))
        }

    @Test
    fun aPasskeyIsRemovedOnlyWhenItIsListed() =
        runFacadeTest {
            val screen = openAccount(passkeys = PASSKEYS)

            screen.removePasskey("pk-unknown")
            advanceUntilIdle()
            assertEquals(0, requests.count { it.startsWith("DELETE") })

            screen.removePasskey("pk-key")
            advanceUntilIdle()
            assertEquals(listOf("DELETE /v1/me/passkeys/pk-key"), requests.filter { it.startsWith("DELETE") })
        }

    @Test
    fun theCurrentDeviceAndAnUnknownOneAreNotSignedOut() =
        runFacadeTest {
            val screen = openAccount()

            screen.revokeSession("s")
            screen.revokeSession("s-unknown")
            advanceUntilIdle()

            assertEquals(0, requests.count { it.startsWith("DELETE") })
        }

    @Test
    fun anotherListedDeviceIsSignedOut() =
        runFacadeTest {
            val screen = openAccount()

            screen.revokeSession("s2")
            advanceUntilIdle()

            assertEquals(listOf("DELETE /v1/me/sessions/s2"), requests.filter { it.startsWith("DELETE") })
        }

    /** The bodies of the requests that start connecting a provider. */
    private val linkStartBodies = mutableListOf<String>()

    /** The Account page, signed in as user "u" with [me], [sessions] and [passkeys] ([passkeys] null: it fails). */
    private fun TestScope.openAccount(
        me: String? = meJson(identities = listOf(EMAIL)),
        sessions: String = sessions(current = "2026-12-01T10:00:00Z", other = "2026-12-01T09:00:00Z"),
        passkeys: String? = "[]",
        credentials: PlatformCredentials = FakeCredentials(),
        settle: Boolean = true,
        signIn: Boolean = true,
    ): AccountScreen {
        // Signed in by the marker alone, nothing read yet: the first look at the page, before its account arrives.
        if (!signIn) window.localStorage.setItem("braindance.signedIn", "u")
        val app =
            app(credentials = credentials, restoreNow = signIn) { request ->
                val path = request.url.encodedPath
                if (path.endsWith("/link/start")) linkStartBodies += (request.body as? TextContent)?.text.orEmpty()
                answer(path, request.method, me, sessions, passkeys)
            }
        if (signIn) {
            val signInScreen = app.openSignIn(null).alsoDisposeLater { dispose() }
            signInScreen.setEmail("ann@example.test")
            signInScreen.continueWithEmail()
            signInScreen.signIn("a password")
            advanceUntilIdle()
            signInScreen.dispose()
        }
        val screen = app.openAccount().alsoDisposeLater { dispose() }
        if (settle) advanceUntilIdle()
        return screen
    }

    private fun MockRequestHandleScope.answer(
        path: String,
        method: HttpMethod,
        me: String?,
        sessions: String,
        passkeys: String?,
    ): HttpResponseData =
        when {
            path == "/v1/auth/password" || path == "/v1/auth/refresh" -> json(TOKENS)
            path == "/v1/me" -> if (me == null) failure(HttpStatusCode.ServiceUnavailable) else json(me)
            path == "/v1/me/sessions" -> json(sessions)
            path == "/v1/me/passkeys" ->
                if (passkeys == null) failure(HttpStatusCode.ServiceUnavailable) else json(passkeys)
            path == "/v1/me/identities/google/link/start" -> json("""{"authorization_url":"$GOOGLE_URL"}""")
            path == "/v1/me/mfa/totp" && method == HttpMethod.Post ->
                json("""{"secret":"JBSWY3DPEHPK3PXP","otpauth_uri":"otpauth://totp/Braindance:ann"}""")
            path == "/v1/me/passkeys/register/options" ->
                json(
                    """{"request_id":"r","public_key":{"challenge":"AAAA"}}""",
                )
            method == HttpMethod.Delete -> json("", HttpStatusCode.NoContent)
            else -> json("{}")
        }

    private class FakeCredentialsWithoutGoogle : PlatformCredentials by FakeCredentials() {
        override val redirectProviders = emptySet<NativeProvider>()
    }

    private companion object {
        const val GOOGLE_URL = "https://accounts.google.com/o/oauth2/v2/auth?state=abc"
        const val TOKENS = """{"access_token":"a","expires_in":900,"session_id":"s","user_id":"u"}"""
        const val LINKED_AT = "2026-12-01T00:00:00Z"

        val EMAIL = identity("identity-email", "email", "ann@example.test")
        val GOOGLE = identity("identity-google", "google", email = null)
        val APPLE = identity("identity-apple", "apple", "ann@privaterelay.example.test")

        fun passkey(
            id: String,
            createdAt: String,
            extra: String = "",
        ) = """{"id":"$id","name":"$id","created_at":"$createdAt"$extra}"""

        val PASSKEYS =
            "[" +
                listOf(
                    passkey("pk-old", "2026-11-01T10:00:00Z"),
                    passkey("pk-new", "2026-12-10T10:00:00Z", ""","backed_up":true"""),
                    passkey(
                        "pk-key",
                        "2026-12-05T10:00:00Z",
                        ""","last_used_at":"2026-12-08T10:00:00Z","security_key":true""",
                    ),
                ).joinToString(",") +
                "]"

        fun identity(
            id: String,
            provider: String,
            email: String?,
        ): String {
            val address = email?.let { """"email":"$it",""" }.orEmpty()
            return """{"id":"$id","provider":"$provider",$address"linked_at":"$LINKED_AT"}"""
        }

        fun meJson(
            identities: List<String>,
            authenticator: Boolean = false,
            codesLeft: Int = 0,
            hasPassword: Boolean = true,
        ): String {
            val factors =
                """{"authenticator_app":$authenticator,"recovery_codes_left":$codesLeft,"passkeys":0}"""
            return """{"id":"u","display_name":"Ann","created_at":"$LINKED_AT","identities":[${identities.joinToString(
                ",",
            )}],""" +
                """"second_factors":$factors,"has_password":$hasPassword}"""
        }

        fun sessions(
            current: String,
            other: String,
        ): String {
            val currentSession =
                """{"id":"s","sign_in_method":"password","created_at":"$LINKED_AT","last_used_at":"$current",""" +
                    """"current":true,"user_agent":"secret-agent"}"""
            val otherSession =
                """{"id":"s2","sign_in_method":"google","created_at":"$LINKED_AT","last_used_at":"$other",""" +
                    """"device_name":"Pixel 9","current":false}"""
            return "[$currentSession,$otherSession]"
        }
    }
}
