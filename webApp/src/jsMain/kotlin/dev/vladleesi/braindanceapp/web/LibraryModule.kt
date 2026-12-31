// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.auth.AccountLeftListener
import dev.vladleesi.braindanceapp.data.auth.SessionEndListener
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.library.GameLogs
import dev.vladleesi.braindanceapp.data.library.LibraryRemote
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.data.library.RemoteGameLogs
import dev.vladleesi.braindanceapp.data.library.RemoteLibraryRepository
import dev.vladleesi.braindanceapp.ui.library.ImportRemotes
import dev.vladleesi.braindanceapp.ui.library.ImportViewModel
import dev.vladleesi.braindanceapp.ui.search.GameSearchViewModel
import kotlinx.coroutines.CoroutineScope
import org.koin.dsl.binds
import org.koin.dsl.module

/**
 * The web app's library: one repository for the whole page, kept in memory only, which the session manager empties
 * whenever a session ends. Android and iOS keep their library elsewhere, so this lives in the web graph alone.
 */
internal fun libraryModule(scope: CoroutineScope) =
    module {
        single { LibraryScope(scope) }
        single {
            val sessions = get<SessionManager>()
            RemoteLibraryRepository(
                remote = LibraryRemote(get()),
                sessions = sessions.state,
                endSession = sessions::endSessionOf,
                scope = scope,
                analytics = get(),
            )
        } binds arrayOf(LibraryRepository::class, SessionEndListener::class)
        single<GameLogs> { RemoteGameLogs(get<RemoteLibraryRepository>()) }
        // One for the whole page, so that the picks of an import outlive the page that shows them.
        single {
            ImportViewModel(
                library = get<RemoteLibraryRepository>(),
                remotes = ImportRemotes(LibraryRemote(get()), games = get(), profiles = get()),
                search = GameSearchViewModel(get(), analytics = get()),
                sessions = get(),
                analytics = get(),
            )
        } binds arrayOf(SessionEndListener::class, AccountLeftListener::class)
    }
