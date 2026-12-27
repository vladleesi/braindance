// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.StateFlow

/** A session whose current value changes without ever telling a collector. */
internal class UnnotifiedSession(
    var current: AuthState,
) : StateFlow<AuthState> {
    override val value: AuthState get() = current
    override val replayCache: List<AuthState> get() = listOf(current)

    override suspend fun collect(collector: FlowCollector<AuthState>): Nothing = awaitCancellation()
}
