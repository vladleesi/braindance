// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.DeviceName
import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.ProviderCredential
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.profile.ProfileRemote
import dev.vladleesi.braindanceapp.data.profile.ProfileRepository
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.auth_continue
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.ui.components.ProjectLinks
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The sign-up on a device: the real sign-in screen over the real view model, repositories and session, with the
 * backend mocked at the HTTP edge. It types a username and a password, confirms a code, and reads what the backend
 * was asked and what the screen shows.
 */
@OptIn(ExperimentalTestApi::class)
class SignUpJourneyTest {
    private val requests = mutableListOf<String>()
    private val bodies = mutableListOf<String>()
    private val taken = mutableSetOf<String>()
    private var handle: String? = null
    private var verifyGate: CompletableDeferred<Unit>? = null
    private val dispatcher = NavigationEventDispatcher()
    private val back = DirectNavigationEventInput().also(dispatcher::addInput)
    private var screenBacks = 0
    private val json = headersOf(HttpHeaders.ContentType to listOf("application/json"))

    private lateinit var session: SessionManager
    private lateinit var auth: AuthRepository
    private lateinit var viewModel: SignInViewModel

    private fun build() {
        val client =
            mockBackendClient(Dispatchers.Default, auth = { tokens = { session } }) { request ->
                val path = request.url.encodedPath
                requests += "${request.method.value} $path"
                val text = (request.body as? TextContent)?.text.orEmpty()
                if (text.isNotEmpty()) bodies += text
                when {
                    path == "/v1/auth/email/sign-up" -> respond(SENT, HttpStatusCode.OK, json)
                    path == "/v1/auth/email/verify" -> {
                        verifyGate?.await()
                        respond(TOKENS, HttpStatusCode.OK, json)
                    }
                    path == "/v1/me/profile" && request.method.value == "PATCH" -> {
                        val wanted = Regex("\"handle\":\"([^\"]*)\"").find(text)?.groupValues?.get(1)
                        if (wanted != null && wanted in taken) {
                            respond(TAKEN, HttpStatusCode.Conflict, json)
                        } else {
                            handle = wanted
                            respond(own(), HttpStatusCode.OK, json)
                        }
                    }
                    path == "/v1/me/profile" -> respond(own(), HttpStatusCode.OK, json)
                    else -> respond("{}", HttpStatusCode.NotFound, json)
                }
            }
        val remote = AuthRemote(client)
        session = SessionManager(remote, MemoryTokenStore())
        auth = AuthRepository(remote, session, DeviceName { null }, analytics = noAnalytics)
        viewModel = SignInViewModel(auth, ProfileRepository(ProfileRemote(client)))
    }

    private fun own() =
        """{"handle":${handle?.let { "\"$it\"" }},"display_name":null,"bio":null,"public_profile":false,""" +
            """"show_games":false,"show_wishlist":false,"hidden":false}"""

    private fun ComposeUiTest.showSignUp(left: () -> Unit = {}) {
        build()
        val owner =
            object : NavigationEventDispatcherOwner {
                override val navigationEventDispatcher = dispatcher
            }
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                // Stands in for NavDisplay, which leaves the screen on Back.
                NavigationBackHandler(
                    state = rememberNavigationEventState(NavigationEventInfo.None),
                    onBackCompleted = { screenBacks++ },
                )
                HoldBackWhileConfirming(state, viewModel)
            }
            BraindanceTheme {
                SignInContent(
                    state = state,
                    actions = BoundSignInActions(viewModel, NoCredentials, NoLinks),
                    onBackButtonPressed = { if (!viewModel.back()) left() },
                )
            }
        }
        waitUntil(timeoutMillis = WAIT) { !viewModel.state.value.busy }
        viewModel.onEmailChanged("ann@example.com")
        viewModel.continueWithEmail()
        viewModel.show(SignInStage.EmailSignUp)
        waitForIdle()
    }

    private fun ComposeUiTest.fillAndSend(username: String) {
        onAllNodes(hasSetTextAction())[0].performTextInput(username)
        onAllNodes(hasSetTextAction())[1].performTextInput("a long enough passphrase")
        onNodeWithText("Create account").performClick()
        waitUntil(timeoutMillis = WAIT) { viewModel.state.value.stage is SignInStage.ConfirmEmail }
        waitForIdle()
        onNode(hasSetTextAction()).performTextInput("123456")
        onNodeWithText("Confirm").performClick()
    }

    @Test
    fun theFormAsksForTheUsernameAboveThePasswordWithAnAtSignScreenReadersSkip() =
        runComposeUiTest {
            showSignUp()

            onNodeWithText("Username").assertIsDisplayed()
            onNodeWithText("Password").assertIsDisplayed()
            onAllNodesWithText("@").assertCountEquals(0)
            onAllNodesWithText("Name").assertCountEquals(0)
            onAllNodesWithText("(optional)", substring = true).assertCountEquals(0)
            onNodeWithText("3 to 30 letters, numbers, or underscores. Your profile stays private until you turn it on.")
                .assertIsDisplayed()
        }

    @Test
    fun aRefusedUsernameShowsItsReasonTakesFocusAndKeepsThePasswordForTheNextPress() =
        runComposeUiTest {
            showSignUp()
            onAllNodes(hasSetTextAction())[0].performTextInput("ab")
            onAllNodes(hasSetTextAction())[1].performTextInput("a long enough passphrase")

            onNodeWithText("Create account").performClick()
            waitForIdle()

            onNodeWithText("Use 3 to 30 letters, numbers, or underscores.").assertIsDisplayed()
            onAllNodes(hasSetTextAction())[0].assertIsFocused()
            onNodeWithText("Create account").assertIsEnabled()
            assertEquals(emptyList(), requests, "nothing was sent")

            onAllNodes(hasSetTextAction())[0].performTextInput("c")
            waitForIdle()
            onAllNodesWithText("Use 3 to 30 letters, numbers, or underscores.").assertCountEquals(0)
            onNodeWithText("Create account").performClick()
            waitUntil(timeoutMillis = WAIT) { viewModel.state.value.stage is SignInStage.ConfirmEmail }

            assertTrue(START_BODY.matches(bodies.single()), "the address, the password, the flow's key, and no name")
        }

    @Test
    fun anEmptyUsernameAsksForOneAndBackOnTheUsernameStepLeavesAsNotNow() =
        runComposeUiTest {
            taken += "ann_plays"
            showSignUp()
            onAllNodes(hasSetTextAction())[1].performTextInput("a long enough passphrase")
            onNodeWithText("Create account").performClick()
            waitForIdle()
            onNodeWithText("Choose a username.").assertIsDisplayed()

            onAllNodes(hasSetTextAction())[0].performTextInput("ann_plays")
            onNodeWithText("Create account").performClick()
            waitUntil(timeoutMillis = WAIT) { viewModel.state.value.stage is SignInStage.ConfirmEmail }
            waitForIdle()
            onNode(hasSetTextAction()).performTextInput("123456")
            onNodeWithText("Confirm").performClick()
            waitUntil(timeoutMillis = WAIT) {
                viewModel.state.value.stage == SignInStage.ChooseUsername && !viewModel.state.value.busy
            }

            assertTrue(viewModel.back(), "Back on the username step is Not now")
            assertEquals(SignInStage.Done(newUser = true), viewModel.state.value.stage)
        }

    @Test
    fun aSignUpClaimsTheUsernameAfterTheCodeAndTheMenuNamesItAtOnce() =
        runComposeUiTest {
            var left = false
            showSignUp { left = true }

            fillAndSend("Ann_Plays")
            waitUntil(timeoutMillis = WAIT) { viewModel.state.value.stage == SignInStage.Done(newUser = true) }

            assertEquals(
                listOf("POST /v1/auth/email/sign-up", "POST /v1/auth/email/verify", "PATCH /v1/me/profile"),
                requests,
            )
            assertTrue(START_BODY.matches(bodies.first()), "the address, the password, the flow's key, and no name")
            val signUpKey = assertNotNull(START_BODY.find(bodies.first())).groupValues[1]
            assertEquals(
                """{"email":"ann@example.com","code":"123456","sign_up_key":"$signUpKey"}""",
                bodies[1],
                "the verify sends the key the start made",
            )
            assertEquals("""{"handle":"Ann_Plays"}""", bodies.last())
            assertEquals(
                "Ann_Plays",
                (auth.state.value as dev.vladleesi.braindanceapp.data.auth.AuthState.SignedIn).label,
            )
        }

    @Test
    fun aTakenNameAsksAgainWithFocusAndTheTypedNameThenSaveClaimsAnother() =
        runComposeUiTest {
            taken += "ann_plays"
            showSignUp()

            fillAndSend("ann_plays")
            waitUntil(timeoutMillis = WAIT) {
                viewModel.state.value.stage == SignInStage.ChooseUsername && !viewModel.state.value.busy
            }
            waitForIdle()

            onNodeWithText("Your account is ready. Choose a username, or do it later in Settings.").assertIsDisplayed()
            onNodeWithText("That username isn't available. Try another.").assertIsDisplayed()
            onNode(hasSetTextAction()).assertIsFocused()
            onNode(hasSetTextAction()).assertTextEquals("ann_plays")

            onNode(hasSetTextAction()).performTextInput("_2")
            onNodeWithText("Save").performClick()
            waitUntil(timeoutMillis = WAIT) { viewModel.state.value.stage == SignInStage.Done(newUser = true) }

            assertEquals("""{"handle":"ann_plays_2"}""", bodies.last())
            assertTrue("GET /v1/me/profile" in requests, "Save reads the profile first: $requests")
        }

    @Test
    fun theSystemsBackWaitsWhileTheCodeIsCheckedAndLeavesTheScreenOtherwise() =
        runComposeUiTest {
            verifyGate = CompletableDeferred()
            showSignUp()
            back.backCompleted()
            waitForIdle()
            assertEquals(1, screenBacks, "on the form Back leaves the screen")

            fillAndSend("ann_plays")
            waitUntil(timeoutMillis = WAIT) { "POST /v1/auth/email/verify" in requests }
            waitForIdle()
            back.backCompleted()
            waitForIdle()
            assertEquals(1, screenBacks, "the check goes on")

            verifyGate?.complete(Unit)
            waitUntil(timeoutMillis = WAIT) { viewModel.state.value.stage == SignInStage.Done(newUser = true) }
            assertEquals("ann_plays", handle)
        }

    @Test
    fun notNowLeavesSignedInWithNoSecondChange() =
        runComposeUiTest {
            taken += "ann_plays"
            showSignUp()
            fillAndSend("ann_plays")
            waitUntil(timeoutMillis = WAIT) {
                viewModel.state.value.stage == SignInStage.ChooseUsername && !viewModel.state.value.busy
            }
            waitForIdle()

            onNodeWithText("Not now").performClick()
            waitUntil(timeoutMillis = WAIT) { viewModel.state.value.stage == SignInStage.Done(newUser = true) }

            assertEquals(1, requests.count { it == "PATCH /v1/me/profile" })
        }

    private object NoCredentials : PlatformCredentials {
        override val nativeProviders: Set<NativeProvider> = emptySet()
        override val redirectProviders: Set<NativeProvider> = emptySet()
        override val supportsPasskeys = false

        override suspend fun credential(
            provider: NativeProvider,
            nonce: String,
        ): ProviderCredential = error("not used")

        override suspend fun getPasskey(optionsJson: String): String = error("not used")

        override suspend fun createPasskey(optionsJson: String): String = error("not used")

        override fun redirect(url: String) = Unit
    }

    private companion object {
        const val WAIT = 10_000L
        val START_BODY =
            Regex(
                """\{"email":"ann@example.com","password":"a long enough passphrase",""" +
                    """"sign_up_key":"([A-Za-z0-9_-]{43})"\}""",
            )
        const val SENT = """{"status":"sent","expires_in":600}"""
        const val TOKENS =
            """{"access_token":"tok-u1","expires_in":900,"session_id":"s","user_id":"u1","new_user":true}"""
        const val TAKEN = """{"error":{"code":"handle_taken","message":"m","request_id":"r"}}"""
        val NoLinks =
            ProjectLinks(
                shareLabel = Res.string.auth_continue,
                openRepository = {},
                share = {},
                openIgdb = {},
                openGamerPower = {},
                emailSupport = {},
                openPrivacyPolicy = {},
                openTerms = {},
                openLicenses = {},
                openAbout = {},
                openChangelog = {},
                openRoadmap = {},
            )
    }
}
