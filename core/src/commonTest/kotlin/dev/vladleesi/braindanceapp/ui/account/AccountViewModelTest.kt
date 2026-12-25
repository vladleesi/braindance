// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import dev.vladleesi.braindanceapp.data.auth.AccountCache
import dev.vladleesi.braindanceapp.data.auth.AuthException
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.DeviceName
import dev.vladleesi.braindanceapp.data.auth.FixedClock
import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.TokenResponse
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class AccountViewModelTest : ViewModelTest() {
    @Test
    fun aStepUpDemandAsksForASecondFactorThenFinishesTheChange() =
        runTest(dispatcher) {
            var steppedUp = false
            val calls = mutableListOf<String>()
            lateinit var session: SessionManager
            val client =
                mockBackendClient(dispatcher, auth = { tokens = { session } }) { request ->
                    val path = request.url.encodedPath
                    calls += "${request.method.value} $path"
                    when (path) {
                        "/v1/me/mfa/recovery-codes" ->
                            if (steppedUp) {
                                respondJson("""{"recovery_codes":["AAAA-BBBB-CCCC-DDDD"]}""")
                            } else {
                                respondJson(ERROR_STEP_UP, HttpStatusCode.Unauthorized)
                            }
                        "/v1/me/mfa/verify" -> {
                            steppedUp = true
                            respondJson("", HttpStatusCode.NoContent)
                        }
                        else -> respondJson(ERROR_NOT_FOUND, HttpStatusCode.NotFound)
                    }
                }
            val remote = AuthRemote(client)
            session =
                SessionManager(
                    remote,
                    MemoryTokenStore(),
                    clock = FixedClock(Instant.fromEpochSeconds(1_800_000_000)),
                    revokeScope =
                        CoroutineScope(
                            SupervisorJob() + dispatcher,
                        ),
                )
            session.signedIn(TokenResponse("a", 900, "r", "s", "u"))
            val viewModel =
                AccountViewModel(
                    AuthRepository(
                        remote,
                        session,
                        DeviceName { null },
                    ),
                )

            viewModel.newRecoveryCodes()
            advanceUntilIdle()
            assertEquals(AccountPanel.StepUp(withAuthenticator = true), viewModel.state.value.panel)

            viewModel.stepUpWithCode("123456")
            advanceUntilIdle()

            assertEquals(AccountPanel.RecoveryCodes(listOf("AAAA-BBBB-CCCC-DDDD")), viewModel.state.value.panel)
            assertEquals(
                2,
                calls.count { it == "POST /v1/me/mfa/recovery-codes" },
                "the change ran again after the step-up",
            )
            assertIs<AccountLoad>(viewModel.state.value.load)
        }

    @Test
    fun revokingADeviceDropsItFromTheListWithoutLoadingAgain() =
        runTest(dispatcher) {
            val calls = mutableListOf<String>()
            val viewModel = viewModel(calls)
            viewModel.load()
            advanceUntilIdle()
            assertEquals(listOf("s1", "s2"), (viewModel.state.value.load as AccountLoad.Loaded).sessions.map { it.id })
            calls.clear()

            viewModel.revokeSession("s2")
            advanceUntilIdle()

            assertEquals(listOf("DELETE /v1/me/sessions/s2"), calls, "the page is not fetched again")
            assertEquals(listOf("s1"), (viewModel.state.value.load as AccountLoad.Loaded).sessions.map { it.id })
            assertNull(viewModel.state.value.problem)
        }

    @Test
    fun aChangeReloadsInTheBackgroundAndKeepsThePageOnScreen() =
        runTest(dispatcher) {
            val viewModel = viewModel(mutableListOf())
            viewModel.load()
            advanceUntilIdle()
            val seen = mutableListOf<AccountLoad>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.state.collect { seen += it.load }
            }

            viewModel.removePasskey("p1")
            advanceUntilIdle()

            assertTrue(seen.isNotEmpty() && seen.all { it is AccountLoad.Loaded }, "no placeholder in between: $seen")
        }

    @Test
    fun aSessionEndedElsewhereLeavesWithoutAskingForTheAccount() =
        runTest(dispatcher) {
            val calls = mutableListOf<String>()
            // The access token is already stale, so the first call has to refresh, and the backend refuses it.
            val viewModel = viewModel(calls, accessExpiresIn = 0, refreshRefused = true)

            viewModel.load()
            advanceUntilIdle()

            assertTrue(viewModel.state.value.signedOut)
            assertEquals(AccountLoad.Failed(AuthProblem.SessionEnded), viewModel.state.value.load)
            assertEquals(listOf("POST /v1/auth/refresh"), calls, "no account request goes out without a session")
        }

    @Test
    fun aFailedBackgroundReloadKeepsThePageAndReportsTheProblem() =
        runTest(dispatcher) {
            val calls = mutableListOf<String>()
            val viewModel = viewModel(calls, accountFailsAfterFirstLoad = true)
            viewModel.load()
            advanceUntilIdle()

            viewModel.removePasskey("p1")
            advanceUntilIdle()

            assertIs<AccountLoad.Loaded>(viewModel.state.value.load)
            assertEquals(AuthProblem.Unavailable, viewModel.state.value.problem)
        }

    @Test
    fun aDeviceThatWasAlreadySignedOutCountsAsDone() =
        runTest(dispatcher) {
            val viewModel = viewModel(mutableListOf(), deleteStatus = HttpStatusCode.NotFound)
            viewModel.load()
            advanceUntilIdle()

            viewModel.revokeSession("s2")
            advanceUntilIdle()

            assertEquals(listOf("s1"), (viewModel.state.value.load as AccountLoad.Loaded).sessions.map { it.id })
            assertNull(viewModel.state.value.problem, "nothing to report: the device is signed out either way")
        }

    @Test
    fun aFailedSignOutOfADeviceKeepsItAndReadsThePageAgain() =
        runTest(dispatcher) {
            val calls = mutableListOf<String>()
            val viewModel = viewModel(calls, deleteStatus = HttpStatusCode.ServiceUnavailable)
            viewModel.load()
            advanceUntilIdle()
            calls.clear()

            viewModel.revokeSession("s2")
            advanceUntilIdle()

            assertEquals(listOf("s1", "s2"), (viewModel.state.value.load as AccountLoad.Loaded).sessions.map { it.id })
            assertEquals(AuthProblem.Unavailable, viewModel.state.value.problem)
            assertTrue("GET /v1/me" in calls, "what the page shows may be stale after a failure")
        }

    @Test
    fun tappingSignOutTwiceSignsOutOnce() =
        runTest(dispatcher) {
            val calls = mutableListOf<String>()
            val viewModel = viewModel(calls)
            viewModel.load()
            advanceUntilIdle()
            calls.clear()

            viewModel.revokeSession("s2")
            viewModel.revokeSession("s2")
            advanceUntilIdle()

            assertEquals(1, calls.count { it == "DELETE /v1/me/sessions/s2" })
        }

    @Test
    fun theWholeAccountIsGoneWhenTheBackendSaysSoOnReload() =
        runTest(dispatcher) {
            val viewModel = viewModel(mutableListOf(), accountStatus = HttpStatusCode.Unauthorized)

            viewModel.load()
            advanceUntilIdle()

            assertTrue(viewModel.state.value.signedOut)
        }

    @Test
    fun theAccountOpensAtOnceFromWhatWasReadLastTimeThenReadsAgainWithoutPlaceholders() =
        runTest(dispatcher) {
            val calls = mutableListOf<String>()
            val repository = repository(calls)
            AccountViewModel(repository).also {
                it.load()
                advanceUntilIdle()
            }
            calls.clear()

            val viewModel = AccountViewModel(repository)
            assertIs<AccountLoad.Loaded>(viewModel.state.value.load, "first frame: the page, not a placeholder")
            val seen = mutableListOf<AccountLoad>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.state.collect { seen += it.load }
            }

            viewModel.load()
            advanceUntilIdle()

            assertTrue(seen.all { it is AccountLoad.Loaded }, "no placeholder while it reads again: $seen")
            assertTrue("GET /v1/me" in calls, "the page is read again to catch changes made elsewhere")
        }

    @Test
    fun aFirstVisitWithNothingCachedShowsPlaceholders() =
        runTest(dispatcher) {
            val viewModel = AccountViewModel(repository(mutableListOf()))

            assertEquals(AccountLoad.Loading, viewModel.state.value.load)
        }

    @Test
    fun theCachedPageIsNotOfferedAfterTheSessionEnds() =
        runTest(dispatcher) {
            val repository = repository(mutableListOf())
            AccountViewModel(repository).also {
                it.load()
                advanceUntilIdle()
            }

            repository.signOut()

            assertEquals(AccountLoad.Loading, AccountViewModel(repository).state.value.load)
        }

    @Test
    fun aRetryAfterAFailedFirstLoadShowsPlaceholdersAgain() =
        runTest(dispatcher) {
            val viewModel =
                AccountViewModel(repository(mutableListOf(), accountStatus = HttpStatusCode.ServiceUnavailable))
            viewModel.load()
            advanceUntilIdle()
            assertIs<AccountLoad.Failed>(viewModel.state.value.load)

            val seen = mutableListOf<AccountLoad>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.state.collect { seen += it.load }
            }
            viewModel.load()
            advanceUntilIdle()

            assertTrue(AccountLoad.Loading in seen, "a failed page has nothing to keep on screen: $seen")
        }

    @Test
    fun aDeviceThatAlreadyHoldsAPasskeySaysSoAndADismissedDialogSaysNothing() =
        runTest(dispatcher) {
            val calls = mutableListOf<String>()
            val viewModel = viewModel(calls)
            viewModel.load()
            advanceUntilIdle()

            viewModel.addPasskey { throw AuthException(AuthProblem.PasskeyExists) }
            advanceUntilIdle()
            assertEquals(AuthProblem.PasskeyExists, viewModel.state.value.problem)
            assertFalse(viewModel.state.value.busy, "the page takes the next action")

            viewModel.addPasskey { throw AuthException(AuthProblem.Cancelled) }
            advanceUntilIdle()
            assertNull(viewModel.state.value.problem, "closing the dialog is not a problem")
            assertFalse(viewModel.state.value.busy)
            assertTrue(calls.none { it == "POST /v1/me/passkeys/register/verify" }, "nothing was registered: $calls")
        }

    @Test
    fun askingForNewRecoveryCodesSendsNothingUntilConfirmed() =
        runTest(dispatcher) {
            val calls = mutableListOf<String>()
            val viewModel = recoveryViewModel(calls)

            viewModel.showPanel(AccountPanel.ConfirmNewRecoveryCodes)
            advanceUntilIdle()
            assertEquals(AccountPanel.ConfirmNewRecoveryCodes, viewModel.state.value.panel)
            assertTrue(calls.none { it == RECOVERY_CALL }, "opening the question asks for nothing: $calls")

            viewModel.dismissPanel()
            advanceUntilIdle()
            assertNull(viewModel.state.value.panel)
            assertTrue(calls.none { it == RECOVERY_CALL }, "Cancel and Back ask for nothing: $calls")
        }

    @Test
    fun confirmingTwiceAtOnceGetsOneSetOfCodes() =
        runTest(dispatcher) {
            val calls = mutableListOf<String>()
            val viewModel = recoveryViewModel(calls)
            viewModel.showPanel(AccountPanel.ConfirmNewRecoveryCodes)

            viewModel.newRecoveryCodes()
            viewModel.newRecoveryCodes()
            advanceUntilIdle()

            assertEquals(1, calls.count { it == RECOVERY_CALL }, "the second tap found it busy")
            assertEquals(AccountPanel.RecoveryCodes(listOf("AAAA-BBBB-CCCC-DDDD")), viewModel.state.value.panel)
            assertFalse(viewModel.state.value.busy)
        }

    @Test
    fun aFailedConfirmKeepsTheQuestionAndSaysWhy() =
        runTest(dispatcher) {
            val viewModel = recoveryViewModel(mutableListOf(), codesStatus = HttpStatusCode.ServiceUnavailable)
            viewModel.showPanel(AccountPanel.ConfirmNewRecoveryCodes)

            viewModel.newRecoveryCodes()
            advanceUntilIdle()

            assertEquals(AccountPanel.ConfirmNewRecoveryCodes, viewModel.state.value.panel)
            assertEquals(AuthProblem.Unavailable, viewModel.state.value.problem)
            assertFalse(viewModel.state.value.busy, "it can be tried again")
        }

    @Test
    fun cancellingTheStepUpAfterConfirmingCreatesNoCodes() =
        runTest(dispatcher) {
            val calls = mutableListOf<String>()
            val viewModel = recoveryViewModel(calls, stepUpNeeded = true)
            viewModel.showPanel(AccountPanel.ConfirmNewRecoveryCodes)

            viewModel.newRecoveryCodes()
            advanceUntilIdle()
            assertEquals(AccountPanel.StepUp(withAuthenticator = true), viewModel.state.value.panel)

            viewModel.dismissPanel()
            advanceUntilIdle()

            assertNull(viewModel.state.value.panel)
            assertEquals(1, calls.count { it == RECOVERY_CALL }, "only the refused request: $calls")
            assertEquals(null, viewModel.state.value.notice)
        }

    @Test
    fun confirmingThenSteppingUpGetsTheCodesOnTheSecondTry() =
        runTest(dispatcher) {
            val calls = mutableListOf<String>()
            val viewModel = recoveryViewModel(calls, stepUpNeeded = true)
            viewModel.showPanel(AccountPanel.ConfirmNewRecoveryCodes)
            viewModel.newRecoveryCodes()
            advanceUntilIdle()

            viewModel.stepUpWithCode("123456")
            advanceUntilIdle()

            assertEquals(AccountPanel.RecoveryCodes(listOf("AAAA-BBBB-CCCC-DDDD")), viewModel.state.value.panel)
            assertEquals(2, calls.count { it == RECOVERY_CALL })
        }

    @Test
    fun aPasskeyTheBackendCannotVerifyAtStepUpIsAPasskeyProblemAndTheStepUpStays() =
        runTest(dispatcher) {
            val viewModel = recoveryViewModel(mutableListOf(), stepUpNeeded = true, stepUpAnswersWrong = true)
            viewModel.newRecoveryCodes()
            advanceUntilIdle()

            viewModel.stepUpWithPasskey { "{}" }
            advanceUntilIdle()

            assertEquals(AuthProblem.PasskeyRejected, viewModel.state.value.problem)
            assertEquals(AccountPanel.StepUp(withAuthenticator = true), viewModel.state.value.panel)
            assertFalse(viewModel.state.value.busy)

            viewModel.stepUpWithCode("123456")
            advanceUntilIdle()
            assertEquals(AuthProblem.InvalidCode, viewModel.state.value.problem, "a wrong code is still a wrong code")
        }

    /**
     * A logout the server refuses must not crash the app, on the web as on the phones. The device has forgotten the
     * session by then, so the page leaves as it does after any sign-out. Here the view model has no outbox, as on the
     * web: there is no gate, and the call is made as before.
     */
    @Test
    fun aRefusedSignOutStillLeaves() =
        runTest(dispatcher) {
            listOf(
                HttpStatusCode.BadRequest,
                HttpStatusCode.Unauthorized,
                HttpStatusCode.Forbidden,
                HttpStatusCode.TooManyRequests,
            ).forEach { status ->
                val calls = mutableListOf<String>()
                val viewModel = viewModel(calls, logoutStatus = status)

                viewModel.signOut()
                advanceUntilIdle()

                assertTrue("POST /v1/auth/logout" in calls, "$status: the logout was asked for")
                assertTrue(viewModel.state.value.signedOut, "$status: the page leaves")
                assertFalse(viewModel.state.value.busy, "$status")
                assertNull(viewModel.state.value.signOutGate, "$status: the web never shows a gate")
            }
        }

    /** A signed-in account whose recovery codes can be replaced, with the step-up and failures the test asks for. */
    private suspend fun TestScope.recoveryViewModel(
        calls: MutableList<String>,
        stepUpNeeded: Boolean = false,
        stepUpAnswersWrong: Boolean = false,
        codesStatus: HttpStatusCode = HttpStatusCode.OK,
    ): AccountViewModel {
        lateinit var session: SessionManager
        var steppedUp = !stepUpNeeded
        val client =
            mockBackendClient(dispatcher, auth = { tokens = { session } }) { request ->
                val path = request.url.encodedPath
                calls += "${request.method.value} $path"
                when (path) {
                    "/v1/me/mfa/recovery-codes" ->
                        when {
                            !steppedUp -> respondJson(ERROR_STEP_UP, HttpStatusCode.Unauthorized)
                            codesStatus != HttpStatusCode.OK -> respondJson(ERROR_UNAVAILABLE, codesStatus)
                            else -> respondJson("""{"recovery_codes":["AAAA-BBBB-CCCC-DDDD"]}""")
                        }
                    "/v1/me/mfa/passkey/options" -> respondJson(PASSKEY_OPTIONS)
                    "/v1/me/mfa/verify" ->
                        if (stepUpAnswersWrong) {
                            respondJson(ERROR_INVALID_CODE, HttpStatusCode.Unauthorized)
                        } else {
                            steppedUp = true
                            respondJson("", HttpStatusCode.NoContent)
                        }
                    "/v1/me" -> respondJson(ME)
                    "/v1/me/sessions" -> respondJson(SESSIONS)
                    "/v1/me/passkeys" -> respondJson(PASSKEYS)
                    else -> respondJson(ERROR_NOT_FOUND, HttpStatusCode.NotFound)
                }
            }
        val remote = AuthRemote(client)
        session =
            SessionManager(
                remote,
                MemoryTokenStore(),
                clock = FixedClock(Instant.fromEpochSeconds(NOW)),
                revokeScope =
                    CoroutineScope(
                        SupervisorJob() + dispatcher,
                    ),
            )
        session.signedIn(TokenResponse("a", 900, "r", "s", "u"))
        return AccountViewModel(
            AuthRepository(
                remote,
                session,
                DeviceName { null },
            ),
        )
    }

    private suspend fun TestScope.repository(
        calls: MutableList<String>,
        accountStatus: HttpStatusCode = HttpStatusCode.OK,
    ): AuthRepository {
        lateinit var session: SessionManager
        val cache = AccountCache()
        val client =
            mockBackendClient(dispatcher, auth = { tokens = { session } }) { request ->
                val path = request.url.encodedPath
                calls += "${request.method.value} $path"
                when (path) {
                    "/v1/me" ->
                        if (accountStatus ==
                            HttpStatusCode.OK
                        ) {
                            respondJson(ME)
                        } else {
                            respondJson(ERROR_UNAVAILABLE, accountStatus)
                        }
                    "/v1/me/sessions" -> respondJson(SESSIONS)
                    "/v1/me/passkeys" -> respondJson(PASSKEYS)
                    "/v1/auth/logout" -> respondJson("", HttpStatusCode.NoContent)
                    else -> respondJson(ERROR_NOT_FOUND, HttpStatusCode.NotFound)
                }
            }
        val remote = AuthRemote(client)
        session =
            SessionManager(
                remote,
                MemoryTokenStore(),
                clock = FixedClock(Instant.fromEpochSeconds(NOW)),
                onEnded = cache::clear,
                revokeScope = CoroutineScope(SupervisorJob() + dispatcher),
            )
        session.signedIn(TokenResponse("a", 900, "r", "s", "u"))
        return AuthRepository(
            remote,
            session,
            DeviceName { null },
            cache,
        )
    }

    private suspend fun TestScope.viewModel(
        calls: MutableList<String>,
        accessExpiresIn: Long = 900,
        refreshRefused: Boolean = false,
        accountFailsAfterFirstLoad: Boolean = false,
        deleteStatus: HttpStatusCode = HttpStatusCode.NoContent,
        accountStatus: HttpStatusCode = HttpStatusCode.OK,
        logoutStatus: HttpStatusCode? = null,
    ): AccountViewModel {
        lateinit var session: SessionManager
        var accountLoads = 0
        val client =
            mockBackendClient(dispatcher, auth = { tokens = { session } }) { request ->
                val path = request.url.encodedPath
                calls += "${request.method.value} $path"
                when {
                    path == "/v1/auth/refresh" ->
                        if (refreshRefused) {
                            respondJson(
                                ERROR_UNAUTHORIZED,
                                HttpStatusCode.Unauthorized,
                            )
                        } else {
                            respondJson(TOKENS)
                        }
                    path == "/v1/auth/logout" && logoutStatus != null -> respondJson(ERROR_UNAUTHORIZED, logoutStatus)
                    path == "/v1/me" && accountStatus != HttpStatusCode.OK ->
                        respondJson(ERROR_UNAUTHORIZED, accountStatus)
                    path == "/v1/me" ->
                        if (accountFailsAfterFirstLoad && ++accountLoads > 1) {
                            respondJson(ERROR_UNAVAILABLE, HttpStatusCode.ServiceUnavailable)
                        } else {
                            respondJson(ME)
                        }
                    path == "/v1/me/sessions" -> respondJson(SESSIONS)
                    path == "/v1/me/passkeys" -> respondJson(PASSKEYS)
                    path == "/v1/me/passkeys/register/options" -> respondJson(PASSKEY_OPTIONS)
                    request.method == HttpMethod.Delete ->
                        if (deleteStatus == HttpStatusCode.NoContent) {
                            respondJson("", deleteStatus)
                        } else {
                            respondJson(ERROR_UNAVAILABLE, deleteStatus)
                        }
                    else -> respondJson(ERROR_NOT_FOUND, HttpStatusCode.NotFound)
                }
            }
        val remote = AuthRemote(client)
        session =
            SessionManager(
                remote,
                MemoryTokenStore(),
                clock = FixedClock(Instant.fromEpochSeconds(NOW)),
                revokeScope =
                    CoroutineScope(
                        SupervisorJob() + dispatcher,
                    ),
            )
        session.signedIn(TokenResponse("a", accessExpiresIn, "r", "s", "u"))
        return AccountViewModel(
            AuthRepository(
                remote,
                session,
                DeviceName { null },
            ),
        )
    }

    private companion object {
        const val RECOVERY_CALL = "POST /v1/me/mfa/recovery-codes"
        const val ERROR_INVALID_CODE = """{"error":{"code":"invalid_code","message":"m","request_id":"x"}}"""
        const val ERROR_STEP_UP = """{"error":{"code":"second_factor_required","message":"m","request_id":"x"}}"""
        const val NOW = 1_800_000_000L
        const val PASSKEY_OPTIONS = """{"request_id":"r","public_key":{"challenge":"AAAA"}}"""
        const val ERROR_UNAUTHORIZED = """{"error":{"code":"unauthorized","message":"m","request_id":"x"}}"""
        const val ERROR_UNAVAILABLE = """{"error":{"code":"unavailable","message":"m","request_id":"x"}}"""
        const val TOKENS =
            """{"access_token":"a2","expires_in":900,"refresh_token":"r2","session_id":"s","user_id":"u"}"""
        const val ME =
            """{"id":"u","created_at":"2026-12-01T00:00:00Z","identities":[],""" +
                """"second_factors":{"authenticator_app":false,"recovery_codes_left":0,"passkeys":1}}"""
        const val SESSIONS =
            """[{"id":"s1","sign_in_method":"google","created_at":"2026-12-01T00:00:00Z",""" +
                """"last_used_at":"2026-12-01T00:00:00Z","current":true},""" +
                """{"id":"s2","sign_in_method":"password","created_at":"2026-12-01T00:00:00Z",""" +
                """"last_used_at":"2026-12-01T00:00:00Z","current":false}]"""
        const val PASSKEYS = """[{"id":"p1","name":"Phone","created_at":"2026-12-01T00:00:00Z"}]"""
        const val ERROR_NOT_FOUND = """{"error":{"code":"not_found","message":"m","request_id":"x"}}"""
    }
}
