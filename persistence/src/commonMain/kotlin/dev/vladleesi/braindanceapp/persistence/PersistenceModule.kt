// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import dev.vladleesi.braindanceapp.data.auth.SessionEndListener
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.library.GameLogs
import dev.vladleesi.braindanceapp.data.library.LibraryOutbox
import dev.vladleesi.braindanceapp.data.library.LibraryRemote
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.data.library.OfflineLibrary
import dev.vladleesi.braindanceapp.persistence.library.LibraryGameHints
import dev.vladleesi.braindanceapp.persistence.library.LibrarySync
import dev.vladleesi.braindanceapp.persistence.library.NetworkSignal
import dev.vladleesi.braindanceapp.persistence.library.OfflineGameLogs
import dev.vladleesi.braindanceapp.persistence.library.OfflineLibraryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.Module
import org.koin.core.scope.Scope
import org.koin.dsl.binds
import org.koin.dsl.module
import org.koin.dsl.onClose
import kotlin.coroutines.CoroutineContext

/** The platform's database location. Resolves the Android context lazily, on the first open. */
internal expect fun Scope.databaseFiles(): DatabaseFiles

/** The platform's signal for the default network, built on first use, after the app first comes to the front. */
internal expect fun Scope.networkSignal(): NetworkSignal

/**
 * The Android and iOS apps' on-device persistence. Today that is the library: one repository for the whole process,
 * created with the app so that it can adopt the signed-in account and delete a database left behind by a session
 * that ended while the app was closed. Building it does no work: the HTTP client, the session manager and the
 * database location are resolved the first time something needs them, on [startContext], never on the main thread
 * that starts Koin. [startContext] is where its start-up work runs, which tests replace with their own dispatcher.
 */
fun persistenceModule(startContext: CoroutineContext = Dispatchers.Default): Module =
    persistenceModule(startContext, { databaseFiles() }, { networkSignal() })

/**
 * The module with [files] as the database's location and [network] as the signal for the default network, which tests
 * replace to see when each is asked for.
 */
internal fun persistenceModule(
    startContext: CoroutineContext,
    files: Scope.() -> DatabaseFiles,
    network: Scope.() -> NetworkSignal,
): Module =
    module {
        single(createdAtStart = true) {
            val koin = getKoin()
            val scope = this
            OfflineLibraryRepository(
                files = lazy { files(scope) },
                network = lazy { network(scope) },
                remote = lazy { LibraryRemote(koin.get()) },
                sessions = KoinSessionSource(lazy { koin.get<SessionManager>() }),
                parentScope = CoroutineScope(SupervisorJob() + startContext),
                analytics = get(),
            )
        } onClose { it?.close() } binds
            arrayOf(
                LibraryRepository::class,
                OfflineLibrary::class,
                SessionEndListener::class,
                LibraryOutbox::class,
                LibrarySync::class,
                LibraryGameHints::class,
            )
        single<GameLogs> { OfflineGameLogs(get<OfflineLibraryRepository>()) }
    }
