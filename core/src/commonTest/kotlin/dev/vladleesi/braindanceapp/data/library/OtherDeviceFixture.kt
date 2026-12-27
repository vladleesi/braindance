// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * A tab whose picture of a game is older than the server's, because another device changed the game since. The fake
 * backend plays that device: [FakeLibraryBackend.changedElsewhere] and [FakeLibraryBackend.removedElsewhere] change the
 * entry with no request seen here.
 */
internal abstract class OtherDeviceFixture : RepositoryFixture() {
    protected val savePrefix = "PATCH v1/me/library/7"
    protected val askPrefix = "GET v1/me/games/7"
    protected val entryPrefix = "GET v1/me/library/7"
    protected val removalPrefix = "DELETE v1/me/library/7"

    protected fun saves() = backend.requestsLike(savePrefix)

    protected fun asks() = backend.requestsLike(askPrefix)

    protected fun removals() = backend.requestsLike(removalPrefix)

    /** Every request that changes an entry, in the order it was sent. */
    protected fun entryWrites() = backend.seen.filter { it.path.startsWith("v1/me/library/") && it.method != "GET" }

    /** Holds the requests whose text starts with [prefix] until the returned gate completes. */
    protected fun hold(prefix: String): CompletableDeferred<Unit> =
        CompletableDeferred<Unit>().also { backend.gates[prefix] = it }

    /** The status a save sent, as the backend writes it. */
    protected fun Seen.sentStatus(): String? = (body?.get("status") as? JsonPrimitive)?.content

    /** The header a request names [version] with. */
    protected fun etag(version: Long?) = "\"$version\""

    /** The server holds the rating and the notes the player gave the entry. */
    protected fun givenNotes() {
        backend.fields[GAME] = mutableMapOf("rating" to JsonPrimitive("great"), "notes" to JsonPrimitive("Sam died"))
    }

    /** Another device sets the status of the entry, keeping the notes it has, so the entry has a new version. */
    protected fun anotherDeviceSets(status: String) {
        givenNotes()
        backend.changedElsewhere(GAME, status)
    }

    protected fun assertTheEntryIsStillThere(
        status: String,
        message: String,
    ) {
        assertEquals(status, backend.statuses[GAME], message)
        assertEquals("great", backend.fields[GAME]?.get("rating")?.content, "$message: the rating")
        assertEquals("Sam died", backend.fields[GAME]?.get("notes")?.content, "$message: the notes")
    }

    /** The change was refused: the notice says so and offers no Undo. The tests check what the server still holds. */
    protected fun assertRefused(message: String) {
        assertEquals(LibraryNoticeContent.Failed(LibraryFailure.Other), noticeContent(), message)
        assertFalse(repository.notice.value?.canUndo == true, "$message: nothing is left to take back")
    }

    protected companion object {
        const val SECOND_GAME = 8L
    }
}
