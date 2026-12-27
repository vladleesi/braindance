// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.create
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecItemNotFound
import platform.Security.errSecNotAvailable
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData
import platform.posix.memcpy

/**
 * The session as one generic-password Keychain item, readable after the first unlock since boot (so a refresh can run
 * in the background) and never synced or restored to another device (`ThisDeviceOnly`).
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class KeychainTokenStore(
    private val service: String = SERVICE,
) : TokenStore {
    override suspend fun read(): StoredSession? =
        withContext(Dispatchers.IO) {
            val bytes = copyData() ?: return@withContext null
            try {
                Json.decodeFromString<StoredSession>(bytes.decodeToString())
            } catch (
                @Suppress("SwallowedException") error: SerializationException,
            ) {
                // Not a session this version can read: treat as signed out and replace it on the next sign-in.
                delete()
                null
            }
        }

    override suspend fun write(session: StoredSession) {
        withContext(Dispatchers.IO) {
            delete()
            val payload = Json.encodeToString(session).encodeToByteArray()
            val status =
                withQuery(
                    kSecValueData to payload.toNSData(),
                    kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
                ) { SecItemAdd(it, null) }
            check(status == errSecSuccess) { "Keychain write failed: $status" }
        }
    }

    override suspend fun clear() {
        withContext(Dispatchers.IO) { delete() }
    }

    /** Whether this process has a Keychain; bare test binaries on the Simulator do not, unlike the app. */
    internal fun isAvailable(): Boolean = withQuery { SecItemDelete(it) } != errSecNotAvailable

    private fun delete() {
        val status = withQuery { SecItemDelete(it) }
        check(status == errSecSuccess || status == errSecItemNotFound) { "Keychain delete failed: $status" }
    }

    private fun copyData(): ByteArray? =
        memScoped {
            val result = alloc<CFTypeRefVar>()
            val status =
                withQuery(kSecReturnData to kCFBooleanTrue, kSecMatchLimit to kSecMatchLimitOne) {
                    SecItemCopyMatching(it, result.ptr)
                }
            if (status == errSecItemNotFound) return null
            check(status == errSecSuccess) { "Keychain read failed: $status" }
            val data = CFBridgingRelease(result.value) as? NSData ?: return null
            data.toByteArray()
        }

    /** Runs [block] with a query for this item plus [extra] attributes, releasing what it retained. */
    private fun <T> withQuery(
        vararg extra: Pair<CFStringRef?, Any?>,
        block: (CFMutableDictionaryRef?) -> T,
    ): T {
        val retained = mutableListOf<CFTypeRef?>()
        val query =
            CFDictionaryCreateMutable(
                null,
                (extra.size + BASE_ATTRIBUTES).convert(),
                kCFTypeDictionaryKeyCallBacks.ptr,
                kCFTypeDictionaryValueCallBacks.ptr,
            )

        fun add(
            key: CFStringRef?,
            value: Any?,
        ) {
            val ref: CFTypeRef? =
                when (value) {
                    is String -> CFBridgingRetain(NSString.create(string = value)).also(retained::add)
                    is NSData -> CFBridgingRetain(value).also(retained::add)
                    else -> value as CFTypeRef?
                }
            CFDictionaryAddValue(query, key, ref)
        }
        add(kSecClass, kSecClassGenericPassword)
        add(kSecAttrService, service)
        add(kSecAttrAccount, ACCOUNT)
        extra.forEach { (key, value) -> add(key, value) }
        return try {
            block(query)
        } finally {
            retained.forEach { CFRelease(it) }
            CFRelease(query)
        }
    }

    private companion object {
        const val SERVICE = "dev.vladleesi.braindanceapp.session"
        const val ACCOUNT = "current"
        const val BASE_ATTRIBUTES = 3
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun ByteArray.toNSData(): NSData = usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val bytes = ByteArray(length.toInt())
    if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), this.bytes, length) }
    return bytes
}
