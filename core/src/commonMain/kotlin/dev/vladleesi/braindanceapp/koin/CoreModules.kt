// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.koin

import dev.vladleesi.braindanceapp.analytics.Analytics
import dev.vladleesi.braindanceapp.analytics.AnalyticsGate
import dev.vladleesi.braindanceapp.data.api.apiFixtureEngine
import dev.vladleesi.braindanceapp.data.api.clients.BackendClient
import dev.vladleesi.braindanceapp.data.auth.AccountCache
import dev.vladleesi.braindanceapp.data.auth.AccountLeftListener
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.ClientAttestation
import dev.vladleesi.braindanceapp.data.auth.CredentialPolicy
import dev.vladleesi.braindanceapp.data.auth.SessionEndListener
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.SessionReplacedListener
import dev.vladleesi.braindanceapp.data.auth.platformAuthModule
import dev.vladleesi.braindanceapp.data.config.AppEndpoints
import dev.vladleesi.braindanceapp.data.games.GameDetailsRepo
import dev.vladleesi.braindanceapp.data.games.GameSearchRepo
import dev.vladleesi.braindanceapp.data.games.GamesRemote
import dev.vladleesi.braindanceapp.data.games.HomeRepo
import dev.vladleesi.braindanceapp.data.games.KnownGames
import dev.vladleesi.braindanceapp.data.giveaways.GamerPowerRemote
import dev.vladleesi.braindanceapp.data.giveaways.GamerPowerRepo
import dev.vladleesi.braindanceapp.data.profile.ProfileRemote
import dev.vladleesi.braindanceapp.data.profile.ProfileRepository
import dev.vladleesi.braindanceapp.data.videos.ChannelVideoRemote
import dev.vladleesi.braindanceapp.data.videos.ChannelVideoRepo
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.Module
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

/**
 * The graph without view models for [endpoints], the backend and web app this host talks to (see [AppEndpoints]):
 * the backend client, remotes, repositories, and sign-in with this platform's storage.
 */
fun coreModules(
    endpoints: AppEndpoints,
    isDebugBuild: Boolean,
): List<Module> =
    listOf(
        module { single { endpoints } },
        remoteModule,
        repositoryModule,
        httpClientModule(isDebugBuild),
        analyticsModule,
        authModule,
        platformAuthModule(),
    )

// The backend client is the only HttpClient in the graph, so remotes receive it by constructor injection.
private fun httpClientModule(isDebugBuild: Boolean) =
    module {
        single<HttpClient> {
            val koin = getKoin()
            val credentials = get<CredentialPolicy>()
            // A host with Firebase (Android, iOS) registers its App Check provider; others send no attestation.
            val attestation = getOrNull<ClientAttestation>() ?: ClientAttestation.None
            BackendClient.build(
                debugHttpLogging = isDebugBuild,
                baseUrl = get<AppEndpoints>().apiBaseUrl,
                engine = apiFixtureEngine(),
            ) {
                // Resolved per request: the session manager needs this client for refreshes.
                tokens = { koin.get<SessionManager>() }
                this.attestation = attestation
                this.credentials = credentials
            }
        }
    }

// One gate for the whole app, on every platform. It is closed until the platform opens it, so an app that does not
// count yet, or whose player said no, sends nothing. What reports asks for Analytics. Only the code that opens and
// closes the gate asks for AnalyticsGate.
private val analyticsModule =
    module {
        single { AnalyticsGate() } bind Analytics::class
    }

private val authModule =
    module {
        single { AuthRemote(get()) }
        single { AccountCache() }
        single {
            val cache = get<AccountCache>()
            val koin = getKoin()
            SessionManager(
                remote = get(),
                store = get(),
                refreshLock = get(),
                // Whatever else holds the account's data in memory, such as the web app's library, joins in by
                // declaring a SessionEndListener. Resolved when the session ends, since the manager is made first.
                onEnded = {
                    cache.clear()
                    koin.getAll<SessionEndListener>().forEach(SessionEndListener::sessionEnded)
                },
                // The browser's guard joins in by declaring a SessionReplacedListener: a page whose account was
                // replaced by another tab's hides and loads again as the account the browser now holds.
                onReplaced = {
                    koin.getAll<SessionReplacedListener>().forEach(SessionReplacedListener::accountReplaced)
                },
                // A sign-out's revoke lives as long as the app: no screen's end cancels it.
                revokeScope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
            )
        }
        single {
            val koin = getKoin()
            AuthRepository(
                remote = get(),
                session = get(),
                deviceName = get(),
                cache = get(),
                analytics = get(),
                onAccountLeft = { userId -> koin.getAll<AccountLeftListener>().forEach { it.accountLeft(userId) } },
            )
        }
    }

private val remoteModule =
    module {
        singleOf(::KnownGames)
        singleOf(::GamesRemote)
        singleOf(::GamerPowerRemote)
        singleOf(::ProfileRemote)
        singleOf(::ChannelVideoRemote)
    }

private val repositoryModule =
    module {
        singleOf(::HomeRepo)
        singleOf(::GamerPowerRepo)
        singleOf(::GameDetailsRepo)
        singleOf(::GameSearchRepo)
        singleOf(::ProfileRepository)
        singleOf(::ChannelVideoRepo)
    }
