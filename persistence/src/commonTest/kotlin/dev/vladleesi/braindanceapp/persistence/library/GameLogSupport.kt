// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.GameLog
import dev.vladleesi.braindanceapp.data.library.GameLogDraft
import dev.vladleesi.braindanceapp.data.library.LibraryEntryChange
import dev.vladleesi.braindanceapp.data.library.LogRead
import dev.vladleesi.braindanceapp.data.library.LogSave
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

// What the tests of a game's log share.

internal val Harness.logs get() = OfflineGameLogs(repository)

internal suspend fun Harness.save(
    gameId: Long,
    change: LibraryEntryChange,
): LogSave = logs.save(gameId, change, GameLogDraft(GameLog(version = 0)))

internal suspend fun Harness.log(gameId: Long): GameLog = (logs.read(gameId) as LogRead.Found).log

internal fun text(value: String) = JsonPrimitive(value)

internal fun Harness.serverField(
    gameId: Long,
    name: String,
): String? = backend.entryFields(gameId)[name]?.jsonPrimitive?.content

/** A game in the collection that the device has read, and then no connection. */
internal suspend fun Harness.playingAndOffline(
    gameId: Long,
    fields: Map<String, JsonElement> = emptyMap(),
) {
    backend.serverSetStatus(gameId, "playing", fields)
    signInAndSync()
    repository.readGame(gameId)
    goOffline()
    pass(3.seconds)
}

/** Sends what waits and keeps the request on its way until the returned deferred completes. */
internal fun TestScope.sendAndHold(harness: Harness): CompletableDeferred<Unit> {
    // Every attempt made without a connection is over before the one to hold.
    harness.pass(1.minutes)
    val received = harness.backend.received.size
    var isHolding = false
    val held = CompletableDeferred<Unit>()
    harness.backend.gate = { route, _ ->
        if (route == "POST sync" && !isHolding) {
            isHolding = true
            held.await()
        }
    }
    harness.goOnline()
    // Not waited for here: it returns only when the request is answered.
    backgroundScope.launch { harness.repository.refreshNow() }
    harness.pass(1.seconds)
    assertTrue(isHolding, "the request is on its way")
    assertEquals(received, harness.backend.received.size, "and the server has not worked on it")
    return held
}

internal fun TestScope.syncNow(harness: Harness) {
    harness.goOnline()
    harness.pass(LONG_WAIT)
}
