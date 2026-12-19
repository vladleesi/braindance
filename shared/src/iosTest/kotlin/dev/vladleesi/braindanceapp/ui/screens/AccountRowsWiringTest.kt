// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountHeading
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountPasskeys
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountRowOptions
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountRows
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountUiState
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * How the Account screen keeps the rows it draws: decided again whenever the state or the options change, and not on
 * every recomposition. Rows kept from an older state would list a passkey that was removed.
 */
@OptIn(ExperimentalTestApi::class)
class AccountRowsWiringTest {
    private val options = AccountRowOptions(emptySet(), passkeysSupported = true, showApple = false)

    /** Rows that say which state and options they were decided for, and a count of how often they were decided. */
    private class Decisions {
        var count = 0

        fun rowsFor(
            state: AccountUiState,
            options: AccountRowOptions,
        ): AccountRows {
            count += 1
            val label = "busy=${state.busy} passkeys=${options.passkeysSupported}"
            return AccountRows(
                heading = AccountHeading(label, signedInWith = null),
                methods = emptyList(),
                security = emptyList(),
                passkeys = AccountPasskeys(emptyList(), AccountPasskeys.Add.Hidden, note = null),
                devices = emptyList(),
            )
        }
    }

    @Test
    fun theRowsAreDecidedAgainWhenTheStateChanges() =
        runComposeUiTest {
            val decisions = Decisions()
            var state by mutableStateOf(AccountUiState(busy = false))
            var drawn: AccountRows? = null
            setContent { drawn = rememberAccountRows(state, options, decisions::rowsFor) }
            waitForIdle()
            assertEquals("busy=false passkeys=true", drawn?.heading?.label)

            state = AccountUiState(busy = true)
            waitForIdle()

            assertEquals("busy=true passkeys=true", drawn?.heading?.label, "the rows of the new state, not the old one")
        }

    @Test
    fun theRowsAreDecidedAgainWhenTheOptionsChange() =
        runComposeUiTest {
            val decisions = Decisions()
            var current by mutableStateOf(options)
            var drawn: AccountRows? = null
            setContent { drawn = rememberAccountRows(AccountUiState(), current, decisions::rowsFor) }
            waitForIdle()

            current = options.copy(passkeysSupported = false, linkableProviders = setOf(NativeProvider.Google))
            waitForIdle()

            assertEquals("busy=false passkeys=false", drawn?.heading?.label)
        }

    @Test
    fun anUnchangedStateIsNotDecidedAgainWhenOnlyTheScreenRecomposes() =
        runComposeUiTest {
            val decisions = Decisions()
            val state = AccountUiState()
            var unrelated by mutableStateOf(0)
            setContent {
                // Read in the same scope, so that changing it recomposes the code that remembers the rows.
                check(unrelated >= 0)
                rememberAccountRows(state, options, decisions::rowsFor)
            }
            waitForIdle()

            unrelated = 1
            waitForIdle()
            unrelated = 2
            waitForIdle()

            assertEquals(1, decisions.count, "equal state and options keep the rows they had")
        }
}
