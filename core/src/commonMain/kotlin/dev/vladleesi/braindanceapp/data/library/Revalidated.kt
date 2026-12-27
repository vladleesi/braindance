// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import io.ktor.client.request.get

/** An answer, or "not modified" for a matching `If-None-Match`. [etag] is what to send next time. */
sealed interface Revalidated<out T> {
    data class Fresh<T>(
        val value: T,
        val etag: String?,
    ) : Revalidated<T>

    data class NotModified(
        val etag: String?,
    ) : Revalidated<Nothing>
}
