// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import dev.vladleesi.braindanceapp.persistence.library.NetworkSignal
import org.koin.core.scope.Scope

internal actual fun Scope.databaseFiles(): DatabaseFiles = IosDatabaseFiles()

internal actual fun Scope.networkSignal(): NetworkSignal = IosNetworkSignal()
