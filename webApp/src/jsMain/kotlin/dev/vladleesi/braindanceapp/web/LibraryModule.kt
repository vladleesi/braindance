// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.auth.SessionEndListener
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.library.LibraryRemote
import dev.vladleesi.braindanceapp.data.repository.LibraryRepository
import dev.vladleesi.braindanceapp.data.repository.RemoteLibraryRepository
import kotlinx.coroutines.CoroutineScope
import org.koin.dsl.binds
import org.koin.dsl.module

/** The coroutine scope the library's writes run in. It outlives every screen and ends with the page. */
internal class LibraryScope(
    val scope: CoroutineScope,
)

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
                endSession = sessions::signedOut,
                scope = scope,
            )
        } binds arrayOf(LibraryRepository::class, SessionEndListener::class)
    }
