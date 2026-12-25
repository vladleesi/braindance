// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.analytics.Analytics
import dev.vladleesi.braindanceapp.data.auth.SessionEndListener
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.library.LibraryRemote
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.data.library.RemoteLibraryRepository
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
                analytics = get<Analytics>(),
            )
        } binds arrayOf(LibraryRepository::class, SessionEndListener::class)
    }
