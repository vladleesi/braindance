// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.koin

import dev.vladleesi.braindanceapp.data.config.AppEndpoints
import dev.vladleesi.braindanceapp.logger.BLogger
import dev.vladleesi.braindanceapp.navigation.routes.EventsRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.persistence.persistenceModule
import dev.vladleesi.braindanceapp.ui.auth.platformCredentialsModule
import dev.vladleesi.braindanceapp.ui.components.library.ForegroundHosts
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.AllTimeGamesViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.AnticipatedGamesViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.CollectionPickerViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.DiscoverViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.EventsViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.GameDetailsViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.GameLibraryViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.GameSearchViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.GiveawayDetailsViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.GiveawaysListViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.HomeViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryListViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.PopularGamesViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.ProfileAccountViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.SignInViewModel
import kotlinx.coroutines.flow.StateFlow
import org.koin.core.KoinApplication
import org.koin.core.context.startKoin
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
    startKoin {
        androidConfig?.invoke(this)
        koinModules(isDebugBuild, endpoints)
    }
}

private fun KoinApplication.koinModules(
    isDebugBuild: Boolean,
    endpoints: AppEndpoints,
) = modules(
    buildList {
        addAll(coreModules(endpoints, isDebugBuild))
        add(persistenceModule())
        add(viewModelModule)
        add(hostModule)
        add(platformCredentialsModule())
    },
)

// The windows of this process that are visible, so the library's sync sees one foreground however many there are.
private val hostModule =
    module {
        single { ForegroundHosts() }
    }

private val viewModelModule =
    module {
        viewModel { HomeViewModel(homeRepo = get(), gamerPowerRepo = get()) }
        viewModelOf(::DiscoverViewModel)
        viewModel { (route: EventsRoute) -> EventsViewModel(id = route.id, homeRepo = get()) }
        viewModelOf(::PopularGamesViewModel)
        viewModelOf(::AnticipatedGamesViewModel)
        viewModelOf(::AllTimeGamesViewModel)
        viewModelOf(::GiveawaysListViewModel)
        viewModel { GameSearchViewModel(searchRepo = get()) }
        viewModel { (id: Int) -> GameDetailsViewModel(gameId = id, gameDetailsRepo = get()) }
        viewModel { (id: Int) -> GiveawayDetailsViewModel(giveawayId = id, gamerPowerRepo = get()) }
        viewModel { SignInViewModel(repository = get()) }
        viewModel { AccountViewModel(repository = get(), outbox = get()) }
        viewModel { (section: LibrarySection) -> LibraryViewModel(section = section, repository = get()) }
        viewModel { (listId: String) -> LibraryListViewModel(listId = listId, repository = get()) }
        viewModel { CollectionPickerViewModel(repository = get()) }
        viewModel { (gameIds: StateFlow<Long>) -> GameLibraryViewModel(gameIds = gameIds, repository = get()) }
        viewModel { ProfileAccountViewModel(repository = get()) }
    }
