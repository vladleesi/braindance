// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.koin

import dev.vladleesi.braindanceapp.data.api.apiFixtureEngine
import dev.vladleesi.braindanceapp.data.api.clients.BackendClient
import dev.vladleesi.braindanceapp.data.api.remote.GamerPowerRemote
import dev.vladleesi.braindanceapp.data.api.remote.GamesRemote
import dev.vladleesi.braindanceapp.data.api.warmUpBackend
import dev.vladleesi.braindanceapp.data.auth.AccountCache
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.ClientAttestation
import dev.vladleesi.braindanceapp.data.auth.CredentialPolicy
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.platformAuthModule
import dev.vladleesi.braindanceapp.data.config.AppEndpoints
import dev.vladleesi.braindanceapp.data.repository.GameDetailsRepo
import dev.vladleesi.braindanceapp.data.repository.GameSearchRepo
import dev.vladleesi.braindanceapp.data.repository.GamerPowerRepo
import dev.vladleesi.braindanceapp.data.repository.HomeRepo
import dev.vladleesi.braindanceapp.logger.BLogger
import dev.vladleesi.braindanceapp.navigation.routes.EventsRoute
import dev.vladleesi.braindanceapp.ui.auth.BrowserAuthReturn
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.AnticipatedGamesViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.EventsViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.GameDetailsViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.GameSearchViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.GiveawayDetailsViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.GiveawaysListViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.HomeViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.PopularGamesViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.ProfileAccountViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.SignInViewModel
import io.ktor.client.HttpClient
import org.koin.core.KoinApplication
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module
import org.koin.mp.KoinPlatform

/** Starts the graph for [endpoints], the backend and web app this host talks to (see [AppEndpoints]). */
fun initKoin(
    endpoints: AppEndpoints,
    androidConfig: KoinAppDeclaration? = null,
    isDebugBuild: Boolean = false,
) {
    // A host can be created more than once per process, such as a second iPad window; Koin may start only once.
    if (KoinPlatform.getKoinOrNull() != null) return
    // Logs and HTTP logging stay off in release builds.
    if (isDebugBuild) BLogger.enable()
    val application =
        startKoin {
            androidConfig?.invoke(this)
            koinModules(isDebugBuild, endpoints)
        }
    warmUpBackend { application.koin.get<HttpClient>() }
}

private fun KoinApplication.koinModules(
    isDebugBuild: Boolean,
    endpoints: AppEndpoints,
) = modules(
    module { single { endpoints } },
    remoteModule,
    repositoryModule,
    viewModelModule,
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
            SessionManager(remote = get(), store = get(), refreshLock = get(), onEnded = cache::clear)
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

private val viewModelModule =
    module {
        viewModel { HomeViewModel(homeRepo = get(), gamerPowerRepo = get()) }
        viewModel { (route: EventsRoute) -> EventsViewModel(id = route.id, homeRepo = get()) }
        viewModelOf(::PopularGamesViewModel)
        viewModelOf(::AnticipatedGamesViewModel)
        viewModelOf(::GiveawaysListViewModel)
        viewModel { GameSearchViewModel(searchRepo = get()) }
        viewModel { (id: Int) -> GameDetailsViewModel(gameId = id, gameDetailsRepo = get()) }
        viewModel { (id: Int) -> GiveawayDetailsViewModel(giveawayId = id, gamerPowerRepo = get()) }
        viewModel { params ->
            SignInViewModel(repository = get(), browserReturn = params.getOrNull<BrowserAuthReturn>())
        }
        viewModel { AccountViewModel(repository = get()) }
        viewModel { ProfileAccountViewModel(repository = get()) }
    }
