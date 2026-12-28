// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SignUpKeyTest {
    @Test
    fun aKeyIs32BytesOfBase64urlWithoutPaddingAndNoTwoAreAlike() {
        val keys = List(KEYS) { SignUpKey.create() }

        assertEquals(KEYS, keys.toSet().size)
        keys.forEach {
            assertEquals(LENGTH, it.length)
            assertTrue(SHAPE.matches(it), it)
            assertFalse('=' in it || '+' in it || '/' in it, it)
        }
        @OptIn(ExperimentalEncodingApi::class)
        assertEquals(
            BYTES,
            Base64.UrlSafe
                .withPadding(Base64.PaddingOption.ABSENT)
                .decode(keys.first())
                .size,
        )
    }

    @Test
    fun theRequestsCarryTheKeyAndAnOldBackendIgnoresIt() {
        val start = Json.encodeToString(SignUpRequest.serializer(), SignUpRequest("a@b.test", "pw", signUpKey = KEY))
        val verify =
            Json.encodeToString(
                EmailCodeRequest.serializer(),
                EmailCodeRequest("a@b.test", "123456", null, KEY),
            )

        assertEquals(
            KEY,
            Json
                .parseToJsonElement(start)
                .jsonObject
                .getValue("sign_up_key")
                .toString()
                .trim('"'),
        )
        assertEquals(
            KEY,
            Json
                .parseToJsonElement(verify)
                .jsonObject
                .getValue("sign_up_key")
                .toString()
                .trim('"'),
        )
        // Backend 0.27.0 decodes these requests with `ignoreUnknownKeys` into classes that know no key.
        val oldBackend = Json { ignoreUnknownKeys = true }
        assertEquals("pw", oldBackend.decodeFromString(OldSignUp.serializer(), start).password)
        assertEquals("123456", oldBackend.decodeFromString(OldVerify.serializer(), verify).code)
    }

    @Serializable
    private class OldSignUp(
        val email: String,
        val password: String,
        @SerialName("display_name") val displayName: String? = null,
    )

    @Serializable
    private class OldVerify(
        val email: String,
        val code: String,
        @SerialName("device_name") val deviceName: String? = null,
    )

    private companion object {
        const val KEYS = 200
        const val LENGTH = 43
        val SHAPE = Regex("[A-Za-z0-9_-]{43}")
        const val BYTES = 32
        const val KEY = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQ"
    }
}
