// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The sign-up form's username through the facade, as the page drives it: typed text arrives whole, a refusal returns
 * false so the page keeps the password, and the account claims the name after its code.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class SignInUsernameTest : FacadeTest() {
    private val bodies = mutableListOf<Pair<String, String>>()
    private val taken = mutableSetOf<String>()
    private var handle: String? = null

    private fun HttpRequestData.text(): String = (body as? TextContent)?.text.orEmpty()

    private fun MockRequestHandleScope.backend(request: HttpRequestData) =
        request.text().let { text ->
            val path = request.url.encodedPath
            bodies += "${request.method.value} $path" to text
            when {
                path == "/v1/auth/email/sign-up" -> json("""{"status":"sent","expires_in":600}""")
                path == "/v1/auth/email/verify" || path == "/v1/auth/refresh" -> json(TOKENS)
                path == "/v1/me/profile" && request.method.value == "PATCH" -> {
                    val wanted = Regex("\"handle\":\"([^\"]*)\"").find(text)?.groupValues?.get(1)
                    if (wanted != null && wanted in taken) {
                        json("""{"error":{"code":"handle_taken","message":"m"}}""", HttpStatusCode.Conflict)
                    } else {
                        handle = wanted ?: handle
                        json(own())
                    }
                }
                path == "/v1/me/profile" -> json(own())
                else -> json("{}")
            }
        }

    private fun own() =
        """{"handle":${handle?.let { "\"$it\"" }},"display_name":null,"bio":null,"public_profile":false,""" +
            """"show_games":false,"show_wishlist":false,"hidden":false}"""

    private fun SignInScreen.toCodeStep(username: String) {
        setEmail("ann@example.com")
        continueWithEmail()
        showCreateAccount()
        setUsername(username)
    }

    @Test
    fun aSignUpClaimsTheUsernameAfterTheCodeAndTheWordsNeverTravelBeforeIt() =
        runFacadeTest {
            val screen = app { backend(it) }.openSignIn("/games/42").alsoDisposeLater { dispose() }
            screen.toCodeStep("ann_plays")

            assertTrue(screen.signUp("a long enough password"))
            advanceUntilIdle()

            assertEquals(SignInStageKind.ConfirmEmail, screen.state.get().stage)
            assertEquals("ann_plays", screen.state.get().username)
            val start = bodies.single { it.first == "POST /v1/auth/email/sign-up" }.second
            assertTrue(
                Regex(
                    """\{"email":"ann@example.com","password":"a long enough password",""" +
                        """"sign_up_key":"[A-Za-z0-9_-]{43}"\}""",
                ).matches(start),
                "the start carries the address, the password and the flow's key, and no name",
            )
            assertEquals(0, requestsTo("/v1/me/profile"))

            screen.confirmEmail("123456")
            advanceUntilIdle()

            val signUpKey = Regex(""""sign_up_key":"([A-Za-z0-9_-]{43})"""").find(start)?.groupValues?.get(1)
            assertTrue(
                """"sign_up_key":"$signUpKey"""" in bodies.single { it.first == "POST /v1/auth/email/verify" }.second,
                "the verify sends the key the start made",
            )
            assertEquals(SignInStageKind.Done, screen.state.get().stage)
            assertTrue(screen.state.get().newUser)
            assertEquals("""{"handle":"ann_plays"}""", bodies.single { it.first == "PATCH /v1/me/profile" }.second)
            val view = JSON.stringify(screen.state.get())
            assertFalse("a long enough password" in view, view)
        }

    @Test
    fun aRefusedUsernameReturnsFalseSoThePageKeepsThePasswordAndSendsNothing() =
        runFacadeTest {
            val screen = app { backend(it) }.openSignIn(null).alsoDisposeLater { dispose() }
            screen.toCodeStep("")

            assertFalse(screen.signUp("a long enough password"))
            runCurrent()
            assertEquals(FormProblemKey.UsernameRequired, screen.state.get().usernameProblem)
            screen.setUsername("ab")
            runCurrent()
            assertNull(screen.state.get().usernameProblem, "typing takes the reason back")
            assertFalse(screen.signUp("a long enough password"))
            runCurrent()
            assertEquals(FormProblemKey.UsernameInvalid, screen.state.get().usernameProblem)

            advanceUntilIdle()
            assertEquals(emptyList(), requests)
            assertEquals(SignInStageKind.EmailSignUp, screen.state.get().stage)
        }

    @Test
    fun aTextTooLongForAUsernameIsRefusedAndNeverClaimedAsItsFirstThirtyCharacters() =
        runFacadeTest {
            for (length in listOf(31, 100, 100_000)) {
                val screen = app { backend(it) }.openSignIn(null).alsoDisposeLater { dispose() }
                screen.toCodeStep("a".repeat(length))

                assertFalse(screen.signUp("a long enough password"), "$length")
                runCurrent()

                assertEquals(FormProblemKey.UsernameInvalid, screen.state.get().usernameProblem, "$length")
            }
            advanceUntilIdle()
            assertEquals(emptyList(), requests)
        }

    @Test
    fun aTakenNameLeavesTheUsernameStepWhereSaveClaimsAnotherAndNotNowLeaves() =
        runFacadeTest {
            taken += "ann_plays"
            val screen = app { backend(it) }.openSignIn(null).alsoDisposeLater { dispose() }
            screen.toCodeStep("ann_plays")
            screen.signUp("a long enough password")
            advanceUntilIdle()
            screen.confirmEmail("123456")
            advanceUntilIdle()

            val view = screen.state.get()
            assertEquals(SignInStageKind.ChooseUsername, view.stage)
            assertEquals(FormProblemKey.UsernameTaken, view.usernameProblem)
            assertEquals("ann_plays", view.username)
            assertFalse(view.done)

            screen.setUsername("ann_plays_2")
            screen.saveUsername()
            advanceUntilIdle()

            assertEquals(SignInStageKind.Done, screen.state.get().stage)
            assertEquals("""{"handle":"ann_plays_2"}""", bodies.last { it.first == "PATCH /v1/me/profile" }.second)
        }

    @Test
    fun notNowOnTheUsernameStepLeavesAndNeverReturnsToTheForm() =
        runFacadeTest {
            taken += "ann_plays"
            val screen = app { backend(it) }.openSignIn(null).alsoDisposeLater { dispose() }
            screen.toCodeStep("ann_plays")
            screen.signUp("a long enough password")
            advanceUntilIdle()
            screen.confirmEmail("123456")
            advanceUntilIdle()
            assertEquals(SignInStageKind.ChooseUsername, screen.state.get().stage)

            assertTrue(screen.back())
            runCurrent()

            assertEquals(SignInStageKind.Done, screen.state.get().stage)
            assertFalse(screen.back())
        }

    @Test
    fun noStorageAddressOrCookieHoldsTheUsernameThroughTheWholeSignUpAndAReloadFindsASignedInPerson() =
        runFacadeTest {
            taken += "ann_plays"
            val screen = app { backend(it) }.openSignIn(null).alsoDisposeLater { dispose() }
            screen.toCodeStep("ann_plays")
            screen.signUp("a long enough password")
            advanceUntilIdle()
            screen.confirmEmail("123456")
            advanceUntilIdle()
            assertEquals(SignInStageKind.ChooseUsername, screen.state.get().stage)

            val stored = (0 until window.localStorage.length).mapNotNull { window.localStorage.key(it) }
            val values =
                stored.mapNotNull { window.localStorage.getItem(it) } +
                    (0 until window.sessionStorage.length).mapNotNull { window.sessionStorage.key(it) } +
                    listOf(window.location.href, document.cookie)
            assertEquals(setOf("braindance.signedIn"), stored.toSet())
            assertTrue(values.none { "ann_plays" in it || "long enough" in it }, "$values")

            // The page is loaded again between the failed claim and Save: signed in, and no form.
            val reloaded = app { backend(it) }.openSignIn(null).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            assertEquals(SignInStageKind.Done, reloaded.state.get().stage)
            assertEquals("", reloaded.state.get().username, "nothing typed survives a reload")
        }

    private companion object {
        const val TOKENS =
            """{"access_token":"access-token","expires_in":900,"session_id":"s","user_id":"u1","new_user":true}"""
    }
}
