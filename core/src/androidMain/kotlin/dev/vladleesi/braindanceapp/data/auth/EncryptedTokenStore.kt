// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts and decrypts the session file. [KeystoreCipher] in the app; tests use a fake, since host tests have no
 * Android Keystore.
 */
interface SessionCipher {
    fun encrypt(plain: ByteArray): ByteArray

    /** Throws [GeneralSecurityException] when the data was not made with this key. */
    fun decrypt(sealed: ByteArray): ByteArray
}

/**
 * The session in a DataStore file, sealed with AES-256-GCM under a non-exportable Android Keystore key. Backups
 * exclude app files (`backup_rules.xml`, `data_extraction_rules.xml`), and the key never leaves the device, so a
 * session cannot move to another phone. A file the key cannot open, such as after the key was lost, reads as signed
 * out and is replaced on the next sign-in.
 */
class EncryptedTokenStore internal constructor(
    private val dataStore: DataStore<StoredSession?>,
) : TokenStore {
    constructor(context: Context) : this(create(context.filesDir.resolve(FILE_NAME), KeystoreCipher()))

    override suspend fun read(): StoredSession? = dataStore.data.first()

    override suspend fun write(session: StoredSession) {
        dataStore.updateData { session }
    }

    override suspend fun clear() {
        dataStore.updateData { null }
    }

    companion object {
        /** Under `files/datastore/`, which backups exclude. */
        private const val FILE_NAME = "datastore/session.bin"

        /**
         * One store per file per process; tests pass their own [scope] and cancel it to simulate a restart. The file
         * is free for another store only once [scope] has finished cancelling, so tests join it before reopening.
         */
        internal fun create(
            file: File,
            cipher: SessionCipher,
            scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
        ): DataStore<StoredSession?> =
            DataStoreFactory.create(
                serializer = SessionSerializer(cipher),
                corruptionHandler = ReplaceFileCorruptionHandler { null },
                scope = scope,
                produceFile = { file },
            )
    }
}

internal class SessionSerializer(
    private val cipher: SessionCipher,
) : Serializer<StoredSession?> {
    override val defaultValue: StoredSession? = null

    override suspend fun readFrom(input: InputStream): StoredSession? {
        val sealed = input.readBytes()
        if (sealed.isEmpty()) return null
        return try {
            Json.decodeFromString<StoredSession>(cipher.decrypt(sealed).decodeToString())
        } catch (error: GeneralSecurityException) {
            throw CorruptionException("The session file cannot be opened", error)
        } catch (error: IllegalArgumentException) {
            throw CorruptionException("The session file is not a session", error)
        }
    }

    override suspend fun writeTo(
        t: StoredSession?,
        output: OutputStream,
    ) {
        if (t == null) return
        output.write(cipher.encrypt(Json.encodeToString(t).encodeToByteArray()))
    }
}

/** AES-256-GCM with a random 12-byte IV per write, stored before the ciphertext. */
internal class KeystoreCipher(
    private val alias: String = KEY_ALIAS,
) : SessionCipher {
    override fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return cipher.iv + cipher.doFinal(plain)
    }

    override fun decrypt(sealed: ByteArray): ByteArray {
        if (sealed.size <= IV_BYTES) throw GeneralSecurityException("Too short")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES))
        return cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec
                .Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "braindance_session"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val TAG_BITS = 128
        const val IV_BYTES = 12
    }
}
