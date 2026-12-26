// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.ui.auth.PlatformCredentials
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.browser.window
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Account page's one-time values, what its setup draws, and its command guards. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class AccountScreenTest : FacadeTest() {
    @Test
    fun theSetupPanelGivesItsCodeAndKeyOnlyThroughItsOwnCalls() =
        runFacadeTest {
            val screen = signedInAccount { path -> if (path == "/v1/me/mfa/totp") json(setup(OTPAUTH)) else null }

            screen.startAuthenticatorSetup()
            advanceUntilIdle()

            val view = screen.state.get()
            assertEquals(AccountPanelKind.AuthenticatorSetup, view.panel?.kind)
            assertFalse("JBSWY3DPEHPK3PXP" in JSON.stringify(view), "the key is not in the state")
            assertEquals("JBSW Y3DP EHPK 3PXP", screen.authenticatorKey())
            assertEquals("JBSWY3DPEHPK3PXP", screen.authenticatorKeyToCopy())
            val qr = assertNotNull(screen.qrCode())
            assertEquals(qr.size * qr.size, qr.modules.size)
            assertTrue(qr.modules[0], "a finder pattern's dark corner")
        }

    @Test
    fun aSetupLinkThatIsNotAnAuthenticatorLinkDrawsNothing() =
        runFacadeTest {
            val screen =
                signedInAccount { path ->
                    if (path == "/v1/me/mfa/totp") json(setup("https://evil.example/setup")) else null
                }

            screen.startAuthenticatorSetup()
            advanceUntilIdle()

            assertEquals(
                AccountPanelKind.AuthenticatorSetup,
                screen.state
                    .get()
                    .panel
                    ?.kind,
            )
            assertNull(screen.qrCode())
            assertEquals("JBSW Y3DP EHPK 3PXP", screen.authenticatorKey(), "the key still works")
        }

    @Test
    fun aSetupLinkOverTheCapDrawsNothingAndTheKeyStillWorks() =
        runFacadeTest {
            val long = "otpauth://totp/x?secret=JBSWY3DPEHPK3PXP" + "A".repeat(600)
            val screen = signedInAccount { path -> if (path == "/v1/me/mfa/totp") json(setup(long)) else null }

            screen.startAuthenticatorSetup()
            advanceUntilIdle()

            assertEquals(
                AccountPanelKind.AuthenticatorSetup,
                screen.state
                    .get()
                    .panel
                    ?.kind,
            )
            assertNull(screen.qrCode(), "a link of 600 characters is not drawn")
            assertEquals("JBSW Y3DP EHPK 3PXP", screen.authenticatorKey())
            assertEquals("JBSWY3DPEHPK3PXP", screen.authenticatorKeyToCopy())
        }

    @Test
    fun theStepUpAsksForNoPasskeyWhenTheBrowserHasNone() =
        runFacadeTest {
            val screen = stepUpAccount(credentials = FakeCredentials(supportsPasskeys = false), passkeys = 2)

            screen.stepUpWithPasskey()
            advanceUntilIdle()

            assertEquals(0, requestsTo("/v1/me/mfa/passkey/options"))
            assertFalse(
                screen.state
                    .get()
                    .panel
                    ?.offersPasskey == true,
            )
        }

    @Test
    fun theStepUpAsksForNoPasskeyWhenTheAccountHasNone() =
        runFacadeTest {
            val screen = stepUpAccount(credentials = FakeCredentials(supportsPasskeys = true), passkeys = 0)

            screen.stepUpWithPasskey()
            advanceUntilIdle()

            assertEquals(0, requestsTo("/v1/me/mfa/passkey/options"))
            assertFalse(
                screen.state
                    .get()
                    .panel
                    ?.offersPasskey == true,
            )
        }

    @Test
    fun theStepUpAsksForAPasskeyWhenItIsOffered() =
        runFacadeTest {
            val screen = stepUpAccount(credentials = FakeCredentials(supportsPasskeys = true), passkeys = 1)

            assertTrue(
                screen.state
                    .get()
                    .panel
                    ?.offersPasskey == true,
            )
            screen.stepUpWithPasskey()
            advanceUntilIdle()

            assertEquals(1, requestsTo("/v1/me/mfa/passkey/options"))
        }

    @Test
    fun withoutTheStepUpOpenNoPasskeyIsAsked() =
        runFacadeTest {
            val screen = signedInAccount(passkeys = 1) { null }

            screen.stepUpWithPasskey()
            advanceUntilIdle()

            assertEquals(0, requestsTo("/v1/me/mfa/passkey/options"))
        }

    @Test
    fun withoutAnOpenPanelThereIsNoCodeOrKey() =
        runFacadeTest {
            val screen = signedInAccount { null }

            assertNull(screen.qrCode())
            assertNull(screen.authenticatorKey())
            assertNull(screen.recoveryCodes())
            assertNull(screen.recoveryCodesToCopy())
        }

    @Test
    fun confirmingTheAppNeedsAWholeCodeAndShowsTheRecoveryCodesOnce() =
        runFacadeTest {
            val screen =
                signedInAccount { path ->
                    when (path) {
                        "/v1/me/mfa/totp" -> json(setup(OTPAUTH))
                        "/v1/me/mfa/totp/confirm" -> json("""{"recovery_codes":["aaaa-1111","bbbb-2222"]}""")
                        else -> null
                    }
                }
            screen.startAuthenticatorSetup()
            advanceUntilIdle()

            screen.confirmAuthenticator("12345")
            screen.confirmAuthenticator("abcdef")
            advanceUntilIdle()
            assertEquals(0, requestsTo("/v1/me/mfa/totp/confirm"))
            screen.confirmAuthenticator("123 456")
            screen.confirmAuthenticator("123456")
            advanceUntilIdle()

            assertEquals(1, requestsTo("/v1/me/mfa/totp/confirm"))
            assertEquals(
                AccountPanelKind.RecoveryCodes,
                screen.state
                    .get()
                    .panel
                    ?.kind,
            )
            assertEquals(
                2,
                screen.state
                    .get()
                    .panel
                    ?.recoveryCodeCount,
            )
            assertEquals(listOf("aaaa-1111", "bbbb-2222"), screen.recoveryCodes()?.toList())
            assertEquals("aaaa-1111\nbbbb-2222", screen.recoveryCodesToCopy())
            assertFalse("aaaa-1111" in JSON.stringify(screen.state.get()))

            screen.dismissPanel()

            assertNull(screen.recoveryCodes())
        }

    @Test
    fun deletingNeedsItsPanelAndTheTickedBox() =
        runFacadeTest {
            val screen = signedInAccount { null }

            screen.deleteAccount(understood = true)
            screen.showDeleteAccount()
            screen.deleteAccount(understood = false)
            advanceUntilIdle()

            assertEquals(0, requests.count { it.startsWith("DELETE") })
            assertEquals(
                AccountPanelKind.ConfirmDelete,
                screen.state
                    .get()
                    .panel
                    ?.kind,
            )
        }

    @Test
    fun aFailedChangeKeepsThePageAndCanBeTriedAgain() =
        runFacadeTest {
            var answers = 0
            val screen =
                signedInAccount { path ->
                    if (path == "/v1/me/mfa/totp") {
                        answers++
                        if (answers == 1) failure(HttpStatusCode.InternalServerError) else json(setup(OTPAUTH))
                    } else {
                        null
                    }
                }

            screen.startAuthenticatorSetup()
            advanceUntilIdle()
            assertEquals(
                AuthProblemCode.Unavailable,
                screen.state
                    .get()
                    .problem
                    ?.code,
            )
            assertEquals(AccountPhase.Ready, screen.state.get().phase)
            screen.startAuthenticatorSetup()
            advanceUntilIdle()

            assertEquals(
                AccountPanelKind.AuthenticatorSetup,
                screen.state
                    .get()
                    .panel
                    ?.kind,
            )
        }

    @Test
    fun appleIsNeverListedEvenWhenItIsConnected() =
        runFacadeTest {
            val screen = signedInAccount(identities = APPLE_AND_EMAIL) { null }

            val methods =
                screen.state
                    .get()
                    .methods
                    .map { it.kind }

            assertEquals(listOf(MethodKind.Email, MethodKind.Google), methods)
        }

    @Test
    fun aRevokedSessionLeavesThePage() =
        runFacadeTest {
            val screen =
                signedInAccount { path ->
                    // The access token is refused, and so is the refresh that follows.
                    if (path == "/v1/me" || path == "/v1/auth/refresh") failure(HttpStatusCode.Unauthorized) else null
                }

            val view = screen.state.get()
            assertTrue(view.signedOut, "${view.phase} ${view.loadProblem?.code} ${view.problem?.code} $requests")
        }

    /** D7: the session ending anywhere in the page, not only on this screen, makes the page leave, for good. */
    @Test
    fun theSessionEndingElsewhereLeavesThePageAndStaysLeft() =
        runFacadeTest {
            val app = signedInApp()
            val screen = app.openAccount().alsoDisposeLater { dispose() }
            advanceUntilIdle()
            assertFalse(screen.state.get().signedOut, "the session is on")
            assertNotNull(screen.state.get().account, "and its details show")

            app.session.signOut()
            advanceUntilIdle()

            assertTrue(screen.state.get().signedOut)
            signIn(app)
            assertTrue(
                app.session.state
                    .get()
                    .signedIn,
                "someone signed in again",
            )
            assertTrue(screen.state.get().signedOut, "the page that left does not come back")
        }

    @Test
    fun anotherAccountSigningInLeavesThePage() =
        runFacadeTest {
            var user = "u"
            val app =
                app { request ->
                    when (request.url.encodedPath) {
                        "/v1/auth/password" -> json(TOKENS.replace("\"u\"", "\"$user\""))
                        "/v1/me" -> json(meResponse("[]").replace("\"id\":\"u\"", "\"id\":\"$user\""))
                        "/v1/me/sessions" -> json(SESSIONS)
                        "/v1/me/passkeys" -> json("[]")
                        else -> json("{}")
                    }
                }
            signIn(app)
            val screen = app.openAccount().alsoDisposeLater { dispose() }
            advanceUntilIdle()
            assertFalse(screen.state.get().signedOut)

            // Another person takes the browser over without this page being told.
            user = "v"
            takeOver(user)
            advanceUntilIdle()

            assertTrue(screen.state.get().signedOut)
        }

    @Test
    fun aGuestOpeningAccountLeaves() =
        runFacadeTest {
            val app = app { json("{}") }
            val screen = app.openAccount().alsoDisposeLater { dispose() }

            advanceUntilIdle()

            assertTrue(screen.state.get().signedOut)
            assertNull(screen.state.get().account, "and no detail shows")
        }

    /** T-C21: opening Account in a reloaded, signed-in page while the API answers 503 costs a refresh and its retry. */
    @Test
    fun anAccountLoadInAnOutageSendsTwoRefreshes() =
        runFacadeTest {
            accountLoadInAnOutage(retryAfter = null, expected = 2, afterTryAgain = 4)
        }

    /** T-C21: a 503 that says when to come back costs one refresh, and the page's other calls share its failure. */
    @Test
    fun anAccountLoadToldToWaitSendsOneRefresh() =
        runFacadeTest { accountLoadInAnOutage(retryAfter = "5", expected = 1, afterTryAgain = 1) }

    /**
     * Also T-C28: Try again at once after the failed load. The default pause does not hold a person back, so it sends a
     * refresh and its retry. A pause the server asked for does, so it sends nothing and shows the same problem.
     */
    private fun TestScope.accountLoadInAnOutage(
        retryAfter: String?,
        expected: Int,
        afterTryAgain: Int,
    ) {
        window.localStorage.setItem("braindance.signedIn", "u")
        val app =
            app { request ->
                if (request.url.encodedPath == "/v1/auth/refresh") {
                    val headers =
                        listOfNotNull(
                            HttpHeaders.ContentType to listOf("application/json"),
                            retryAfter?.let { HttpHeaders.RetryAfter to listOf(it) },
                        )
                    respond("{}", HttpStatusCode.ServiceUnavailable, headersOf(*headers.toTypedArray()))
                } else {
                    json("[]")
                }
            }
        val screen = app.openAccount().alsoDisposeLater { dispose() }
        advanceUntilIdle()

        assertEquals(expected, requestsTo("/v1/auth/refresh"), "Retry-After $retryAfter")
        assertFalse(screen.state.get().signedOut, "the session stays")
        val problem =
            screen.state
                .get()
                .loadProblem
                ?.code

        screen.reload()
        advanceUntilIdle()

        assertEquals(afterTryAgain, requestsTo("/v1/auth/refresh"), "Try again, Retry-After $retryAfter")
        assertEquals(
            problem,
            screen.state
                .get()
                .loadProblem
                ?.code,
            "the same problem shows",
        )
        assertFalse(screen.state.get().signedOut, "the session stays")
    }

    /** The Account page with its step-up open, which a change that asks for a fresh second factor leads to. */
    private fun TestScope.stepUpAccount(
        credentials: PlatformCredentials,
        passkeys: Int,
    ): AccountScreen {
        val screen =
            signedInAccount(credentials = credentials, passkeys = passkeys, authenticator = true) { path ->
                when (path) {
                    "/v1/me/mfa/recovery-codes" ->
                        json(
                            """{"error":{"code":"second_factor_required","message":"m","request_id":"x"}}""",
                            HttpStatusCode.Unauthorized,
                        )
                    "/v1/me/mfa/passkey/options" -> json("""{"request_id":"r","public_key":{"challenge":"AAAA"}}""")
                    else -> null
                }
            }
        screen.showNewRecoveryCodes()
        screen.newRecoveryCodes()
        advanceUntilIdle()
        assertEquals(
            AccountPanelKind.StepUp,
            screen.state
                .get()
                .panel
                ?.kind,
        )
        return screen
    }

    /** The Account page for a signed-in user, with [answer] for the routes a test cares about. */
    private fun TestScope.signedInAccount(
        identities: String = "[]",
        credentials: PlatformCredentials = FakeCredentials(),
        passkeys: Int = 0,
        authenticator: Boolean = false,
        answer: MockRequestHandleScope.(path: String) -> HttpResponseData?,
    ): AccountScreen {
        val app = signedInApp(identities, credentials, passkeys, authenticator, answer)
        val screen = app.openAccount().alsoDisposeLater { dispose() }
        advanceUntilIdle()
        return screen
    }

    /** A page signed in as user "u" through the password step. */
    private fun TestScope.signedInApp(
        identities: String = "[]",
        credentials: PlatformCredentials = FakeCredentials(),
        passkeys: Int = 0,
        authenticator: Boolean = false,
        answer: MockRequestHandleScope.(path: String) -> HttpResponseData? = { null },
    ): BraindanceWeb {
        val app =
            app(credentials = credentials) { request ->
                val path = request.url.encodedPath
                answer(path) ?: when (path) {
                    "/v1/auth/password" -> json(TOKENS)
                    "/v1/me" -> json(meResponse(identities, passkeys, authenticator))
                    "/v1/me/sessions" -> json(SESSIONS)
                    "/v1/me/passkeys" -> json("[]")
                    else -> json("{}")
                }
            }
        signIn(app)
        return app
    }

    private fun TestScope.signIn(app: BraindanceWeb) {
        val signIn = app.openSignIn(null).alsoDisposeLater { dispose() }
        signIn.setEmail("ann@example.com")
        signIn.continueWithEmail()
        signIn.signIn("a password")
        advanceUntilIdle()
        signIn.dispose()
    }

    private companion object {
        const val OTPAUTH = "otpauth://totp/Braindance:ann%40example.com?secret=JBSWY3DPEHPK3PXP&issuer=Braindance"
        const val TOKENS = """{"access_token":"a","expires_in":900,"session_id":"s","user_id":"u"}"""
        const val SESSIONS =
            """[{"id":"s","sign_in_method":"password","created_at":"2026-12-01T00:00:00Z",""" +
                """"last_used_at":"2026-12-01T00:00:00Z","current":true}]"""
        const val APPLE_AND_EMAIL =
            """[{"id":"i1","provider":"apple","email":"a@privaterelay.appleid.com",""" +
                """"linked_at":"2026-12-01T00:00:00Z"},""" +
                """{"id":"i2","provider":"email","email":"ann@example.com","linked_at":"2026-12-01T00:00:00Z"}]"""

        fun meResponse(
            identities: String,
            passkeys: Int = 0,
            authenticator: Boolean = false,
        ) = """{"id":"u","display_name":"Ann","created_at":"2026-12-01T00:00:00Z","identities":$identities,""" +
            """"second_factors":{"authenticator_app":$authenticator,""" +
            """"recovery_codes_left":${if (authenticator) 3 else 0},"passkeys":$passkeys}}"""

        fun setup(uri: String) = """{"secret":"JBSWY3DPEHPK3PXP","otpauth_uri":"$uri"}"""
    }
}
