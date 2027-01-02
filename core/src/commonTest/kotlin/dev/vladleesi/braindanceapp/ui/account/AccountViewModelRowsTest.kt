// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.DeviceName
import dev.vladleesi.braindanceapp.data.auth.FixedClock
import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.http.HttpStatusCode
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** The view model's `rows`: null until the account is read, and always for the state, clock and zone it is given. */
class AccountViewModelRowsTest : ViewModelTest() {
    private fun viewModel(
        clock: Clock = FixedClock(Now),
        zone: () -> TimeZone = { Utc },
    ): AccountViewModel {
        val client = mockBackendClient(dispatcher) { respondJson("{}", HttpStatusCode.NotFound) }
        val remote = AuthRemote(client)
        val session = SessionManager(remote, MemoryTokenStore(), clock = clock)
        return AccountViewModel(
            AuthRepository(remote, session, DeviceName { null }, analytics = noAnalytics),
            clock = clock,
            zone = zone,
        )
    }

    @Test
    fun thereAreNoRowsUntilTheAccountIsRead() {
        val viewModel = viewModel()

        assertNull(viewModel.rows(AccountUiState(load = AccountLoad.Loading), options()))
        assertNull(viewModel.rows(AccountUiState(load = AccountLoad.Failed(AuthProblem.Network)), options()))
        assertNotNull(viewModel.rows(stateOf(), options()))
    }

    @Test
    fun theRowsAreThoseOfTheStateItIsGiven() {
        val viewModel = viewModel()
        val one = stateOf(loaded(account = account(identities = emptyList())))
        val other = stateOf(loaded(account = account()))

        val first = assertNotNull(viewModel.rows(one, options()))
        val second = assertNotNull(viewModel.rows(other, options()))

        assertEquals(AccountMethodRow.Detail.NotAdded, first.methods.first().detail)
        assertEquals(AccountMethodRow.Detail.Address, second.methods.first().detail)
        assertEquals(second, viewModel.rows(other, options()), "the same state gives the same rows")
    }

    @Test
    fun theRowsFollowTheOptionsItIsGiven() {
        val viewModel = viewModel()

        val withApple = assertNotNull(viewModel.rows(stateOf(), options(linkable = setOf(), showApple = true)))
        val without = assertNotNull(viewModel.rows(stateOf(), options(showApple = false)))

        assertEquals(listOf(AccountMethodRow.Method.Email), withApple.methods.map { it.method })
        assertEquals(
            listOf(AccountMethodRow.Method.Email, AccountMethodRow.Method.Google),
            without.methods.map { it.method },
        )
    }

    @Test
    fun itUsesTheInjectedClockAndReadsItOnEveryCall() {
        val clock = FixedClock(Now)
        val viewModel = viewModel(clock = clock)
        val state = stateOf(loaded(sessions = listOf(session("d", lastUsed = Now - 4.minutes))))

        assertEquals(true, assertNotNull(viewModel.rows(state, options())).devices.single().activeNow)

        clock.now = Now + 2.minutes

        assertEquals(false, assertNotNull(viewModel.rows(state, options())).devices.single().activeNow)
    }

    @Test
    fun itAsksTheZoneProviderOnEveryCall() {
        var zone = Utc
        var asked = 0
        val viewModel =
            viewModel(
                zone = {
                    asked++
                    zone
                },
            )
        val state = stateOf(loaded(sessions = listOf(session("d", lastUsed = Instant.parse("2026-12-05T23:30:00Z")))))

        val inUtc = assertNotNull(viewModel.rows(state, options())).devices.single().lastActiveOn
        zone = offset(2)
        val ahead = assertNotNull(viewModel.rows(state, options())).devices.single().lastActiveOn

        assertEquals(LocalDate(2026, 12, 5), inUtc)
        assertEquals(LocalDate(2026, 12, 6), ahead)
        assertEquals(2, asked)
    }
}
