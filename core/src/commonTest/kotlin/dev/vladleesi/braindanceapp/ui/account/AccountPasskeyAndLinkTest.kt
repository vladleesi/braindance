// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AccountCache
import dev.vladleesi.braindanceapp.data.auth.AuthException
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.DeviceName
import dev.vladleesi.braindanceapp.data.auth.FixedClock
import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.TokenResponse
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.auth.BrowserAuthReturn
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Adding a passkey (waiting states, the new row, the device hint) and connecting a provider in the browser. */
class AccountPasskeyAndLinkTest : ViewModelTest() {
    private fun AccountViewModel.passkeyIds() = (state.value.load as AccountLoad.Loaded).passkeys.map { it.id }

    @Test
    fun addingAPasskeyWaitsInWordsThenSavesThenListsItAtOnceWithoutReloadingThePage() =
        runTest(dispatcher) {
            val setup = setup()
            val viewModel = setup.viewModel
            viewModel.load()
            advanceUntilIdle()
            val sheet = CompletableDeferred<String>()
            setup.calls.clear()

            viewModel.addPasskey { sheet.await() }
            assertEquals(PasskeyStep.Opening, viewModel.state.value.passkeyStep, "from the press")
            assertTrue(viewModel.state.value.busy, "buttons are disabled")
            runCurrent()
            assertEquals(PasskeyStep.Opening, viewModel.state.value.passkeyStep, "while the sheet is open")

            sheet.complete("{}")
            runCurrent()
            assertEquals(setup.verify.isActive, true)
            assertEquals(PasskeyStep.Saving, viewModel.state.value.passkeyStep, "until the backend verified it")

            setup.verify.complete(Unit)
            advanceUntilIdle()

            assertEquals(PasskeyStep.Idle, viewModel.state.value.passkeyStep)
            assertFalse(viewModel.state.value.busy)
            assertEquals(listOf("new-1", "p1"), viewModel.passkeyIds(), "newest first")
            assertEquals(2, (viewModel.state.value.load as AccountLoad.Loaded).account.passkeys)
            assertEquals(listOf("new-1"), viewModel.state.value.devicePasskeyIds)
            assertTrue(
                setup.calls.none { it == "GET /v1/me" || it == "GET /v1/me/passkeys" },
                "no reload: ${setup.calls}",
            )
            assertEquals(
                listOf("new-1", "p1"),
                setup.repository
                    .cachedAccount()
                    ?.passkeys
                    ?.map { it.id },
            )
            assertEquals(
                2,
                setup.repository
                    .cachedAccount()
                    ?.account
                    ?.passkeys,
            )
        }

    @Test
    fun aSecondPressWhileOneRunsStartsNoSecondCeremony() =
        runTest(dispatcher) {
            val setup = setup()
            val viewModel = setup.viewModel
            viewModel.load()
            advanceUntilIdle()
            val sheet = CompletableDeferred<String>()
            var ceremonies = 0

            viewModel.addPasskey {
                ceremonies++
                sheet.await()
            }
            viewModel.addPasskey { ceremonies++.toString() }
            runCurrent()

            assertEquals(1, ceremonies)
        }

    @Test
    fun closingTheSheetReturnsToIdleWithNoMessageAndNoPasskey() =
        runTest(dispatcher) {
            val setup = setup()
            val viewModel = setup.viewModel
            viewModel.load()
            advanceUntilIdle()

            viewModel.addPasskey { throw AuthException(AuthProblem.Cancelled) }
            advanceUntilIdle()

            assertEquals(PasskeyStep.Idle, viewModel.state.value.passkeyStep)
            assertNull(viewModel.state.value.problem)
            assertFalse(viewModel.state.value.busy)
            assertEquals(listOf("p1"), viewModel.passkeyIds())
            assertEquals(emptyList(), viewModel.state.value.devicePasskeyIds)
        }

    @Test
    fun aPasskeyTheDeviceCouldNotSaveShowsItsProblemAndReturnsToIdle() =
        runTest(dispatcher) {
            val setup = setup()
            val viewModel = setup.viewModel
            viewModel.load()
            advanceUntilIdle()
            val problem = AuthProblem.PasskeyNotSaved(AuthProblem.PasskeyNotSaved.Reason.ScreenLock, "NoCreateOption")

            viewModel.addPasskey { throw AuthException(problem) }
            advanceUntilIdle()

            assertEquals(problem, viewModel.state.value.problem)
            assertEquals(PasskeyStep.Idle, viewModel.state.value.passkeyStep)
            assertFalse(viewModel.state.value.busy)
            assertEquals(listOf("p1"), viewModel.passkeyIds())
        }

    @Test
    fun connectingGoogleShowsAGoogleSheetFailureAndAClosedSheetOnAndroidButNotACancel() =
        runTest(dispatcher) {
            val viewModel = setup().viewModel
            viewModel.load()
            advanceUntilIdle()

            viewModel.link(NativeProvider.Google) { throw AuthException(AuthProblem.GoogleFailed("NoCredential")) }
            advanceUntilIdle()
            assertEquals(AuthProblem.GoogleFailed("NoCredential"), viewModel.state.value.problem)

            viewModel.link(NativeProvider.Google) { throw AuthException(AuthProblem.GoogleClosed) }
            advanceUntilIdle()
            assertEquals(AuthProblem.GoogleClosed, viewModel.state.value.problem)

            viewModel.link(NativeProvider.Google) { throw AuthException(AuthProblem.Cancelled) }
            advanceUntilIdle()
            assertNull(viewModel.state.value.problem, "a cancel clears the old message and shows none of its own")
        }

    @Test
    fun aDeviceThatAlreadyHoldsOneHidesAddAndLabelsTheOnlyListedPasskey() =
        runTest(dispatcher) {
            val setup = setup()
            val viewModel = setup.viewModel
            viewModel.load()
            advanceUntilIdle()

            viewModel.addPasskey { throw AuthException(AuthProblem.PasskeyExists) }
            advanceUntilIdle()

            assertEquals(AuthProblem.PasskeyExists, viewModel.state.value.problem)
            assertEquals(listOf("p1"), viewModel.state.value.devicePasskeyIds)
            assertEquals(PasskeyStep.Idle, viewModel.state.value.passkeyStep)
        }

    @Test
    fun aFailedVerifyKeepsThePageShowsTheProblemAndInsertsNothing() =
        runTest(dispatcher) {
            val setup = setup(verifyStatus = HttpStatusCode.BadRequest)
            val viewModel = setup.viewModel
            viewModel.load()
            advanceUntilIdle()

            viewModel.addPasskey { "{}" }
            setup.verify.complete(Unit)
            advanceUntilIdle()

            assertEquals(AuthProblem.PasskeyRejected, viewModel.state.value.problem)
            assertEquals(listOf("p1"), viewModel.passkeyIds())
            assertEquals(emptyList(), viewModel.state.value.devicePasskeyIds)
            assertEquals(PasskeyStep.Idle, viewModel.state.value.passkeyStep)
            assertIs<AccountLoad.Loaded>(viewModel.state.value.load)
        }

    @Test
    fun removingTheRememberedPasskeyOffersAddAgain() =
        runTest(dispatcher) {
            val setup = setup()
            val viewModel = setup.viewModel
            viewModel.load()
            advanceUntilIdle()
            viewModel.addPasskey { throw AuthException(AuthProblem.PasskeyExists) }
            advanceUntilIdle()
            assertEquals(listOf("p1"), viewModel.state.value.devicePasskeyIds)

            viewModel.removePasskey("p1")
            advanceUntilIdle()

            assertEquals(emptyList(), viewModel.state.value.devicePasskeyIds)
        }

    @Test
    fun theHintIsNotOfferedToAnotherUserOnTheSameDevice() =
        runTest(dispatcher) {
            val setup = setup()
            setup.repository.rememberDevicePasskeys(listOf("p1"))

            setup.session.signedIn(TokenResponse("a", 900, "r", "s", "other"))

            assertEquals(emptyList(), AccountViewModel(setup.repository).state.value.devicePasskeyIds)
        }

    // Connecting a provider in the browser

    @Test
    fun connectGoesToTheProviderPageAndTheScreenStaysBusy() =
        runTest(dispatcher) {
            val setup = setup()
            val viewModel = setup.viewModel
            viewModel.load()
            advanceUntilIdle()
            val redirects = mutableListOf<String>()

            viewModel.linkInBrowser(NativeProvider.Google, "/account") { redirects += it }
            advanceUntilIdle()

            assertEquals(listOf(AUTHORIZATION_URL), redirects)
            assertTrue(viewModel.state.value.busy, "nothing else starts while the page leaves")
            assertTrue(setup.calls.contains("POST /v1/me/identities/google/link/start"))
            assertEquals(1, setup.calls.count { it == "GET /v1/me" }, "the page is not read again")
        }

    @Test
    fun backFromTheProviderShownFromTheBrowserCacheTakesActionsAgain() =
        runTest(dispatcher) {
            val setup = setup()
            val viewModel = setup.viewModel
            viewModel.load()
            advanceUntilIdle()
            val redirects = mutableListOf<String>()
            viewModel.linkInBrowser(NativeProvider.Google, "/account") { redirects += it }
            advanceUntilIdle()
            assertTrue(viewModel.state.value.busy)

            viewModel.pageRestored()

            assertFalse(viewModel.state.value.busy, "the page never left, so it is not waiting any more")
            viewModel.linkInBrowser(NativeProvider.Google, "/account") { redirects += it }
            advanceUntilIdle()
            assertEquals(2, redirects.size, "Connect works a second time")
            assertTrue(viewModel.state.value.busy)
        }

    @Test
    fun aPageThatWasNeverLeavingIgnoresARestore() =
        runTest(dispatcher) {
            val viewModel = setup().viewModel
            viewModel.load()
            advanceUntilIdle()
            viewModel.showPanel(AccountPanel.ConfirmDelete)

            viewModel.pageRestored()

            assertEquals(AccountPanel.ConfirmDelete, viewModel.state.value.panel)
            assertFalse(viewModel.state.value.busy)
        }

    @Test
    fun aPasskeysReadThatFailedWithNoEarlierListIsSaidSoAndOffersNoAdd() =
        runTest(dispatcher) {
            val setup = setup(passkeysStatus = HttpStatusCode.ServiceUnavailable)
            val viewModel = setup.viewModel
            viewModel.load()
            advanceUntilIdle()

            val loaded = viewModel.state.value.load as AccountLoad.Loaded
            assertTrue(loaded.passkeysUnread)

            setup.passkeysStatus = HttpStatusCode.OK
            viewModel.load()
            advanceUntilIdle()
            assertFalse((viewModel.state.value.load as AccountLoad.Loaded).passkeysUnread, "Try again reads it")
            assertEquals(listOf("p1"), viewModel.passkeyIds())
        }

    @Test
    fun aStepUpDemandAsksFirstThenSendsThePageAfterwards() =
        runTest(dispatcher) {
            val setup = setup(stepUpNeeded = true)
            val viewModel = setup.viewModel
            viewModel.load()
            advanceUntilIdle()
            val redirects = mutableListOf<String>()

            viewModel.linkInBrowser(NativeProvider.Google, "/account") { redirects += it }
            advanceUntilIdle()
            assertEquals(AccountPanel.StepUp(withAuthenticator = false), viewModel.state.value.panel)
            assertEquals(emptyList(), redirects)

            viewModel.stepUpWithCode("123456")
            advanceUntilIdle()

            assertEquals(listOf(AUTHORIZATION_URL), redirects)
            assertNull(viewModel.state.value.panel)
            assertEquals(2, setup.calls.count { it == "POST /v1/me/identities/google/link/start" })
            assertEquals(1, setup.calls.count { it == "GET /v1/me" }, "no reload as the page leaves")
        }

    @Test
    fun anAddressThatIsNotAProviderPageIsNeverFollowed() =
        runTest(dispatcher) {
            val setup = setup(authorizationUrl = "https://evil.example/login")
            val viewModel = setup.viewModel
            viewModel.load()
            advanceUntilIdle()
            val redirects = mutableListOf<String>()

            viewModel.linkInBrowser(NativeProvider.Google, "/account") { redirects += it }
            advanceUntilIdle()

            assertEquals(emptyList(), redirects)
            assertEquals(AuthProblem.Unexpected, viewModel.state.value.problem)
            assertFalse(viewModel.state.value.busy, "the person can try again")
        }

    @Test
    fun aFailedStartShowsTheProblemAndStaysOnThePage() =
        runTest(dispatcher) {
            val setup = setup(linkStartStatus = HttpStatusCode.ServiceUnavailable)
            val viewModel = setup.viewModel
            viewModel.load()
            advanceUntilIdle()

            viewModel.linkInBrowser(NativeProvider.Google, "/account") { error("must not redirect") }
            advanceUntilIdle()

            assertEquals(AuthProblem.Unavailable, viewModel.state.value.problem)
            assertFalse(viewModel.state.value.busy)
            assertIs<AccountLoad.Loaded>(viewModel.state.value.load)
        }

    @Test
    fun comingBackConnectedShowsANoticeAndAProviderAlreadyUsedShowsItsMessage() =
        runTest(dispatcher) {
            val viewModel = setup().viewModel

            viewModel.showLinkReturn(BrowserAuthReturn.AccountReturn.Linked("google"))
            assertEquals(AccountNotice.ProviderConnected, viewModel.state.value.notice)

            viewModel.showLinkReturn(BrowserAuthReturn.AccountReturn.LinkFailed(AuthProblem.IdentityInUse))
            assertEquals(AuthProblem.IdentityInUse, viewModel.state.value.problem)

            viewModel.showLinkReturn(BrowserAuthReturn.AccountReturn.LinkFailed(AuthProblem.Cancelled))
            assertNull(viewModel.state.value.problem, "turning the provider down is not a problem")
        }

    @Test
    fun theNoticeFromTheReturnSurvivesTheFirstLoad() =
        runTest(dispatcher) {
            val viewModel = setup().viewModel

            viewModel.showLinkReturn(BrowserAuthReturn.AccountReturn.LinkFailed(AuthProblem.IdentityInUse))
            viewModel.load()
            advanceUntilIdle()

            assertEquals(AuthProblem.IdentityInUse, viewModel.state.value.problem)
            assertIs<AccountLoad.Loaded>(viewModel.state.value.load)
        }

    private class Setup(
        val repository: AuthRepository,
        val session: SessionManager,
        val viewModel: AccountViewModel,
        val calls: MutableList<String>,
        /** Held until a test completes it: the backend's answer to the passkey verify. */
        val verify: CompletableDeferred<Unit>,
    ) {
        var passkeysStatus: HttpStatusCode = HttpStatusCode.OK
    }

    private suspend fun TestScope.setup(
        verifyStatus: HttpStatusCode = HttpStatusCode.Created,
        stepUpNeeded: Boolean = false,
        authorizationUrl: String = AUTHORIZATION_URL,
        linkStartStatus: HttpStatusCode = HttpStatusCode.OK,
        passkeysStatus: HttpStatusCode = HttpStatusCode.OK,
    ): Setup {
        lateinit var session: SessionManager
        lateinit var holder: Setup
        val calls = mutableListOf<String>()
        val verify = CompletableDeferred<Unit>()
        var steppedUp = !stepUpNeeded
        val client =
            mockBackendClient(dispatcher, auth = { tokens = { session } }) { request ->
                val path = request.url.encodedPath
                calls += "${request.method.value} $path"
                when {
                    path == "/v1/me" -> respondJson(ME)
                    path == "/v1/auth/nonce" -> respondJson("""{"nonce":"n","expires_in":300}""")
                    path == "/v1/me/sessions" -> respondJson("[]")
                    path == "/v1/me/passkeys" ->
                        if (holder.passkeysStatus == HttpStatusCode.OK) {
                            respondJson(PASSKEYS)
                        } else {
                            respondJson(ERROR_UNAVAILABLE, holder.passkeysStatus)
                        }
                    path == "/v1/me/passkeys/register/options" -> respondJson(PASSKEY_OPTIONS)
                    path == "/v1/me/passkeys/register/verify" -> {
                        verify.await()
                        if (verifyStatus == HttpStatusCode.Created) {
                            respondJson(NEW_PASSKEY, verifyStatus)
                        } else {
                            respondJson(ERROR_REJECTED, verifyStatus)
                        }
                    }
                    path == "/v1/me/mfa/verify" -> {
                        steppedUp = true
                        respondJson("", HttpStatusCode.NoContent)
                    }
                    path == "/v1/me/identities/google/link/start" ->
                        when {
                            !steppedUp -> respondJson(ERROR_REAUTH, HttpStatusCode.Unauthorized)
                            linkStartStatus != HttpStatusCode.OK -> respondJson(ERROR_UNAVAILABLE, linkStartStatus)
                            else -> respondJson("""{"authorization_url":"$authorizationUrl"}""")
                        }
                    request.method == HttpMethod.Delete -> respondJson("", HttpStatusCode.NoContent)
                    else -> respondJson(ERROR_NOT_FOUND, HttpStatusCode.NotFound)
                }
            }
        val remote = AuthRemote(client)
        val cache = AccountCache()
        session =
            SessionManager(
                remote,
                MemoryTokenStore(),
                clock = FixedClock(Instant.fromEpochSeconds(NOW)),
                onEnded = cache::clear,
            )
        session.signedIn(TokenResponse("a", 900, "r", "s", "u"))
        val repository = AuthRepository(remote, session, DeviceName { null }, cache, analytics = noAnalytics)
        holder = Setup(repository, session, AccountViewModel(repository), calls, verify)
        holder.passkeysStatus = passkeysStatus
        return holder
    }

    private companion object {
        const val NOW = 1_800_000_000L
        const val AUTHORIZATION_URL = "https://accounts.google.com/o/oauth2/v2/auth?state=abc"
        const val PASSKEY_OPTIONS = """{"request_id":"r","public_key":{"challenge":"AAAA"}}"""
        const val ME =
            """{"id":"u","created_at":"2026-12-01T00:00:00Z","identities":[],""" +
                """"second_factors":{"authenticator_app":false,"recovery_codes_left":0,"passkeys":1}}"""
        const val PASSKEYS = """[{"id":"p1","name":"Phone","created_at":"2026-12-01T00:00:00Z"}]"""
        const val NEW_PASSKEY = """{"id":"new-1","name":"Chrome on macOS","created_at":"2026-12-05T00:00:00Z"}"""
        const val ERROR_REAUTH =
            """{"error":{"code":"reauthentication_required","message":"m","request_id":"x"}}"""
        const val ERROR_REJECTED = """{"error":{"code":"passkey_rejected","message":"m","request_id":"x"}}"""
        const val ERROR_UNAVAILABLE = """{"error":{"code":"unavailable","message":"m","request_id":"x"}}"""
        const val ERROR_NOT_FOUND = """{"error":{"code":"not_found","message":"m","request_id":"x"}}"""
    }
}
