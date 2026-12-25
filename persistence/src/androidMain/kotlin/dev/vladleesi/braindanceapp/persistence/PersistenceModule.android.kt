// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import android.content.Context
import dev.vladleesi.braindanceapp.persistence.library.NetworkSignal
import org.koin.core.scope.Scope

// The context is resolved here, on the first open, so building the Koin graph does no storage work.
internal actual fun Scope.databaseFiles(): DatabaseFiles = AndroidDatabaseFiles(get<Context>())

internal actual fun Scope.networkSignal(): NetworkSignal = AndroidNetworkSignal(get<Context>())
