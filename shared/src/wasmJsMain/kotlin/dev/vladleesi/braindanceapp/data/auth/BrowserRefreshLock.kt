// SPDX-License-Identifier: MPL-2.0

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
