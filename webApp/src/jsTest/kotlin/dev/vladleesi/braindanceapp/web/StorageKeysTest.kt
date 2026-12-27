// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import org.w3c.dom.Storage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** S4: the only browser storage Kotlin writes, through a whole sign-in and sign-out. The look is TypeScript's. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class StorageKeysTest : FacadeTest() {
    @Test
    fun aFullSignInAndSignOutWritesOnlyTheKnownKeys() =
        runFacadeTest {
            val credentials = FakeCredentials()
            val app = app(credentials = credentials, handler = { request -> backend(request.url.encodedPath) })

            val signIn = app.openSignIn("/settings").alsoDisposeLater { dispose() }
            signIn.signInWithGoogle()
            advanceUntilIdle()
            signIn.dispose()
            assertEquals(setOf("braindance.returnTo"), window.sessionStorage.keys())

            val password = app.openSignIn(null).alsoDisposeLater { dispose() }
            password.setEmail("ann@example.com")
            password.continueWithEmail()
            password.signIn("correct horse battery staple")
            advanceUntilIdle()
            assertEquals(SignInStageKind.Done, password.state.get().stage)
            val account = app.openAccount().alsoDisposeLater { dispose() }
            advanceUntilIdle()
            account.addPasskey()
            advanceUntilIdle()

            assertEquals(
                setOf("braindance.signedIn", "braindance.passkeys"),
                window.localStorage.keys(),
            )
            assertTrue(window.sessionStorage.keys().all { it == "braindance.returnTo" })
            val stored = window.localStorage.values() + window.sessionStorage.values()
            assertTrue(stored.none { "token" in it || "secret" in it || "correct horse" in it }, "$stored")

            account.signOut()
            advanceUntilIdle()

            assertTrue(account.state.get().signedOut)
            assertEquals(emptySet(), window.localStorage.keys())
            assertEquals(
                false,
                app.session.state
                    .get()
                    .signedIn,
            )

            // A sign-up with a username, through the claim, writes the same one key and keeps the name out of every
            // place the page can store or show it.
            val signUp = app.openSignIn(null).alsoDisposeLater { dispose() }
            signUp.setEmail("ann@example.com")
            signUp.continueWithEmail()
            signUp.showCreateAccount()
            signUp.setUsername("ann_plays")
            assertTrue(signUp.signUp("correct horse battery staple"))
            advanceUntilIdle()
            signUp.confirmEmail("123456")
            advanceUntilIdle()

            assertEquals(SignInStageKind.Done, signUp.state.get().stage)
            assertEquals(setOf("braindance.signedIn"), window.localStorage.keys())
            assertTrue(window.sessionStorage.keys().all { it == "braindance.returnTo" })
            val kept =
                window.localStorage.values() + window.sessionStorage.values() +
                    listOf(window.location.href, document.cookie)
            assertTrue(kept.none { "ann_plays" in it || "correct horse" in it }, "$kept")
            assertEquals(1, requestsTo("/v1/me/profile"), "the claim, once")
        }

    /** The header's Sign out ends the session the same way: it leaves the theme and nothing of the account. */
    @Test
    fun signingOutFromTheHeaderRemovesTheSignInAndThePasskeysButKeepsTheTheme() =
        runFacadeTest {
            val app = app(handler = { request -> backend(request.url.encodedPath) })
            val password = app.openSignIn(null).alsoDisposeLater { dispose() }
            password.setEmail("ann@example.com")
            password.continueWithEmail()
            password.signIn("correct horse battery staple")
            advanceUntilIdle()
            val account = app.openAccount().alsoDisposeLater { dispose() }
            advanceUntilIdle()
            account.addPasskey()
            advanceUntilIdle()
            assertEquals(
                setOf("braindance.signedIn", "braindance.passkeys"),
                window.localStorage.keys(),
            )

            app.session.signOut()
            advanceUntilIdle()

            assertEquals(emptySet(), window.localStorage.keys())
            assertEquals(1, requestsTo("/v1/auth/logout"))
            assertTrue(account.state.get().signedOut, "an open Account page leaves too")
        }

    /**
     * A refresh whose answers are lost keeps its retry key in this page's memory: never in storage, the address, a
     * cookie, or a view.
     */
    @Test
    fun aPendingRefreshKeepsItsRetryKeyOutOfStorageAndViews() =
        runFacadeTest {
            window.localStorage.setItem("braindance.signedIn", "u")
            val refreshes = mutableListOf<String>()
            val app =
                app(handler = { request ->
                    if (request.url.encodedPath == "/v1/auth/refresh") {
                        refreshes += (request.body as TextContent).text
                        failure(HttpStatusCode.ServiceUnavailable)
                    } else {
                        backend(request.url.encodedPath)
                    }
                })
            val account = app.openAccount().alsoDisposeLater { dispose() }
            advanceUntilIdle()

            // One refresh and its one retry, with the same key. The Account page's other calls share the failure.
            val key = assertNotNull(Regex("\"retry_key\":\"([0-9a-f]{64})\"").find(refreshes[0])).groupValues[1]
            assertEquals(2, refreshes.size, "$refreshes")
            assertTrue(refreshes.all { key in it })
            val attempts =
                refreshes.map {
                    Regex("\"retry_attempt\":(\\d+)")
                        .find(it)
                        ?.groupValues
                        ?.get(1)
                        ?.toInt()
                }
            assertEquals((1..refreshes.size).toList(), attempts, "the attempt number rises with every send")
            val seen =
                window.localStorage.values() + window.sessionStorage.values() +
                    listOf(window.location.href, document.cookie) +
                    listOf(JSON.stringify(account.state.get()), JSON.stringify(app.session.state.get()))
            assertTrue(seen.none { key in it }, "$seen")
            assertTrue(
                app.session.state
                    .get()
                    .signedIn,
                "the session stays",
            )
        }

    private fun Storage.keys(): Set<String> = (0 until length).mapNotNull(::key).toSet()

    private fun Storage.values(): List<String> = keys().mapNotNull(::getItem)

    private fun MockRequestHandleScope.backend(path: String) =
        when (path) {
            "/v1/auth/google/start" -> json("""{"authorization_url":"https://accounts.google.com/x"}""")
            "/v1/auth/password" ->
                json("""{"access_token":"access-token","expires_in":900,"session_id":"s","user_id":"u"}""")
            "/v1/me" ->
                json(
                    """{"id":"u","display_name":"Ann","created_at":"2026-12-01T00:00:00Z","identities":[],""" +
                        """"second_factors":{"authenticator_app":false,"recovery_codes_left":0,"passkeys":0}}""",
                )
            "/v1/me/sessions" ->
                json(
                    """[{"id":"s","sign_in_method":"password","created_at":"2026-12-01T00:00:00Z",""" +
                        """"last_used_at":"2026-12-01T00:00:00Z","current":true}]""",
                )
            "/v1/me/passkeys" -> json("[]")
            "/v1/auth/email/sign-up" -> json("""{"status":"code_sent","expires_in":600}""")
            "/v1/auth/email/verify" ->
                json(
                    """{"access_token":"access-token","expires_in":900,"session_id":"s2","user_id":"u2",""" +
                        """"new_user":true}""",
                )
            "/v1/me/profile" ->
                json(
                    """{"handle":"ann_plays","display_name":null,"bio":null,"public_profile":false,""" +
                        """"show_games":false,"show_wishlist":false,"hidden":false}""",
                )
            "/v1/me/passkeys/register/options" -> json("""{"request_id":"r","public_key":{"challenge":"AAAA"}}""")
            "/v1/me/passkeys/register/verify" ->
                json("""{"id":"p1","name":"Chrome","created_at":"2026-12-08T00:00:00Z"}""")
            else -> json("{}")
        }
}
