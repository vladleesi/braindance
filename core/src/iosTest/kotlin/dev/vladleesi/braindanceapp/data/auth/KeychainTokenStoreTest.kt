// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KeychainTokenStoreTest {
    // Its own service, so the test never touches a real session.
    private val store = KeychainTokenStore(service = "dev.vladleesi.braindanceapp.session.test")

    @AfterTest
    fun cleanUp() =
        runTest {
            if (store.isAvailable()) store.clear()
        }

    @Test
    fun aSessionIsKeptReplacedAndErased() =
        runTest {
            if (!store.isAvailable()) {
                // Gradle runs iOS tests as a bare binary without a Keychain (errSecNotAvailable); the app has one.
                println("SKIPPED: KeychainTokenStoreTest needs a Keychain, which this test process lacks")
                return@runTest
            }
            assertNull(store.read())

            val first = StoredSession("user", "refresh-1", "access-1", 1_800_000_000)
            store.write(first)
            assertEquals(first, store.read())

            val rotated = first.copy(refreshToken = "refresh-2", accessToken = "access-2")
            store.write(rotated)
            assertEquals(rotated, store.read(), "a rotation replaces the item")

            val withIds = rotated.copy(passkeyIds = listOf("p1"))
            store.write(withIds)
            assertEquals(withIds, store.read(), "the device passkey IDs ride in the same item")

            store.clear()
            assertNull(store.read())
            store.clear()
        }

    @Test
    fun aSignOutRecordKeepsTheTokenToRevokeInTheKeychainAndGoesWhenItIsCleared() =
        runTest {
            if (!store.isAvailable()) {
                println("SKIPPED: KeychainTokenStoreTest needs a Keychain, which this test process lacks")
                return@runTest
            }
            val record = unconfirmedRevoke("refresh-secret", 1_800_000_000)
            store.write(record)
            assertEquals(record, store.read())

            store.clearPendingRevoke()
            assertNull(store.read())
        }
}
