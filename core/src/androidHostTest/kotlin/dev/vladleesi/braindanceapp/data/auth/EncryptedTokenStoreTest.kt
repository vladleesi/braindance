// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import java.security.GeneralSecurityException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class EncryptedTokenStoreTest {
    private val directory: File = Files.createTempDirectory("session").toFile()
    private val file = directory.resolve("datastore/session.bin")
    private val session = StoredSession("user", "refresh-secret", "access-secret", 1_800_000_000)

    private val scopes = mutableListOf<CoroutineScope>()

    @AfterTest
    fun cleanUp() {
        scopes.forEach { it.cancel() }
        directory.deleteRecursively()
    }

    /**
     * Opens the file as a fresh app process would, closing the previous store first. DataStore releases its file only
     * once the store's scope has finished cancelling, so the previous scope is joined: a store opened before that
     * fails with "multiple DataStores active for the same file".
     */
    private suspend fun open(key: Int = KEY): EncryptedTokenStore {
        scopes.forEach { it.coroutineContext.job.cancelAndJoin() }
        scopes.clear()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob()).also(scopes::add)
        return EncryptedTokenStore(EncryptedTokenStore.create(file, XorCipher(key), scope))
    }

    @Test
    fun aSessionSurvivesARestartAndIsErasedOnSignOut() =
        runTest {
            open().write(session)

            val reopened = open()
            assertEquals(session, reopened.read())

            reopened.clear()
            assertNull(reopened.read())
        }

    @Test
    fun aSignOutRecordKeepsTheTokenToRevokeSealedAcrossARestartAndGoesWhenItIsCleared() =
        runTest {
            val record = unconfirmedRevoke("refresh-secret", 1_800_000_000)
            open().write(record)

            assertFalse("refresh-secret" in file.readBytes().decodeToString(), "not in the clear")
            val reopened = open()
            assertEquals(record, reopened.read(), "the record survives a restart")

            reopened.clearPendingRevoke()
            assertNull(open().read())
        }

    @Test
    fun theDevicePasskeyIdsLiveInsideTheEncryptedSessionAndGoWithIt() =
        runTest {
            val withIds = session.copy(passkeyIds = listOf("p1", "p2"))
            open().write(withIds)

            assertFalse("p1" in file.readBytes().decodeToString(), "not in the clear")
            val reopened = open()
            assertEquals(listOf("p1", "p2"), reopened.read()?.passkeyIds)

            reopened.clear()
            assertNull(open().read())
        }

    @Test
    fun aSessionStoredBeforeTheIdsExistedStillReads() =
        runTest {
            open().write(session)

            assertEquals(emptyList(), open().read()?.passkeyIds)
        }

    @Test
    fun theFileHoldsNoTokenInTheClear() =
        runTest {
            open().write(session)

            val contents = file.readBytes().decodeToString()
            assertFalse("refresh-secret" in contents)
            assertFalse("access-secret" in contents)
        }

    @Test
    fun aFileTheKeyCannotOpenReadsAsSignedOut() =
        runTest {
            open().write(session)

            // A new key, as after the Keystore entry was lost: the old file is replaced, not trusted.
            val otherKey = open(KEY + 1)
            assertNull(otherKey.read())
        }

    /** Stands in for the Keystore cipher: a keyed XOR with a key check byte, failing like GCM does on a wrong key. */
    private class XorCipher(
        private val key: Int,
    ) : SessionCipher {
        override fun encrypt(plain: ByteArray) = byteArrayOf(key.toByte()) + plain.map { (it.toInt() xor key).toByte() }

        override fun decrypt(sealed: ByteArray): ByteArray {
            if (sealed.firstOrNull() != key.toByte()) throw GeneralSecurityException("Wrong key")
            return sealed.drop(1).map { (it.toInt() xor key).toByte() }.toByteArray()
        }
    }

    private companion object {
        const val KEY = 0x5A
    }
}
