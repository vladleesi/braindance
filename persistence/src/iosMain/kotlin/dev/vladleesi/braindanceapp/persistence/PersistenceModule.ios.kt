// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence

import dev.vladleesi.braindanceapp.persistence.library.NetworkSignal
import org.koin.core.scope.Scope

internal actual fun Scope.databaseFiles(): DatabaseFiles = IosDatabaseFiles()

internal actual fun Scope.networkSignal(): NetworkSignal = IosNetworkSignal()
