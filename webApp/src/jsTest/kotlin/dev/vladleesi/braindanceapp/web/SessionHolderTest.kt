// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.browser.window
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import org.w3c.dom.Storage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The session the header, its menu, and Profile follow: who is signed in, the label shown, and signing out. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class SessionHolderTest : FacadeTest() {
    private var userId = "u"
    private var profileName: String? = "Ann"
    private var handle: String? = "ann_plays"
    private var address: String? = "ann@example.com"
    private var me: (MockRequestHandleScope.() -> HttpResponseData)? = null
    private var logout: suspend MockRequestHandleScope.() -> HttpResponseData = { json("{}") }

    @Test
    fun aGuestHasNoLabelAndNothingToSignOutOf() =
        runFacadeTest {
            val app = backendApp()
            advanceUntilIdle()

            assertGuest(app)
            app.session.signOut()
            advanceUntilIdle()

            assertEquals(0, requestsTo("/v1/auth/logout"), "a guest sends nothing")
            assertGuest(app)
        }

    @Test
    fun theLabelIsTheProfilesDisplayNameFirstAndNeverTheSignUpName() =
        runFacadeTest {
            val app = signedInApp()

            val view = app.session.state.get()
            assertTrue(view.signedIn)
            assertEquals("Ann", view.label, "the answer's display_name is Signup Name")
            assertFalse(view.resolving)
            assertFalse(view.signingOut)
        }

    @Test
    fun withoutADisplayNameTheLabelIsTheUsername() =
        runFacadeTest {
            profileName = null
            val app = signedInApp()

            val view = app.session.state.get()
            assertEquals("ann_plays", view.label)
            assertEquals("ann@example.com", view.email, "the address stays under the username")
        }

    @Test
    fun withoutAProfileTheLabelIsTheFirstAddress() =
        runFacadeTest {
            profileName = null
            handle = null
            val app = signedInApp()

            val view = app.session.state.get()
            assertEquals("ann@example.com", view.label)
            assertNull(view.email)
        }

    @Test
    fun withoutAProfileOrAnAddressTheSignUpNameIsNotShown() =
        runFacadeTest {
            profileName = null
            handle = null
            address = null
            val app = signedInApp()

            val view = app.session.state.get()
            assertTrue(view.signedIn)
            assertNull(view.label, "Signup Name is the only name the account has")
            assertNull(view.email)
            assertFalse(view.resolving)
        }

    @Test
    fun theLabelIsReadBehindAPlaceholderAndAFailedReadLeavesNone() =
        runFacadeTest {
            var answers = 0
            val app =
                backendApp(meOverride = {
                    answers++
                    delay(1_000)
                    failure(HttpStatusCode.ServiceUnavailable)
                })
            signIn(app, settle = false)
            advanceTimeBy(500)
            runCurrent()

            val reading = app.session.state.get()
            assertTrue(reading.signedIn)
            assertNull(reading.label)
            assertTrue(reading.resolving, "a bar shows while the name is read")

            advanceUntilIdle()

            val failed = app.session.state.get()
            assertTrue(answers > 0)
            assertTrue(failed.signedIn)
            assertNull(failed.label)
            assertFalse(failed.resolving, "a failed read ends the wait and shows no name")
        }

    @Test
    fun aLaterSignInAsSomeoneElseNeverShowsThePreviousLabel() =
        runFacadeTest {
            val app = signedInApp()
            assertEquals(
                "Ann",
                app.session.state
                    .get()
                    .label,
            )
            app.session.signOut()
            advanceUntilIdle()

            userId = "v"
            profileName = null
            me = { failure(HttpStatusCode.ServiceUnavailable) }
            signIn(app)

            val other = app.session.state.get()
            assertTrue(other.signedIn)
            assertNull(other.label, "Ann is not the new account's name")
        }

    @Test
    fun theEmailIsTheFirstAddressUnderTheName() =
        runFacadeTest {
            val app = signedInApp()

            val view = app.session.state.get()
            assertEquals("Ann", view.label)
            assertEquals("ann@example.com", view.email)
        }

    @Test
    fun anAddressThatIsTheLabelIsNotRepeatedAsTheEmail() =
        runFacadeTest {
            profileName = null
            handle = null
            val app = signedInApp()

            val view = app.session.state.get()
            assertEquals("ann@example.com", view.label)
            assertNull(view.email)
        }

    @Test
    fun theEmailWaitsForTheReadAndAFailedReadLeavesNone() =
        runFacadeTest {
            val app =
                backendApp(meOverride = {
                    delay(1_000)
                    failure(HttpStatusCode.ServiceUnavailable)
                })
            signIn(app, settle = false)
            advanceTimeBy(500)
            runCurrent()

            assertNull(
                app.session.state
                    .get()
                    .email,
                "nothing to show while the account is read",
            )

            advanceUntilIdle()

            assertNull(
                app.session.state
                    .get()
                    .email,
                "a failed read gives no address",
            )
        }

    @Test
    fun aLaterSignInAsSomeoneElseNeverShowsThePreviousEmail() =
        runFacadeTest {
            val app = signedInApp()
            assertEquals(
                "ann@example.com",
                app.session.state
                    .get()
                    .email,
            )
            app.session.signOut()
            advanceUntilIdle()
            assertNull(
                app.session.state
                    .get()
                    .email,
                "a guest has no address",
            )

            userId = "v"
            profileName = null
            me = { failure(HttpStatusCode.ServiceUnavailable) }
            signIn(app)

            val other = app.session.state.get()
            assertTrue(other.signedIn)
            assertNull(other.email, "Ann's address is not the new account's")
        }

    @Test
    fun theAddressIsNeverWrittenToBrowserStorageAndTheReadIsNotRepeated() =
        runFacadeTest {
            val app = signedInApp()
            assertEquals(
                "ann@example.com",
                app.session.state
                    .get()
                    .email,
            )
            val stored =
                listOf(window.localStorage, window.sessionStorage).flatMap { store ->
                    store.keys().flatMap { key -> listOf(key, store.getItem(key).orEmpty()) }
                }
            assertTrue(stored.none { "ann@example.com" in it }, "browser storage holds the address: $stored")
            assertEquals(1, requests.count { it == "GET /v1/me" }, "the address comes from the one account read")
        }

    @Test
    fun theViewSaysSignedOutAtOnceWhileTheBackendIsStillAnswering() =
        runFacadeTest {
            logout = {
                delay(1_000)
                json("{}")
            }
            val app = signedInApp()
            window.localStorage.setItem("braindance.theme", "light")
            val seen = mutableListOf<String>()
            app.session.state.subscribe {
                val view = app.session.state.get()
                seen += "${view.signedIn}/${view.signingOut}"
            }

            app.session.signOut()
            app.session.signOut()
            runCurrent()

            val during = app.session.state.get()
            assertFalse(during.signedIn, "signed out before the backend answers")
            assertEquals(1, requestsTo("/v1/auth/logout"), "two presses send one request")
            assertEquals(
                setOf("braindance.signOutPending", "braindance.theme"),
                window.localStorage.keys(),
                "until it answers, the marker keeps a reload signed out",
            )

            advanceUntilIdle()

            val after = app.session.state.get()
            assertFalse(after.signedIn)
            assertFalse(after.signingOut)
            assertNull(after.label)
            assertFalse("true/false" in seen, "the old account never shows again: $seen")
            assertEquals(1, requestsTo("/v1/auth/logout"))
            assertEquals(setOf("braindance.theme"), window.localStorage.keys(), "answered: only the theme is kept")
        }

    @Test
    fun aDisposedHolderDoesNotSignOut() =
        runFacadeTest {
            val app = signedInApp()

            app.session.dispose()
            app.session.signOut()
            advanceUntilIdle()

            assertEquals(0, requestsTo("/v1/auth/logout"))
        }

    @Test
    fun aBackendThatNoLongerKnowsTheSessionLeavesTheBrowserSignedOut() =
        endsSignedOut(markerStays = false) { failure(HttpStatusCode.Unauthorized) }

    @Test
    fun aSessionTheBackendAlreadyEndedLeavesTheBrowserSignedOut() =
        endsSignedOut(markerStays = false) {
            failure(HttpStatusCode.NotFound)
        }

    @Test
    fun aBackendTellingUsToWaitLeavesTheBrowserSignedOut() =
        endsSignedOut(markerStays = true) {
            failure(HttpStatusCode.TooManyRequests)
        }

    @Test
    fun aBackendThatIsDownLeavesTheBrowserSignedOut() =
        endsSignedOut(markerStays = true) {
            failure(HttpStatusCode.ServiceUnavailable)
        }

    @Test
    fun aDroppedConnectionLeavesTheBrowserSignedOut() =
        endsSignedOut(markerStays = true) {
            error("The connection dropped")
        }

    /**
     * Signs out against a logout that answers with [answer], then signs in and out once more. The browser is signed
     * out either way. An answer that is not final keeps the marker of the unconfirmed sign-out, which the next sign-in
     * removes ([markerStays]).
     */
    private fun endsSignedOut(
        markerStays: Boolean,
        answer: suspend MockRequestHandleScope.() -> HttpResponseData,
    ) = runFacadeTest {
        logout = answer
        val app = signedInApp()
        window.localStorage.setItem("braindance.theme", "dark")

        app.session.signOut()
        runCurrent()

        assertGuest(app)
        val kept = setOf("braindance.theme") + if (markerStays) setOf("braindance.signOutPending") else emptySet()
        assertEquals(kept, window.localStorage.keys())
        assertEquals(1, requestsTo("/v1/auth/logout"))

        logout = { json("{}") }
        signIn(app)
        assertTrue(
            app.session.state
                .get()
                .signedIn,
            "signing in works again",
        )
        assertEquals(setOf("braindance.signedIn", "braindance.theme"), window.localStorage.keys(), "the marker is gone")
        app.session.signOut()
        advanceUntilIdle()

        assertGuest(app)
        assertTrue(requestsTo("/v1/auth/logout") >= 2, "and so does signing out")
        assertEquals(setOf("braindance.theme"), window.localStorage.keys(), "answered, so nothing of it stays")
    }

    private fun assertGuest(app: BraindanceWeb) {
        val view = app.session.state.get()
        assertFalse(view.signedIn)
        assertNull(view.label)
        assertNull(view.email)
        assertFalse(view.resolving)
        assertFalse(view.signingOut)
    }

    private fun TestScope.signedInApp(): BraindanceWeb {
        val app = backendApp()
        signIn(app)
        return app
    }

    private fun TestScope.signIn(
        app: BraindanceWeb,
        settle: Boolean = true,
    ) {
        val signIn = app.openSignIn(null).alsoDisposeLater { dispose() }
        signIn.setEmail("ann@example.com")
        signIn.continueWithEmail()
        signIn.signIn("a password")
        if (settle) advanceUntilIdle() else runCurrent()
    }

    private fun backendApp(meOverride: (suspend MockRequestHandleScope.() -> HttpResponseData)? = null): BraindanceWeb =
        app { request ->
            when (request.url.encodedPath) {
                "/v1/auth/password" ->
                    json("""{"access_token":"a","expires_in":900,"session_id":"s","user_id":"$userId"}""")
                "/v1/auth/logout" -> logout()
                "/v1/auth/refresh" -> failure(HttpStatusCode.Unauthorized)
                "/v1/me" -> meOverride?.invoke(this) ?: me?.invoke(this) ?: json(meResponse())
                "/v1/me/sessions" -> json("[]")
                "/v1/me/passkeys" -> json("[]")
                else -> json("{}")
            }
        }

    private fun meResponse(): String {
        fun quoted(text: String?) = text?.let { "\"$it\"" } ?: "null"
        val identities =
            address?.let { """[{"id":"i","provider":"email","email":"$it","linked_at":"2026-12-01T00:00:00Z"}]""" }
                ?: "[]"
        return """{"id":"$userId","display_name":"Signup Name","profile_name":${quoted(profileName)},""" +
            """"handle":${quoted(handle)},"created_at":"2026-12-01T00:00:00Z","identities":$identities,""" +
            """"second_factors":{"authenticator_app":false,"recovery_codes_left":0,"passkeys":0}}"""
    }

    private fun Storage.keys(): Set<String> = (0 until length).mapNotNull(::key).toSet()
}
