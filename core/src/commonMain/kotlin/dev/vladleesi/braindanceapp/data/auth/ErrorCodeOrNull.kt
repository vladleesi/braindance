// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.data.api.backendJson
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.BadContentTypeFormatException
import kotlinx.io.IOException

/**
 * The backend's error `code`, or null when the body is not its error envelope or cannot be read. Only the failures a
 * bad answer causes count as no code. A body that does not decode raises an [IllegalArgumentException], a read that
 * breaks off raises an [IOException] on every target (Ktor wraps whatever the engine raised, even a browser's error
 * object), and a `Content-Type` header that does not parse raises a [BadContentTypeFormatException]. Nothing else is
 * caught, so the caller's own cancellation passes through and is never taken for an answer without a code.
 */
internal suspend fun HttpResponse.errorCodeOrNull(): String? =
    try {
        backendJson.decodeFromString<ErrorEnvelope>(bodyAsText()).error.code
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: IOException) {
        null
    } catch (_: BadContentTypeFormatException) {
        null
    }
