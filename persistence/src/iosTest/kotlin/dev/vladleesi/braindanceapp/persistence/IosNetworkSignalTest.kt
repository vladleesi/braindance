// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** The path monitor behind the library's network signal (C5-30): it delivers the state at once and stops on cancel. */
class IosNetworkSignalTest {
    @Test
    fun theFirstStateArrivesWithinTwoSecondsAndNamesTheNetworkWhenItIsUsable() =
        runBlocking {
            val state = withTimeout(2.seconds) { IosNetworkSignal().states().first() }

            assertEquals(
                state.usable,
                state.identity != null,
                "an identity when and only when the network is usable: $state",
            )
            assertTrue(state.identity in setOf(null, "wifi", "cellular", "wired", "other"), "$state")
        }

    @Test
    fun cancellingTheCollectionStopsTheMonitorAndTheSystemSaysSo() =
        runBlocking {
            val stopped = CompletableDeferred<Unit>()
            val signal = IosNetworkSignal(onStopped = { stopped.complete(Unit) })

            withTimeout(2.seconds) { signal.states().first() }

            withTimeout(2.seconds) { stopped.await() }
            assertNotNull(stopped.getCompleted(), "the cancel handler ran")
        }

    @Test
    fun aHundredAndFiftyCollectionsInARowEachGetTheirOwnMonitor() =
        runBlocking {
            var stops = 0
            val stopped = CompletableDeferred<Unit>()
            val signal =
                IosNetworkSignal(
                    onStopped = {
                        stops += 1
                        if (stops == CYCLES) stopped.complete(Unit)
                    },
                )

            repeat(CYCLES) { withTimeout(2.seconds) { signal.states().first() } }

            withTimeout(5.seconds) { stopped.await() }
            assertEquals(CYCLES, stops)
        }

    private companion object {
        const val CYCLES = 150
    }
}
