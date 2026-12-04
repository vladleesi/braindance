// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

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
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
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
                SessionManager(remote, MemoryTokenStore(), clock = FixedClock(Instant.fromEpochSeconds(1_800_000_000)))
            session.signedIn(TokenResponse("a", 900, "r", "s", "u"))
            val viewModel = AccountViewModel(AuthRepository(remote, session, DeviceName { null }))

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

    private companion object {
        const val ERROR_STEP_UP = """{"error":{"code":"second_factor_required","message":"m","request_id":"x"}}"""
        const val ERROR_NOT_FOUND = """{"error":{"code":"not_found","message":"m","request_id":"x"}}"""
    }
}
