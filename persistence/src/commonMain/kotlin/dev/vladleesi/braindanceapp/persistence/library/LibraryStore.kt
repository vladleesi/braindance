// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.withWriteTransaction
import dev.vladleesi.braindanceapp.data.library.LibraryChanges
import dev.vladleesi.braindanceapp.data.library.LibraryList
import dev.vladleesi.braindanceapp.data.library.LibraryOverview
import dev.vladleesi.braindanceapp.data.library.SyncChangeResult
import dev.vladleesi.braindanceapp.data.library.SyncResponse
import dev.vladleesi.braindanceapp.data.repository.LibraryFailure
import dev.vladleesi.braindanceapp.data.repository.LibraryGameFacts
import dev.vladleesi.braindanceapp.persistence.BraindanceDatabase
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The answer to a local change: stored, or refused before anything was queued. */
internal sealed interface WriteResult {
    data object Done : WriteResult

    data class Refused(
        val failure: LibraryFailure,
    ) : WriteResult
}

/** Which entity a pending change is for: the key of its row, and the list and game it names. */
internal data class PendingTarget(
    val kind: String,
    val key: String,
    val listId: String?,
    val gameId: Long?,
) {
    companion object {
        fun entry(gameId: Long) = PendingTarget(KIND_ENTRY, gameId.toString(), null, gameId)

        fun list(id: String) = PendingTarget(KIND_LIST, id, id, null)

        fun item(
            listId: String,
            gameId: Long,
        ) = PendingTarget(KIND_LIST_ITEM, "$listId/$gameId", listId, gameId)
    }
}

/** What applying the answer to a push changed that the caller must act on. */
internal class PushEffects(
    /** The notice of the last change the server rejected, or null. Only the last one of a run is posted. */
    val failure: LibraryFailure?,
    /** A cap rejection says the caps the device knows are out of date. */
    val capsStale: Boolean,
    /** Whether the server's state was written, which makes the repository's revision grow. */
    val serverChanged: Boolean,
    /** Games whose standing may differ from what the screens hold. */
    val touchedGames: Set<Long>,
    /** Whether the answer broke the contract by leaving a change without a result. */
    val unmatched: Int,
)

/** What applying one page of the feed changed. */
internal class PageEffects(
    val listGone: Boolean,
    val touchedGames: Set<Long>,
    val changed: Boolean,
)

/** The feed answered with something its contract does not allow, such as a live list without a name. */
internal class FeedContractException(
    message: String,
) : Exception(message)

/**
 * The changes one request carries. It reads as the list of [PendingRow]s, and [known] names those whose key the server
 * has delivered or answered with before, by kind and entity key.
 */
internal class SentBatch(
    private val rows: List<PendingRow>,
    private val known: Set<Pair<String, String>>,
) : List<PendingRow> by rows {
    fun isKnown(row: PendingRow): Boolean = (row.kind to row.entityKey) in known

    // A list equals any list with the same rows, and the delegation does not carry that over.
    override fun equals(other: Any?): Boolean = rows == other

    override fun hashCode(): Int = rows.hashCode()

    override fun toString(): String = rows.toString()
}

/**
 * The library's rows and everything that changes more than one of them together. Each public operation is one
 * transaction, so a failure or a cancellation leaves the database as it was before.
 */
@Suppress("TooManyFunctions", "LargeClass")
internal class LibraryStore(
    private val database: BraindanceDatabase,
    private val clock: Clock,
    private val random: Random = Random.Default,
) {
    private val entries = database.entries()
    private val games = database.games()
    private val lists = database.lists()
    private val items = database.listItems()
    private val itemCounts = database.listItemCounts()
    private val queue = database.queue()
    private val pending = database.pending()
    private val state = database.syncState()

    private fun now(): Long = clock.now().toEpochMilliseconds()

    // Ownership and state

    suspend fun syncState(): SyncStateRow? = state.get()

    suspend fun pendingCount(): Int = pending.count()

    /** Writes the owner of a new database. The first sync starts from nothing at generation 1. */
    suspend fun initialize(owner: String) {
        state.upsert(
            SyncStateRow(
                ownerUserId = owner,
                cursor = null,
                generation = 1,
                resyncing = true,
                firstSyncDone = false,
                lastPullAt = null,
                lastFullSyncAt = null,
                capsAt = null,
                capsEtag = null,
                capsGames = null,
                capsLists = null,
                capsGamesPerList = null,
                capsListGamesTotal = null,
                nextSeq = 1,
                failures = 0,
                retryAt = null,
                driftResyncAt = null,
            ),
        )
    }

    suspend fun saveState(row: SyncStateRow) = state.upsert(row)

    // Local changes

    suspend fun setStatus(
        gameId: Long,
        status: String,
        restoreFields: String?,
        /** What the game's page showed of it, for a game the server's own facts have not reached yet. */
        hint: LibraryGameFacts? = null,
    ): WriteResult =
        database.withWriteTransaction {
            val sync = checkNotNull(state.get())
            val row = entries.get(gameId)
            val onShelf = row != null && row.shelf != SHELF_ABSENT
            val cap = sync.capsGames
            if (!onShelf && cap != null && entries.countOnShelves() >= cap) {
                return@withWriteTransaction WriteResult.Refused(LibraryFailure.LibraryFull(cap))
            }
            val now = now()
            val restore = if (onShelf) null else restoreFields
            entries.upsert(
                EntryRow(
                    gameId = gameId,
                    shelf = if (status == WISHLIST) SHELF_WISHLIST else SHELF_COLLECTION,
                    status = status,
                    fields = if (onShelf) row.fields else normalizedFields(restore),
                    addedAt = if (onShelf) row.addedAt else now,
                    serverStatus = row?.serverStatus,
                    serverFields = row?.serverFields,
                    serverAddedAt = row?.serverAddedAt,
                    serverVersion = row?.serverVersion,
                    seenGeneration = row?.seenGeneration ?: sync.generation,
                ),
            )
            val set =
                buildMap<String, JsonElement> {
                    putAll(parseObject(restore))
                    put("status", JsonPrimitive(status))
                }
            merge(PendingTarget.entry(gameId), JsonObject(set), removed = false, now)
            dropEntryIfNoop(gameId)
            hint?.let { storeHint(gameId, it) }
            WriteResult.Done
        }

    /** Takes the game off its shelf and returns the optional fields it had, so that taking it back can restore them. */
    suspend fun removeEntry(gameId: Long): String? =
        database.withWriteTransaction {
            val row = entries.get(gameId) ?: return@withWriteTransaction null
            val old = row.fields
            entries.upsert(row.copy(shelf = SHELF_ABSENT, status = null))
            merge(PendingTarget.entry(gameId), EMPTY_OBJECT, removed = true, now())
            dropEntryIfNoop(gameId)
            old
        }

    suspend fun createList(
        id: String,
        name: String,
        description: String?,
    ): WriteResult =
        database.withWriteTransaction {
            val sync = checkNotNull(state.get())
            val cap = sync.capsLists
            if (cap != null && lists.countPresent() >= cap) {
                return@withWriteTransaction WriteResult.Refused(LibraryFailure.ListLimit(cap))
            }
            val now = now()
            lists.upsert(
                ListRow(id, true, name, description, now, null, null, null, sync.generation),
            )
            merge(PendingTarget.list(id), listFields(name, description), removed = false, now)
            WriteResult.Done
        }

    suspend fun editList(
        id: String,
        name: String,
        description: String?,
    ): WriteResult =
        database.withWriteTransaction {
            val row =
                lists.get(id)?.takeIf { it.present }
                    ?: return@withWriteTransaction WriteResult.Refused(LibraryFailure.ListGone)
            lists.upsert(row.copy(name = name, description = description))
            merge(PendingTarget.list(id), listFields(name, description), removed = false, now())
            dropListIfNoop(id)
            WriteResult.Done
        }

    /** Hides the list, drops the changes waiting for its games, and queues its delete. Returns the list's name. */
    suspend fun deleteList(id: String): String? =
        database.withWriteTransaction {
            val row = lists.get(id)?.takeIf { it.present } ?: return@withWriteTransaction null
            lists.upsert(row.copy(present = false))
            items.hideForList(id)
            pending.deleteItemsOfList(id)
            merge(PendingTarget.list(id), EMPTY_OBJECT, removed = true, now())
            row.name
        }

    suspend fun setOnList(
        listId: String,
        gameId: Long,
        on: Boolean,
        hint: LibraryGameFacts? = null,
    ): WriteResult =
        database.withWriteTransaction {
            val sync = checkNotNull(state.get())
            val list =
                lists.get(listId)?.takeIf { it.present }
                    ?: return@withWriteTransaction WriteResult.Refused(LibraryFailure.ListGone)
            val item = items.get(listId, gameId)
            if (on == (item?.present == true)) return@withWriteTransaction WriteResult.Done
            if (on) {
                val perList = sync.capsGamesPerList
                if (perList != null && itemCounts.countInList(listId) >= perList) {
                    return@withWriteTransaction WriteResult.Refused(LibraryFailure.ListFull(list.name, perList))
                }
                val total = sync.capsListGamesTotal
                if (total != null && itemCounts.countInAllLists() >= total) {
                    return@withWriteTransaction WriteResult.Refused(LibraryFailure.ListItemsFull(total))
                }
            }
            val now = now()
            items.upsert(
                ListItemRow(
                    listId = listId,
                    gameId = gameId,
                    present = on,
                    addedAt = if (on) now else item?.addedAt ?: now,
                    serverPresent = item?.serverPresent ?: false,
                    serverAddedAt = item?.serverAddedAt,
                    seenGeneration = item?.seenGeneration ?: sync.generation,
                    serverSeen = item?.serverSeen ?: false,
                ),
            )
            merge(PendingTarget.item(listId, gameId), EMPTY_OBJECT, removed = !on, now)
            dropItemIfNoop(listId, gameId)
            if (on) hint?.let { storeHint(gameId, it) }
            WriteResult.Done
        }

    /**
     * Remembers a game's name and cover from a game page, but only for a game this account already holds, in an entry
     * or on a list, and only until the server's own facts arrive. Returns whether it was kept: a game that is only
     * being looked at leaves nothing behind.
     */
    suspend fun rememberFacts(
        gameId: Long,
        facts: LibraryGameFacts,
    ): Boolean =
        database.withWriteTransaction {
            if (entries.get(gameId) == null && items.countForGame(gameId) == 0) return@withWriteTransaction false
            storeHint(gameId, facts)
            true
        }

    /** The facts a page gave, kept for a game the server's own facts have not reached. */
    private suspend fun storeHint(
        gameId: Long,
        facts: LibraryGameFacts,
    ) {
        if (games.get(gameId)?.fromServer == true) return
        val generation = state.get()?.generation ?: 0
        games.upsert(
            GameRow(
                gameId,
                facts.name,
                facts.name.lowercase(),
                if (facts.adult) null else facts.coverUrl,
                null,
                null,
                null,
                facts.adult,
                false,
                generation,
            ),
        )
    }

    /**
     * Merges a change into the one waiting for its entity: later fields win, a removal drops the fields, and the order
     * of first creation is kept so that a list is made before its games are put on it.
     */
    private suspend fun merge(
        target: PendingTarget,
        set: JsonObject,
        removed: Boolean,
        now: Long,
    ) {
        val (kind, key, listId, gameId) = target
        val existing = pending.get(kind, key)
        val seq =
            existing?.seq ?: run {
                val sync = checkNotNull(state.get())
                state.upsert(sync.copy(nextSeq = sync.nextSeq + 1))
                sync.nextSeq
            }
        val fields =
            when {
                removed -> EMPTY_OBJECT
                existing != null && !existing.removed -> JsonObject(parseObject(existing.fields) + set)
                else -> set
            }
        pending.upsert(
            PendingRow(
                kind = kind,
                entityKey = key,
                listId = listId,
                gameId = gameId,
                fields = fields.toString(),
                removed = removed,
                modifiedAt = now,
                revision = (existing?.revision ?: 0) + 1,
                sentRevision = existing?.sentRevision,
                attempts = existing?.attempts ?: 0,
                nextAttemptAt = existing?.nextAttemptAt ?: 0,
                seq = seq,
            ),
        )
    }

    /** A change that leaves the entry as the server holds it is no change, unless a request is in flight. */
    private suspend fun dropEntryIfNoop(gameId: Long) {
        val row = entries.get(gameId) ?: return
        val change = pending.get(KIND_ENTRY, gameId.toString()) ?: return
        val same =
            if (row.shelf == SHELF_ABSENT) {
                row.serverStatus == null
            } else {
                row.status == row.serverStatus && normalizedFields(row.fields) == normalizedFields(row.serverFields)
            }
        if (same && change.sentRevision == null) {
            pending.delete(KIND_ENTRY, gameId.toString())
            if (row.shelf == SHELF_ABSENT) entries.delete(gameId)
        }
    }

    private suspend fun dropListIfNoop(id: String) {
        val row = lists.get(id) ?: return
        val change = pending.get(KIND_LIST, id) ?: return
        if (row.matchesServer() && change.sentRevision == null) pending.delete(KIND_LIST, id)
    }

    private fun ListRow.matchesServer(): Boolean =
        present && serverName != null && name == serverName && description == serverDescription

    private suspend fun dropItemIfNoop(
        listId: String,
        gameId: Long,
    ) {
        val row = items.get(listId, gameId) ?: return
        val key = "$listId/$gameId"
        val change = pending.get(KIND_LIST_ITEM, key) ?: return
        if (row.present == row.serverPresent && change.sentRevision == null) {
            pending.delete(KIND_LIST_ITEM, key)
            if (!row.present) items.delete(listId, gameId)
        }
    }

    private fun listFields(
        name: String,
        description: String?,
    ): JsonObject =
        JsonObject(
            mapOf(
                "name" to JsonPrimitive(name),
                "description" to (description?.let { JsonPrimitive(it) } ?: JsonNull),
            ),
        )

    // Push

    /**
     * The changes to send now: due, oldest first, at most [maxChanges], and a game on a list never before the list
     * itself. Marks each as sent at its current revision. A mark stays until an answer for that change is applied,
     * because a request whose answer was lost may have been applied: the mark says the server may hold that revision.
     * Marks of changes this batch does not pick stay too, and the ones it picks are marked again at their revision.
     */
    suspend fun nextBatch(
        maxChanges: Int,
        fits: (List<PendingRow>, PendingRow) -> Boolean,
    ): SentBatch =
        database.withWriteTransaction {
            val due = queue.due(now(), DUE_SCAN_LIMIT)
            val chosen = ArrayList<PendingRow>()
            for (row in due) {
                if (chosen.size >= maxChanges) break
                if (row.kind == KIND_LIST_ITEM && !listIsKnownToServer(row, chosen)) continue
                if (!fits(chosen, row)) break
                chosen += row
            }
            // Read with the marks, in this transaction: what the server delivered or answered about a key is a fact
            // the change must carry, whatever happens to the row afterwards.
            val known = chosen.filter { hasBeenSeenOnServer(it) }.map { it.kind to it.entityKey }.toSet()
            chosen.forEach { queue.markSent(it.kind, it.entityKey) }
            SentBatch(chosen.map { it.copy(sentRevision = it.revision) }, known)
        }

    /**
     * Whether the server has ever delivered or answered with what [row] changes. A game or list has a server version
     * from then on, which survives a deletion the feed delivers and a sweep with a change waiting. It is not the send
     * mark: that stays after a request that failed to reach the server, and a change made offline is a genuine create.
     */
    private suspend fun hasBeenSeenOnServer(row: PendingRow): Boolean =
        when (row.kind) {
            KIND_ENTRY -> entries.get(checkNotNull(row.gameId))?.serverVersion != null
            KIND_LIST -> lists.get(row.entityKey)?.serverVersion != null
            else -> items.get(checkNotNull(row.listId), checkNotNull(row.gameId))?.serverSeen == true
        }

    private suspend fun listIsKnownToServer(
        item: PendingRow,
        chosen: List<PendingRow>,
    ): Boolean {
        val listId = checkNotNull(item.listId)
        val create = pending.get(KIND_LIST, listId)
        if (create == null) return true
        // A list change waiting with the server not having the list means its creation is still to come.
        val list = lists.get(listId)
        if (list?.serverName != null) return true
        return chosen.any { it.kind == KIND_LIST && it.entityKey == listId }
    }

    /** The time the next change that is not due yet becomes due. */
    suspend fun nextDueAt(): Long? = queue.earliestAttempt()

    /** Makes every waiting change due now, for a request the player made. */
    suspend fun makeAllDue() = queue.makeDueBy(now())

    /** Applies what the server answered for [sent]. [sent] has the revision each change was sent at. */
    suspend fun applyResults(
        sent: List<PendingRow>,
        response: SyncResponse,
    ): PushEffects =
        database.withWriteTransaction {
            val byKey = response.results.associateBy { resultKey(it) }
            var failure: LibraryFailure? = null
            var capsStale = false
            var serverChanged = false
            var unmatched = 0
            val touched = HashSet<Long>()
            val ordered = sent.sortedBy { order(it.kind) }
            for (row in ordered) {
                val current = pending.get(row.kind, row.entityKey) ?: continue
                val result = byKey[row.kind to row.entityKey]
                if (result == null) {
                    unmatched += 1
                    keepSent(current)
                    continue
                }
                row.gameId?.let { touched += it }
                when (result.outcome) {
                    OUTCOME_APPLIED, OUTCOME_IGNORED ->
                        if (accepted(row, current, result)) {
                            serverChanged = true
                        } else {
                            unmatched += 1
                        }
                    OUTCOME_REJECTED -> {
                        val rejected = rejected(current, result.error)
                        failure = rejected.failure ?: failure
                        capsStale = capsStale || rejected.capsStale
                        serverChanged = true
                    }
                    OUTCOME_DEFERRED -> defer(current)
                    // An outcome this app does not know says nothing about the change, so it waits as if unanswered.
                    else -> {
                        unmatched += 1
                        keepSent(current)
                    }
                }
            }
            PushEffects(failure, capsStale, serverChanged, touched, unmatched)
        }

    /**
     * The server could not decide now, and did nothing: the change waits for its backoff, and nothing is in flight.
     * One residual: a change whose earlier request was lost after the server applied it, and which the server then
     * answers as deferred, loses its mark although the server holds the earlier revision. The same run's pull repairs
     * the shadow in the usual case, and the risk was judged low enough to leave.
     */
    suspend fun defer(row: PendingRow) {
        val attempts = row.attempts + 1
        val wait = SyncBackoff.delay(attempts, random)
        pending.upsert(
            row.copy(sentRevision = null, attempts = attempts, nextAttemptAt = now() + wait.inWholeMilliseconds),
        )
    }

    /**
     * The answer said too little to settle the change, so the server may or may not hold it: it waits for its backoff
     * and goes again, with its mark kept so that a reversal the player makes meanwhile is not dropped as a no-op.
     */
    private suspend fun keepSent(row: PendingRow) {
        val attempts = row.attempts + 1
        val wait = SyncBackoff.delay(attempts, random)
        pending.upsert(row.copy(attempts = attempts, nextAttemptAt = now() + wait.inWholeMilliseconds))
    }

    /**
     * A change the server refuses alone, whatever it is sent with, such as one that is too large: it waits for its own
     * backoff and the rest go on. The server answers every refusal of a whole request before it writes, so nothing of
     * it was applied and its mark is cleared. Residual: a mark set by an earlier request that was lost after the server
     * applied it goes too, which could let a reversal made meanwhile be dropped. It needs a lost answer and then a
     * refusal of that very change, and was judged too unlikely to be worth a second mark.
     */
    suspend fun isolate(row: PendingRow) =
        database.withWriteTransaction {
            val current = pending.get(row.kind, row.entityKey) ?: return@withWriteTransaction
            val attempts = current.attempts + 1
            val wait = SyncBackoff.delay(attempts, random)
            pending.upsert(
                current.copy(
                    sentRevision = null,
                    attempts = attempts,
                    nextAttemptAt = now() + wait.inWholeMilliseconds,
                ),
            )
        }

    /** Drops a change the server refused as invalid, back to the server's state, unless a newer one was merged. */
    suspend fun discard(row: PendingRow): LibraryFailure? =
        database.withWriteTransaction {
            val current = pending.get(row.kind, row.entityKey) ?: return@withWriteTransaction null
            rejected(current, error = null).failure
        }

    /** Whether the answer settled the change. False: it said too little, and the change waits to be sent again. */
    private suspend fun accepted(
        sent: PendingRow,
        current: PendingRow,
        result: SyncChangeResult,
    ): Boolean {
        val unchanged = current.sentRevision == current.revision
        return when (current.kind) {
            KIND_ENTRY -> acceptedEntry(sent, current, result, unchanged)
            KIND_LIST -> acceptedList(sent, current, result, unchanged)
            else -> acceptedItem(sent, current, result, unchanged)
        }
    }

    private suspend fun acceptedEntry(
        sent: PendingRow,
        current: PendingRow,
        result: SyncChangeResult,
        unchanged: Boolean,
    ): Boolean {
        val gameId = checkNotNull(current.gameId)
        val row = entries.get(gameId)
        val entry = result.entry
        if (entry == null) {
            // The server answers `ignored` with no entry for a removal of a game it has no row for, and for a set it
            // judged against a deletion it no longer keeps (the change said `known`). Either way the game is absent on
            // the server. Nothing else comes without an entry.
            if (result.outcome == OUTCOME_IGNORED) {
                if (unchanged) {
                    pending.delete(KIND_ENTRY, current.entityKey)
                    entries.delete(gameId)
                } else {
                    row?.let {
                        entries.upsert(
                            it.copy(serverStatus = null, serverFields = null, serverAddedAt = null),
                        )
                    }
                    pending.upsert(current.copy(sentRevision = null))
                    dropEntryIfNoop(gameId)
                }
                return true
            }
            keepSent(current)
            return false
        }
        val generation = checkNotNull(state.get()).generation
        val present = !entry.removed && entry.status != null
        val fields = if (present) entry.fieldsJson() else null
        val addedAt = parseServerTime(entry.addedAt)
        val shadowed =
            EntryRow(
                gameId = gameId,
                shelf = row?.shelf ?: SHELF_ABSENT,
                status = row?.status,
                fields = row?.fields,
                addedAt = row?.addedAt ?: addedAt,
                serverStatus = if (present) entry.status else null,
                serverFields = fields,
                serverAddedAt = if (present) addedAt else null,
                serverVersion = entry.version,
                seenGeneration = generation,
            )
        if (unchanged) {
            pending.delete(KIND_ENTRY, current.entityKey)
            if (present) {
                entries.upsert(
                    shadowed.copy(
                        shelf = shelfOf(entry.status),
                        status = entry.status,
                        fields = fields,
                        addedAt = addedAt,
                    ),
                )
            } else {
                entries.delete(gameId)
            }
        } else {
            entries.upsert(shadowed)
            pending.upsert(current.copy(sentRevision = null))
            dropEntryIfNoop(gameId)
        }
        return true
    }

    private suspend fun acceptedList(
        sent: PendingRow,
        current: PendingRow,
        result: SyncChangeResult,
        unchanged: Boolean,
    ): Boolean {
        val id = checkNotNull(current.listId)
        if (sent.removed) {
            // The delete itself was sent, so the list is gone for good whatever the answer says.
            purgeList(id)
            return true
        }
        val list = result.list
        if (list == null) {
            keepSent(current)
            return false
        }
        if (list.deleted) {
            purgeList(id)
            return true
        }
        val row = lists.get(id) ?: return true
        val generation = checkNotNull(state.get()).generation
        val shadowed =
            row.copy(
                serverName = list.name,
                serverDescription = list.description,
                serverVersion = list.version,
                seenGeneration = generation,
            )
        if (unchanged) {
            lists.upsert(shadowed.copy(name = list.name, description = list.description))
            pending.delete(KIND_LIST, current.entityKey)
        } else {
            // A change merged after this one was sent stays. A delete merged meanwhile keeps the row hidden, and goes
            // out next: the server now has the list, so there is something to delete.
            lists.upsert(shadowed)
            pending.upsert(current.copy(sentRevision = null))
            if (!current.removed) dropListIfNoop(id)
        }
        return true
    }

    @Suppress("CyclomaticComplexMethod", "ReturnCount")
    private suspend fun acceptedItem(
        sent: PendingRow,
        current: PendingRow,
        result: SyncChangeResult,
        unchanged: Boolean,
    ): Boolean {
        val listId = checkNotNull(current.listId)
        val gameId = checkNotNull(current.gameId)
        val row = items.get(listId, gameId)
        val item = result.item
        if (item == null) {
            if (result.outcome != OUTCOME_IGNORED) {
                keepSent(current)
                return false
            }
            // `ignored` without an item: an add that a removal at or after it beats, so the game is not on the list. Or
            // a removal of a game that is absent, or that a newer add beats: it is on the list if the shadow says so.
            if (unchanged) {
                if (sent.removed) revert(current) else items.delete(listId, gameId)
                pending.delete(KIND_LIST_ITEM, current.entityKey)
            } else {
                if (!sent.removed && row != null) {
                    items.upsert(row.copy(serverPresent = false, serverAddedAt = null))
                }
                pending.upsert(current.copy(sentRevision = null))
                dropItemIfNoop(listId, gameId)
            }
            return true
        }
        if (!unchanged) {
            if (row != null) {
                items.upsert(
                    row.copy(
                        serverPresent = !item.removed,
                        serverAddedAt = parseServerTime(item.addedAt),
                        serverSeen = true,
                    ),
                )
            }
            pending.upsert(current.copy(sentRevision = null))
            dropItemIfNoop(listId, gameId)
            return true
        }
        pending.delete(KIND_LIST_ITEM, current.entityKey)
        when {
            row == null -> Unit
            item.removed -> items.delete(listId, gameId)
            else -> {
                val addedAt = parseServerTime(item.addedAt)
                items.upsert(
                    row.copy(
                        present = lists.get(listId)?.present != false,
                        addedAt = addedAt,
                        serverPresent = true,
                        serverAddedAt = addedAt,
                        seenGeneration = checkNotNull(state.get()).generation,
                        serverSeen = true,
                    ),
                )
            }
        }
        return true
    }

    private class Rejection(
        val failure: LibraryFailure?,
        val capsStale: Boolean,
    )

    /**
     * The server refused the change. If nothing newer was merged since it was sent, the change is dropped, what the
     * player sees goes back to the server's state, and a notice follows. If the player acted again, their newer
     * intent stays, with no revert and no notice, and goes out next: the refusal was about what they have already moved
     * past. A list the server will not have is purged either way, and the player hears of it unless they deleted it.
     */
    @Suppress("CyclomaticComplexMethod")
    private suspend fun rejected(
        current: PendingRow,
        error: String?,
    ): Rejection {
        val sync = checkNotNull(state.get())
        val newer = current.sentRevision != current.revision
        val listName = current.listId?.let { lists.get(it)?.name }
        val deletedByPlayer = current.kind == KIND_LIST && current.removed
        val capsStale = error in CAP_ERRORS
        when (error) {
            ERROR_LIST_LIMIT -> {
                current.listId?.let { purgeList(it) }
                return Rejection(if (deletedByPlayer) null else LibraryFailure.ListLimit(sync.capsLists), capsStale)
            }
            ERROR_LIST_DELETED -> {
                current.listId?.let { purgeList(it) }
                return Rejection(if (deletedByPlayer) null else LibraryFailure.ListGone, capsStale)
            }
            ERROR_LIST_NOT_FOUND -> {
                current.listId?.let { purgeList(it) }
                return Rejection(LibraryFailure.ListGone, capsStale)
            }
        }
        if (newer) {
            pending.upsert(current.copy(sentRevision = null))
            when (current.kind) {
                KIND_ENTRY -> dropEntryIfNoop(checkNotNull(current.gameId))
                KIND_LIST -> if (!current.removed) dropListIfNoop(checkNotNull(current.listId))
                else -> dropItemIfNoop(checkNotNull(current.listId), checkNotNull(current.gameId))
            }
            return Rejection(null, capsStale)
        }
        pending.delete(current.kind, current.entityKey)
        revert(current)
        val failure =
            when (error) {
                ERROR_LIBRARY_FULL -> LibraryFailure.LibraryFull(sync.capsGames)
                ERROR_LIST_FULL -> LibraryFailure.ListFull(listName, sync.capsGamesPerList)
                ERROR_LIST_ITEMS_FULL -> LibraryFailure.ListItemsFull(sync.capsListGamesTotal)
                ERROR_GAME_NOT_FOUND -> LibraryFailure.GameNotAddable
                else -> LibraryFailure.Other
            }
        return Rejection(failure, capsStale)
    }

    /** Puts what the player sees back to what the server holds, or removes what the server never had. */
    private suspend fun revert(current: PendingRow) {
        when (current.kind) {
            KIND_ENTRY -> {
                val gameId = checkNotNull(current.gameId)
                val row = entries.get(gameId) ?: return
                if (row.serverStatus == null) {
                    entries.delete(gameId)
                } else {
                    entries.upsert(
                        row.copy(
                            shelf = shelfOf(row.serverStatus),
                            status = row.serverStatus,
                            fields = row.serverFields,
                            addedAt = row.serverAddedAt ?: row.addedAt,
                        ),
                    )
                }
            }
            KIND_LIST -> {
                val id = checkNotNull(current.listId)
                val row = lists.get(id) ?: return
                if (row.serverName == null) {
                    purgeList(id)
                } else {
                    lists.upsert(row.copy(present = true, name = row.serverName, description = row.serverDescription))
                    items.restoreForList(id)
                }
            }
            else -> {
                val listId = checkNotNull(current.listId)
                val gameId = checkNotNull(current.gameId)
                val row = items.get(listId, gameId) ?: return
                if (row.serverPresent) {
                    items.upsert(row.copy(present = true, addedAt = row.serverAddedAt ?: row.addedAt))
                } else {
                    items.delete(listId, gameId)
                }
            }
        }
    }

    /** Removes a list, its games, and every change waiting for either. */
    private suspend fun purgeList(id: String) {
        lists.delete(id)
        items.deleteForList(id)
        pending.deleteForList(id)
    }

    private fun shelfOf(status: String?): Int =
        when (status) {
            null -> SHELF_ABSENT
            WISHLIST -> SHELF_WISHLIST
            else -> SHELF_COLLECTION
        }

    private fun order(kind: String): Int =
        when (kind) {
            KIND_LIST -> 0
            KIND_ENTRY -> 1
            else -> 2
        }

    private fun resultKey(result: SyncChangeResult): Pair<String, String> =
        result.kind to
            when (result.kind) {
                KIND_ENTRY -> result.igdbGameId.toString()
                KIND_LIST -> result.id.orEmpty()
                else -> "${result.listId}/${result.igdbGameId}"
            }

    // Pull

    /**
     * Applies one page of the feed and its cursor in one transaction, so a crash between pages resumes at the last
     * page that fully applied. A change for something with a local change waiting only updates what the server holds.
     */
    suspend fun applyPage(page: LibraryChanges): PageEffects =
        database.withWriteTransaction {
            // The cursor is stored and sent back as it is, so one that is not what the contract allows is never kept.
            if (!CURSOR_FORMAT.matches(page.cursor)) throw FeedContractException("The feed's cursor is not valid")
            val sync = checkNotNull(state.get())
            val generation = sync.generation
            val now = now()
            var listGone = false
            val touched = HashSet<Long>()
            page.games.forEach { game ->
                val id = game.igdbGameId ?: return@forEach
                games.upsert(gameRow(id, game, generation))
            }
            for (list in page.lists) {
                if (applyList(list, generation)) listGone = true
            }
            for (entry in page.entries) {
                applyEntry(entry, generation)
                touched += entry.igdbGameId
            }
            for (item in page.listItems) {
                applyItem(item, generation)
                touched += item.igdbGameId
            }
            var next = sync.copy(cursor = page.cursor, lastPullAt = now)
            if (!page.hasMore && sync.resyncing) {
                sweep(generation)
                next = next.copy(resyncing = false, lastFullSyncAt = now)
            }
            state.upsert(next)
            PageEffects(
                listGone,
                touched,
                changed = page.entries.isNotEmpty() || page.lists.isNotEmpty() || page.listItems.isNotEmpty(),
            )
        }

    private fun gameRow(
        id: Long,
        game: dev.vladleesi.braindanceapp.data.library.LibraryGame,
        generation: Long,
    ): GameRow {
        val release = game.release
        return GameRow(
            gameId = id,
            name = game.name,
            nameKey = game.name.lowercase(),
            coverUrl = if (game.adult) null else game.cover?.url,
            releaseDate = release?.date,
            releasePrecision = release?.precision,
            releaseEnd = release?.let { releaseEnd(it.date, it.precision) },
            adult = game.adult,
            fromServer = true,
            seenGeneration = generation,
        )
    }

    /** Returns whether a list with changes waiting was deleted on the server, which the player is told about. */
    private suspend fun applyList(
        list: LibraryList,
        generation: Long,
    ): Boolean {
        val change = pending.get(KIND_LIST, list.id)
        if (list.deleted) {
            val hadWork = (change != null && !change.removed) || pending.countItemsOfList(list.id) > 0
            purgeList(list.id)
            return hadWork
        }
        val name = list.name ?: throw FeedContractException("A live list has no name")
        val row = lists.get(list.id)
        val created = parseServerTime(list.createdAt)
        val shadowed =
            ListRow(
                id = list.id,
                present = row?.present ?: true,
                name = row?.name ?: name,
                description = row?.description ?: list.description,
                createdAt = created,
                serverName = name,
                serverDescription = list.description,
                serverVersion = list.version,
                seenGeneration = generation,
            )
        lists.upsert(
            if (change ==
                null
            ) {
                shadowed.copy(name = name, description = list.description, createdAt = created)
            } else {
                shadowed.copy(
                    createdAt =
                        row?.createdAt ?: created,
                )
            },
        )
        return false
    }

    private suspend fun applyEntry(
        entry: dev.vladleesi.braindanceapp.data.library.LibraryEntry,
        generation: Long,
    ) {
        val gameId = entry.igdbGameId
        val change = pending.get(KIND_ENTRY, gameId.toString())
        val row = entries.get(gameId)
        val present = !entry.removed && entry.status != null
        if (!present) {
            if (change == null) {
                entries.delete(gameId)
            } else if (row != null) {
                entries.upsert(
                    row.copy(
                        serverStatus = null,
                        serverFields = null,
                        serverAddedAt = null,
                        serverVersion = entry.version,
                        seenGeneration = generation,
                    ),
                )
            }
            return
        }
        val addedAt = parseServerTime(entry.addedAt)
        val fields = entry.fieldsJson()
        val shadowed =
            EntryRow(
                gameId = gameId,
                shelf = row?.shelf ?: SHELF_ABSENT,
                status = row?.status,
                fields = row?.fields,
                addedAt = row?.addedAt ?: addedAt,
                serverStatus = entry.status,
                serverFields = fields,
                serverAddedAt = addedAt,
                serverVersion = entry.version,
                seenGeneration = generation,
            )
        entries.upsert(
            if (change == null) {
                shadowed.copy(shelf = shelfOf(entry.status), status = entry.status, fields = fields, addedAt = addedAt)
            } else {
                shadowed
            },
        )
    }

    private suspend fun applyItem(
        item: dev.vladleesi.braindanceapp.data.library.ListItem,
        generation: Long,
    ) {
        val key = "${item.listId}/${item.igdbGameId}"
        val change = pending.get(KIND_LIST_ITEM, key)
        val row = items.get(item.listId, item.igdbGameId)
        if (item.removed) {
            if (change == null) {
                items.delete(item.listId, item.igdbGameId)
            } else if (row != null) {
                items.upsert(
                    row.copy(
                        serverPresent = false,
                        serverAddedAt = null,
                        seenGeneration = generation,
                        serverSeen = true,
                    ),
                )
            }
            return
        }
        val addedAt = parseServerTime(item.addedAt)
        val hidden = lists.get(item.listId)?.present == false
        items.upsert(
            ListItemRow(
                listId = item.listId,
                gameId = item.igdbGameId,
                present = if (change == null) !hidden else row?.present ?: false,
                addedAt = if (change == null) addedAt else row?.addedAt ?: addedAt,
                serverPresent = true,
                serverAddedAt = addedAt,
                seenGeneration = generation,
                serverSeen = true,
            ),
        )
    }

    /** Deletes what the finished full resync did not see, except what has a change waiting. */
    private suspend fun sweep(generation: Long) {
        entries.sweep(generation)
        items.sweep(generation)
        lists.sweep(generation)
        items.deleteOrphans()
        games.sweep(generation)
    }

    /** Starts a full resync from nothing: existing rows keep showing until the new pass ends and sweeps the rest. */
    suspend fun startResync() =
        database.withWriteTransaction {
            val sync = checkNotNull(state.get())
            state.upsert(sync.copy(generation = sync.generation + 1, cursor = null, resyncing = true))
        }

    /** Starts a full resync that drift between this device and the server asked for, and notes the time it did. */
    suspend fun startDriftResync(now: Long) =
        database.withWriteTransaction {
            val sync = checkNotNull(state.get())
            state.upsert(
                sync.copy(generation = sync.generation + 1, cursor = null, resyncing = true, driftResyncAt = now),
            )
        }

    // Caps

    suspend fun applyOverview(
        overview: LibraryOverview,
        etag: String?,
    ) = database.withWriteTransaction {
        val sync = checkNotNull(state.get())
        state.upsert(
            sync.copy(
                capsAt = now(),
                capsEtag = etag,
                capsGames = overview.limits.games,
                capsLists = overview.limits.lists,
                capsGamesPerList = overview.limits.gamesPerList,
                capsListGamesTotal = overview.limits.listGamesTotal,
            ),
        )
    }

    /** Forgets the overview's version, so that the next answer carries its body. */
    suspend fun forgetOverviewEtag() =
        database.withWriteTransaction {
            val sync = checkNotNull(state.get())
            state.upsert(sync.copy(capsEtag = null))
        }

    suspend fun overviewNotModified(etag: String?) =
        database.withWriteTransaction {
            val sync = checkNotNull(state.get())
            state.upsert(sync.copy(capsAt = now(), capsEtag = etag ?: sync.capsEtag))
        }

    /** Marks the first sync complete: the feed and the account's limits are both here. */
    suspend fun completeFirstSync() =
        database.withWriteTransaction {
            val sync = checkNotNull(state.get())
            if (!sync.firstSyncDone) state.upsert(sync.copy(firstSyncDone = true))
        }

    suspend fun noteRun(
        failures: Int,
        retryAt: Long?,
    ) = database.withWriteTransaction {
        val sync = state.get() ?: return@withWriteTransaction
        state.upsert(sync.copy(failures = failures, retryAt = retryAt))
    }

    companion object {
        const val WISHLIST = "wishlist"
        const val OUTCOME_APPLIED = "applied"
        const val OUTCOME_IGNORED = "ignored"
        const val OUTCOME_REJECTED = "rejected"
        const val OUTCOME_DEFERRED = "deferred"
        const val ERROR_LIBRARY_FULL = "library_full"
        const val ERROR_LIST_LIMIT = "list_limit_reached"
        const val ERROR_LIST_DELETED = "list_deleted"
        const val ERROR_LIST_NOT_FOUND = "list_not_found"
        const val ERROR_LIST_FULL = "list_full"
        const val ERROR_LIST_ITEMS_FULL = "list_items_full"
        const val ERROR_GAME_NOT_FOUND = "game_not_found"
        private const val DUE_SCAN_LIMIT = 2_000

        /** What the contract allows of a feed cursor: opaque text of base64url characters, at most 72. */
        private val CURSOR_FORMAT = Regex("[A-Za-z0-9_-]{1,72}")
        private val CAP_ERRORS = setOf(ERROR_LIBRARY_FULL, ERROR_LIST_LIMIT, ERROR_LIST_FULL, ERROR_LIST_ITEMS_FULL)
    }
}

/** How long to wait before a change or a run is tried again: 5 s, 15 s, 1 min, 5 min, then 15 min, with jitter. */
internal object SyncBackoff {
    private val steps = listOf(5.seconds, 15.seconds, 1.minutes, 5.minutes, 15.minutes)
    private const val JITTER = 0.2

    fun base(attempts: Int): Duration = steps[(attempts - 1).coerceIn(0, steps.lastIndex)]

    fun delay(
        attempts: Int,
        random: Random,
    ): Duration = base(attempts) * (1 - JITTER + 2 * JITTER * random.nextDouble())
}
