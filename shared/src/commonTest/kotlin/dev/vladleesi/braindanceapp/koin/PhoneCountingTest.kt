// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.koin

import dev.vladleesi.braindanceapp.analytics.AnalyticsGate
import dev.vladleesi.braindanceapp.analytics.RecordingAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.AuthResult
import dev.vladleesi.braindanceapp.data.auth.DeviceName
import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.SignInStep
import dev.vladleesi.braindanceapp.data.config.AppEndpoints
import dev.vladleesi.braindanceapp.data.games.GameSearchRepo
import dev.vladleesi.braindanceapp.data.games.GamesRemote
import dev.vladleesi.braindanceapp.data.profile.ProfileRemote
import dev.vladleesi.braindanceapp.data.profile.ProfileRepository
import dev.vladleesi.braindanceapp.testing.TEST_SIGN_UP_KEY
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.profile.ProfileSettingsViewModel
import dev.vladleesi.braindanceapp.ui.profile.ProfileSwitch
import dev.vladleesi.braindanceapp.ui.search.GameSearchViewModel
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.koin.mp.KoinPlatform
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * What the real graph of the phones does with its one gate: sign-in, search and the public profile report through it
 * once it is open, exactly as on the web, and report nowhere while it is closed. Only the backend and the session's
 * storage are replaced, so each class is built by the graph's own definition.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PhoneCountingTest {
    @AfterTest
    fun tearDown() {
        stopKoin()
    }

    private fun TestScope.startGraph() {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        initKoin(endpoints = AppEndpoints("https://api.test", "https://app.test", "", staging = true))
        val client =
            mockBackendClient(dispatcher) { request ->
                when (request.url.encodedPath.trimStart('/')) {
                    "v1/auth/email/verify" -> respondJson(NEW_ACCOUNT)
                    "v1/games/search" -> respondJson("""[{"id":1,"name":"Doom","first_release_date":1500000000}]""")
                    "v1/me/profile" ->
                        respondJson(if (request.method.value == "PATCH") PROFILE.replace("false", "true") else PROFILE)
                    else -> respondJson("{}", HttpStatusCode.NotFound)
                }
            }
        KoinPlatform.getKoin().loadModules(
            listOf(
                module {
                    single { AuthRemote(client) }
                    single { SessionManager(get(), MemoryTokenStore()) }
                    single { DeviceName { null } }
                    single { GameSearchRepo(GamesRemote(client)) }
                    single { ProfileRepository(ProfileRemote(client)) }
                },
            ),
            allowOverride = true,
        )
    }

    private suspend fun TestScope.act(): Triple<AuthResult<SignInStep>, GameSearchViewModel, ProfileSettingsViewModel> {
        val koin = KoinPlatform.getKoin()
        val signedUp = koin.get<AuthRepository>().emailVerify("ann@example.test", "123456", TEST_SIGN_UP_KEY)
        val search = koin.get<GameSearchViewModel>()
        search.onSearch("doom")
        advanceUntilIdle()
        val profile = koin.get<ProfileSettingsViewModel>()
        profile.load()
        advanceUntilIdle()
        profile.setSwitch(ProfileSwitch.Public, true)
        advanceUntilIdle()
        return Triple(signedUp, search, profile)
    }

    @Test
    fun signInSearchAndTheProfileReportThroughTheOpenGate() =
        runTest {
            val recording = RecordingAnalytics()
            try {
                startGraph()
                KoinPlatform.getKoin().get<AnalyticsGate>().open(recording)

                assertIs<AuthResult.Success<SignInStep>>(act().first)

                assertEquals(
                    listOf(
                        "sign_up" to mapOf("method" to "email"),
                        "search" to mapOf("results" to "1-9"),
                        "make_public" to mapOf("content_type" to "profile"),
                    ),
                    recording.reported,
                )
            } finally {
                Dispatchers.resetMain()
            }
        }

    @Test
    fun whileTheGateIsClosedTheSameActionsWorkAndAreNotReportedLater() =
        runTest {
            val recording = RecordingAnalytics()
            try {
                startGraph()

                assertIs<AuthResult.Success<SignInStep>>(act().first)
                KoinPlatform.getKoin().get<AnalyticsGate>().open(recording)
                advanceUntilIdle()

                assertEquals(emptyList(), recording.reported)
            } finally {
                Dispatchers.resetMain()
            }
        }

    @Test
    fun aCountingServiceThatFailsStopsNoneOfTheSameActions() =
        runTest {
            try {
                startGraph()
                KoinPlatform.getKoin().get<AnalyticsGate>().open { error("The service is down") }

                assertIs<AuthResult.Success<SignInStep>>(act().first)
            } finally {
                Dispatchers.resetMain()
            }
        }

    private companion object {
        const val NEW_ACCOUNT =
            """{"access_token":"a","expires_in":900,"session_id":"s","user_id":"u","new_user":true}"""
        const val PROFILE =
            """{"handle":"ann_plays","display_name":null,"bio":null,"public_profile":false,""" +
                """"show_games":false,"show_wishlist":false,"hidden":false}"""
    }
}
