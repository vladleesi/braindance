// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.data.api.backendJson
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException

/**
 * The backend's error `code`, or null when the body is not its error envelope or cannot be read. The caller's own
 * cancellation passes through: it is rethrown in a clause of its own, so a cancelled read is never taken for an answer
 * without a code.
 */
internal suspend fun HttpResponse.errorCodeOrNull(): String? =
    try {
        backendJson.decodeFromString<ErrorEnvelope>(bodyAsText()).error.code
    } catch (error: CancellationException) {
        throw error
    } catch (
        @Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception,
    ) {
        null
    }
