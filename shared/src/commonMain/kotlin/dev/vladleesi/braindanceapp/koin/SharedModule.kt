// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.koin

import dev.vladleesi.braindanceapp.data.config.AppEndpoints
import dev.vladleesi.braindanceapp.logger.BLogger
import dev.vladleesi.braindanceapp.navigation.routes.EventsRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.navigation.routes.UserSection
import dev.vladleesi.braindanceapp.persistence.persistenceModule
import dev.vladleesi.braindanceapp.ui.account.AccountViewModel
import dev.vladleesi.braindanceapp.ui.auth.SignInViewModel
import dev.vladleesi.braindanceapp.ui.auth.platformCredentialsModule
import dev.vladleesi.braindanceapp.ui.compilation.AllTimeGamesViewModel
import dev.vladleesi.braindanceapp.ui.compilation.AnticipatedGamesViewModel
import dev.vladleesi.braindanceapp.ui.compilation.GiveawaysListViewModel
import dev.vladleesi.braindanceapp.ui.compilation.PopularGamesViewModel
import dev.vladleesi.braindanceapp.ui.discover.DiscoverViewModel
import dev.vladleesi.braindanceapp.ui.events.EventsViewModel
import dev.vladleesi.braindanceapp.ui.game.GameDetailsViewModel
import dev.vladleesi.braindanceapp.ui.giveaways.GiveawayDetailsViewModel
import dev.vladleesi.braindanceapp.ui.home.HomeViewModel
import dev.vladleesi.braindanceapp.ui.library.CollectionPickerViewModel
import dev.vladleesi.braindanceapp.ui.library.ForegroundHosts
import dev.vladleesi.braindanceapp.ui.library.GameLibraryViewModel
import dev.vladleesi.braindanceapp.ui.library.GameLogViewModel
import dev.vladleesi.braindanceapp.ui.library.LibraryListViewModel
import dev.vladleesi.braindanceapp.ui.library.LibraryViewModel
import dev.vladleesi.braindanceapp.ui.library.LogGame
import dev.vladleesi.braindanceapp.ui.profile.OwnProfileViewModel
import dev.vladleesi.braindanceapp.ui.profile.ProfileAccountViewModel
import dev.vladleesi.braindanceapp.ui.profile.ProfileSettingsViewModel
import dev.vladleesi.braindanceapp.ui.profile.PublicProfileViewModel
import dev.vladleesi.braindanceapp.ui.search.GameSearchViewModel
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
        viewModel { GameSearchViewModel(searchRepo = get(), analytics = get()) }
        viewModel { (id: Int) -> GameDetailsViewModel(gameId = id, gameDetailsRepo = get()) }
        viewModel { (id: Int) -> GiveawayDetailsViewModel(giveawayId = id, gamerPowerRepo = get()) }
        viewModel { SignInViewModel(repository = get(), profiles = get()) }
        viewModel { AccountViewModel(repository = get(), outbox = get()) }
        viewModel { (section: LibrarySection) -> LibraryViewModel(section, repository = get(), known = get()) }
        viewModel { (listId: String) ->
            LibraryListViewModel(listId, repository = get(), profiles = get(), known = get())
        }
        viewModel { (handle: String, section: UserSection, listId: String?) ->
            PublicProfileViewModel(handle, section, listId, profiles = get(), auth = get())
        }
        viewModel { ProfileSettingsViewModel(profiles = get(), auth = get(), analytics = get()) }
        viewModel { OwnProfileViewModel(profiles = get(), auth = get()) }
        viewModel { CollectionPickerViewModel(repository = get()) }
        viewModel { (gameIds: StateFlow<Long>) -> GameLibraryViewModel(gameIds = gameIds, repository = get()) }
        viewModel { (game: StateFlow<LogGame?>) -> GameLogViewModel(game, logs = get(), repository = get()) }
        viewModel { ProfileAccountViewModel(repository = get()) }
    }
