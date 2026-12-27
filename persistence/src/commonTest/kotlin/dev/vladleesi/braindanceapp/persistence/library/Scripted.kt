// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

/** What the fake server answers to one request instead of its own logic. */
internal sealed interface Scripted {
    /**
     * An error status in the backend's envelope. Every answer of the backend carries a code: [code], or the one the
     * backend gives its status when it names none (for example `payload_too_large` for 413).
     */
    class Status(
        val status: Int,
        val code: String? = null,
        val retryAfter: Int? = null,
    ) : Scripted

    /** What a proxy or gateway in front of the backend answers: a status and no error body at all. */
    class Gateway(
        val status: Int,
        val retryAfter: Int? = null,
    ) : Scripted

    /** The server applies the request, but the answer is lost on the way. */
    data object LostAfterApply : Scripted

    /** The server applies the request, then a proxy answers [status] without the server's body, as on a timeout. */
    class GatewayAfterApply(
        val status: Int,
    ) : Scripted

    /** The server applies the request, and what arrives is a 200 that is not the server's answer. */
    data object GarbageAfterApply : Scripted

    /** The request never arrives. */
    data object Unreachable : Scripted

    /** The feed's answer is the normal one, with this text as its cursor: a server that broke its contract. */
    class WithCursor(
        val cursor: String,
    ) : Scripted
}
