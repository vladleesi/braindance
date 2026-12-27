// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.vladleesi.braindanceapp.data.auth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.promise
import kotlin.js.Promise

/**
 * Serializes refreshes across this site's tabs with the Web Locks API. Tabs share the refresh cookie, and the backend
 * ends a session whose refresh token is used twice, so two tabs refreshing at the same moment would sign the user
 * out. Each waiting tab sends the cookie the previous one received. Browsers without Web Locks refresh unguarded.
 *
 * It covers every request a page sends that sets or clears the cookie: a refresh, the completion of a sign-in, an
 * attempt of a sign-out's revoke, and the endings of a session. So two tabs never send two of them at the same
 * moment, and what one wrote to the signed-in flag is there for the next to read. The step before a provider sign-in
 * takes it too, so that it waits for a revoke on the wire. Web Locks are not reentrant, so nothing that needs an
 * access token may run inside it: that request could wait for a refresh, and the refresh for this lock.
 */
class BrowserRefreshLock : RefreshLock {
    @OptIn(DelicateCoroutinesApi::class)
    override suspend fun <T> withLock(block: suspend () -> T): T {
        if (!hasWebLocks()) return block()
        val acquired = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        requestLock(LOCK_NAME) {
            acquired.complete(Unit)
            // The lock is held until this promise settles: when this tab's refresh ends or is cancelled.
            GlobalScope.promise {
                release.await()
                null
            }
        }
        try {
            acquired.await()
            return block()
        } finally {
            release.complete(Unit)
        }
    }

    private companion object {
        const val LOCK_NAME = "braindance-refresh"
    }
}

private fun hasWebLocks(): Boolean = js("typeof navigator !== 'undefined' && !!navigator.locks")

private fun requestLock(
    name: String,
    callback: () -> Promise<JsAny?>,
): Unit = js("{ navigator.locks.request(name, callback); }")
