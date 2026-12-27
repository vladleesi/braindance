// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.ui.account.AccountUiState
import dev.vladleesi.braindanceapp.ui.account.AccountViewModel
import dev.vladleesi.braindanceapp.ui.account.SignOutGate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher

/** Every state a view model published, so that a test sees the order and not only the last one. */
internal class StateTrail(
    val states: List<AccountUiState>,
) {
    /** The gates in the order they showed, each kind of change once: null is no gate. */
    val gates: List<SignOutGate?>
        get() {
            val shown = mutableListOf<SignOutGate?>()
            states.forEach { state ->
                if (shown.isEmpty() || shown.last() != state.signOutGate) shown += state.signOutGate
            }
            return shown
        }

    val everyGateWas: Set<SignOutGate?> get() = states.map { it.signOutGate }.toSet()
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.trailOf(viewModel: AccountViewModel): StateTrail {
    val states = mutableListOf<AccountUiState>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect { states += it } }
    return StateTrail(states)
}
