// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * The repository's start-up work runs in a scope that has no handler of its own, so a failure in it must end only that
 * job and never the process, which Kotlin/Native does for an exception nobody caught.
 */
class StartFailureTest {
    @Test
    fun aSessionStateThatCannotBeReachedAtStartEndsOnlyTheFollowingOfTheAccount() =
        harnessTest { harness ->
            harness.stateFailure = IllegalStateException("The graph is closed")

            harness.settle()

            assertEquals(1, harness.restores, "the stored session was read first")
            assertFalse(harness.repository.closed)
        }

    @Test
    fun aStoredSessionThatCannotBeReadIsCaughtAndTheStateIsStillFollowed() =
        harnessTest { harness ->
            harness.restoreFailure = IllegalStateException("The keychain is locked")

            harness.signInAndSync()

            assertEquals(true, harness.syncState().firstSyncDone, "the account was adopted all the same")
        }
}
