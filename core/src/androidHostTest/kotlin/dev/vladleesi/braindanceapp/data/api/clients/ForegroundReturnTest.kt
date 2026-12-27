// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.api.clients

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class ForegroundReturnTest {
    @Test
    fun theFirstStartAndASecondActivityInFrontAreNotReturns() {
        var returns = 0
        val tracker = ForegroundReturn { returns++ }

        tracker.activityStarted()
        tracker.activityStarted()
        tracker.activityStopped(changingConfigurations = false)

        assertEquals(0, returns)
    }

    @Test
    fun comingBackAfterEveryActivityStoppedIsOneReturnEvenForANewActivityInstance() {
        var returns = 0
        val tracker = ForegroundReturn { returns++ }
        tracker.activityStarted()
        tracker.activityStopped(changingConfigurations = false)

        // The system recreated the activity while the app was in the background: another instance starts.
        tracker.activityStarted()

        assertEquals(1, returns)
        tracker.activityStarted()
        assertEquals(1, returns, "a second activity in front is not another return")
    }

    @Test
    fun aRotationIsNotLeavingTheApp() {
        var returns = 0
        val tracker = ForegroundReturn { returns++ }
        tracker.activityStarted()

        tracker.activityStopped(changingConfigurations = true)
        tracker.activityStarted()

        assertEquals(0, returns)
    }

    @Test
    fun anUnbalancedStopNeverGoesBelowZero() {
        var returns = 0
        val tracker = ForegroundReturn { returns++ }

        tracker.activityStopped(changingConfigurations = false)
        tracker.activityStarted()
        tracker.activityStopped(changingConfigurations = false)
        tracker.activityStarted()

        assertEquals(1, returns)
    }

    @Test
    fun everyClientHasItsOwnDispatcherAndAllShareThePool() {
        val first = AndroidConnections.newClient()
        val second = AndroidConnections.newClient()

        assertNotSame(first.dispatcher, second.dispatcher)
        assertSame(first.connectionPool, second.connectionPool)
        assertSame(AndroidConnections.pool, first.connectionPool)
    }

    @Test
    fun shuttingDownOneClientsDispatcherLeavesTheOthersRunning() {
        val first = AndroidConnections.newClient()
        val second = AndroidConnections.newClient()

        first.dispatcher.executorService.shutdown()

        assertFalse(second.dispatcher.executorService.isShutdown)
    }
}
