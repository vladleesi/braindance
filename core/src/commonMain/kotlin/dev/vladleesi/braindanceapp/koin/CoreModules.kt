// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.koin

import dev.vladleesi.braindanceapp.data.api.apiFixtureEngine
import dev.vladleesi.braindanceapp.data.api.clients.BackendClient
import dev.vladleesi.braindanceapp.data.api.remote.GamerPowerRemote
import dev.vladleesi.braindanceapp.data.api.remote.GamesRemote
import dev.vladleesi.braindanceapp.data.auth.AccountCache
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.ClientAttestation
import dev.vladleesi.braindanceapp.data.auth.CredentialPolicy
import dev.vladleesi.braindanceapp.data.auth.SessionEndListener
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.platformAuthModule
import dev.vladleesi.braindanceapp.data.config.AppEndpoints
import dev.vladleesi.braindanceapp.data.repository.GameDetailsRepo
import dev.vladleesi.braindanceapp.data.repository.GameSearchRepo
import dev.vladleesi.braindanceapp.data.repository.GamerPowerRepo
import dev.vladleesi.braindanceapp.data.repository.HomeRepo
import io.ktor.client.HttpClient
import org.koin.core.module.Module
import org.koin.core.module.dsl.singleOf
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
            )
        }
        single { AuthRepository(remote = get(), session = get(), deviceName = get(), cache = get()) }
    }

private val remoteModule =
    module {
        singleOf(::GamesRemote)
        singleOf(::GamerPowerRemote)
    }

private val repositoryModule =
    module {
        singleOf(::HomeRepo)
        singleOf(::GamerPowerRepo)
        singleOf(::GameDetailsRepo)
        singleOf(::GameSearchRepo)
    }
