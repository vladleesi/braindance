// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.library

import io.ktor.http.HttpStatusCode

/** What the fake answers: a status, a body, and headers. */
data class Reply(
    val status: HttpStatusCode,
    val body: String = "{}",
    val headers: Map<String, String> = emptyMap(),
)
