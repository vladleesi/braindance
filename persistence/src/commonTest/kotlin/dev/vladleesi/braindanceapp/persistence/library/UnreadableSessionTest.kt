// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * A stored session that cannot be read, such as a locked Keychain, leaves the account unknown. The library says so
 * instead of waiting for an answer that does not come, and reads the session again when the player asks.
 */
class UnreadableSessionTest {
    @Test
    fun aSessionThatCannotBeReadIsSaidSoAndReadAgainOnRequest() =
        harnessTest { harness ->
            harness.restoreFailure = IllegalStateException("The keychain is locked")
            harness.settle()
            assertEquals(true, harness.repository.accountUnreadable.value)
            assertEquals(1, harness.restores)

            harness.restoreFailure = null
            harness.repository.retryAccount()
            harness.settle()

            assertFalse(harness.repository.accountUnreadable.value, "the session was read this time")
            assertEquals(2, harness.restores)
        }

    @Test
    fun aSessionThatReadsAtStartIsNeverCalledUnreadable() =
        harnessTest { harness ->
            harness.settle()

            assertFalse(harness.repository.accountUnreadable.value)
        }

    @Test
    fun aRetryThatFailsAgainKeepsSayingSo() =
        harnessTest { harness ->
            harness.restoreFailure = IllegalStateException("The keychain is locked")
            harness.settle()

            harness.repository.retryAccount()
            harness.settle()

            assertEquals(true, harness.repository.accountUnreadable.value)
            assertEquals(2, harness.restores)
        }
}
