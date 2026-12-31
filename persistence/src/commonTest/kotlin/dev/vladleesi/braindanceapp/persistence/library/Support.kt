// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.analytics.Analytics
import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.library.LibraryChanges
import dev.vladleesi.braindanceapp.data.library.LibraryEntry
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryGame
import dev.vladleesi.braindanceapp.data.library.LibraryList
import dev.vladleesi.braindanceapp.data.library.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.library.LibraryPage
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.ListItem
import dev.vladleesi.braindanceapp.data.library.ListRequest
import dev.vladleesi.braindanceapp.data.library.ShelfEntry
import dev.vladleesi.braindanceapp.data.library.ShelfRequest
import dev.vladleesi.braindanceapp.persistence.BraindanceDatabase
import dev.vladleesi.braindanceapp.persistence.newTestDatabaseFiles
import dev.vladleesi.braindanceapp.persistence.open
import dev.vladleesi.braindanceapp.persistence.removeEverything
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/** Runs [body] with a harness over a fresh database, in virtual time, and cleans up whatever it left. */
internal fun harnessTest(
    limits: RunLimits = RunLimits(),
    analytics: Analytics = noAnalytics,
    body: suspend TestScope.(Harness) -> Unit,
): TestResult =
    runTest {
        val harness = Harness(this, limits = limits, analytics = analytics)
        try {
            body(harness)
        } finally {
            harness.cleanUp()
        }
    }

/** Signs in and lets the first sync run to its end. */
internal fun Harness.signInAndSync(user: String = "user-a") {
    signIn(user)
    settle()
    pass(PAST_DEBOUNCE)
}

internal val PAST_DEBOUNCE = 100.milliseconds

/** Makes every request fail as when there is no connection. */
internal fun Harness.goOffline() {
    backend.script = { _, _ -> Scripted.Unreachable }
}

internal fun Harness.goOnline() {
    backend.script = { _, _ -> null }
}

internal suspend fun Harness.entry(gameId: Long): EntryRow? = inspect { db, _, _ -> db.entries().get(gameId) }

internal suspend fun Harness.pendingRows(): List<PendingRow> =
    inspect { db, _, _ -> db.queue().due(Long.MAX_VALUE, 10_000) }

internal suspend fun Harness.pendingFor(
    kind: String,
    key: String,
): PendingRow? = inspect { db, _, _ -> db.pending().get(kind, key) }

internal suspend fun Harness.syncState(): SyncStateRow = inspect { db, _, _ -> checkNotNull(db.syncState().get()) }

internal suspend fun Harness.list(id: String): ListRow? = inspect { db, _, _ -> db.lists().get(id) }

internal suspend fun Harness.item(
    listId: String,
    gameId: Long,
): ListItemRow? = inspect { db, _, _ -> db.listItems().get(listId, gameId) }

internal suspend fun Harness.game(id: Long): GameRow? = inspect { db, _, _ -> db.games().get(id) }

/** One page of the collection (or a wishlist or status), read through the repository. */
internal suspend fun LibraryRepository.page(
    sort: LibrarySort = LibrarySort.Added,
    wishlist: Boolean = false,
    status: LibraryStatus? = null,
    query: String? = null,
    cursor: String? = null,
    shown: Int = 0,
): LibraryRead<LibraryPage<ShelfEntry>> = shelf(ShelfRequest(wishlist, status, sort, query, cursor, shown))

internal fun <T> LibraryRead<T>.value(): T = (this as LibraryRead.Value).value

internal val LONG_WAIT = 20.minutes

/** Runs [body] with a store over a fresh database that belongs to `u`, with no repository or backend. */
internal fun storeTest(body: suspend TestScope.(LibraryStore, BraindanceDatabase, TestClock) -> Unit): TestResult =
    runTest {
        val files = newTestDatabaseFiles()
        val database = files.open(StandardTestDispatcher(testScheduler))
        val clock = TestClock(testScheduler)
        val store = LibraryStore(database, clock, Random(1))
        store.initialize("u")
        try {
            body(store, database, clock)
        } finally {
            database.close()
            files.removeEverything()
        }
    }

internal fun entryOf(
    id: Long,
    status: String?,
    removed: Boolean = false,
    version: Long = 1,
    addedAt: String = "2026-12-01T10:00:00Z",
    notes: String? = null,
): LibraryEntry =
    LibraryEntry(
        igdbGameId = id,
        status = status,
        notes = notes,
        removed = removed,
        version = version,
        addedAt = addedAt,
        updatedAt = addedAt,
    )

internal fun changesOf(
    entries: List<LibraryEntry> = emptyList(),
    lists: List<LibraryList> = emptyList(),
    items: List<ListItem> = emptyList(),
    games: List<LibraryGame> = emptyList(),
    cursor: String = "1",
    hasMore: Boolean = false,
): LibraryChanges = LibraryChanges(entries, lists, items, games, cursor, hasMore)

internal fun serverList(
    id: String,
    name: String?,
    deleted: Boolean = false,
    isPublic: Boolean = false,
): LibraryList = LibraryList(id, name, null, 0, deleted, 1, "2026-12-01T10:00:00Z", "2026-12-01T10:00:00Z", isPublic)

internal const val LIST_A = "aaaaaaaa-0000-4000-8000-000000000001"
internal const val LIST_B = "bbbbbbbb-0000-4000-8000-000000000002"

/** The pending change of the entry for [gameId], after a change made while offline. */
internal suspend fun Harness.pendingEntry(gameId: Long): PendingRow? = pendingFor(KIND_ENTRY, gameId.toString())

/** The limits of a default account: 5,000 games, 50 lists, 1,000 games per list, 5,000 games on lists in all. */
internal fun Harness.seedAtCaps() {
    (1L..5_000L).forEach { id ->
        backend.game(id, "Game $id")
        backend.serverSetStatus(
            id,
            listOf("playing", "completed", "backlog", "paused", "dropped", "wishlist")[(id % 6).toInt()],
        )
    }
    (1..50).forEach { index ->
        val id = "00000000-0000-4000-8000-${index.toString().padStart(12, '0')}"
        backend.serverCreateList(id, "List $index")
        (1L..100L).forEach { game -> backend.serverAddToList(id, (index - 1) * 100L + game) }
    }
}

/** The failure the player was told about, or null when the notice is not a failure or there is none. */
internal fun Harness.failure(): LibraryFailure? =
    (repository.notice.value?.content as? LibraryNoticeContent.Failed)?.failure

/** Holds the [index]-th request of [route] before the server works on it, until the returned deferred completes. */
internal fun Harness.hold(
    route: String,
    index: Int = 1,
): CompletableDeferred<Unit> {
    val held = CompletableDeferred<Unit>()
    val before = backend.gate
    backend.gate = { r, i ->
        before(r, i)
        if (r == route && i == index) held.await()
    }
    return held
}

/** Holds the answer to the [index]-th request of [route]: the server has done it and the device has not heard. */
internal fun Harness.holdAfterApply(
    route: String,
    index: Int = 1,
): CompletableDeferred<Unit> {
    val held = CompletableDeferred<Unit>()
    val before = backend.gateAfterApply
    backend.gateAfterApply = { r, i ->
        before(r, i)
        if (r == route && i == index) held.await()
    }
    return held
}

/** The `sent_revision` marks of every change waiting, by entity key. */
internal suspend fun Harness.marks(): Map<String, Long?> = pendingRows().associate { it.entityKey to it.sentRevision }

/** Makes every request of [route] answer with [scripted], from the [from]-th on. */
internal fun Harness.scriptFrom(
    route: String,
    from: Int,
    scripted: Scripted,
) {
    backend.script = { r, i -> if (r == route && i >= from) scripted else null }
}

/** The games on list [listId], as the player sees them, in the order the list shows them. */
internal suspend fun Harness.listGameIds(listId: String): List<Long> =
    repository
        .listGames(ListRequest(listId, LibrarySort.Added, null, null))
        .value()
        .page.items
        .map { it.gameId }

/**
 * Lets virtual time pass in small steps until [runs] runs have finished since the harness began, and then lets what
 * that run left to do finish. Waiting for a run and not for a time keeps a test from looking at the state after the
 * next run has already begun.
 */
internal fun Harness.passUntilRuns(
    runs: Int,
    limit: Duration = 1.minutes,
) {
    var waited = Duration.ZERO
    while (reports.size < runs && waited < limit) {
        pass(STEP)
        waited += STEP
    }
    check(reports.size >= runs) { "only ${reports.size} runs finished in $limit" }
    settle()
}

private val STEP = 100.milliseconds

/** Lets time pass until the server has received [posts] requests of `POST sync`. */
internal fun Harness.passUntilPosts(posts: Int) {
    var waited = Duration.ZERO
    while (backend.count("POST sync") < posts && waited < 1.minutes) {
        pass(STEP)
        waited += STEP
    }
    settle()
}
