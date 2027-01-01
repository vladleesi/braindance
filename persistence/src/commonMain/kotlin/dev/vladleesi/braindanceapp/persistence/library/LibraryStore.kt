// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.withWriteTransaction
import dev.vladleesi.braindanceapp.analytics.AnalyticsEvent
import dev.vladleesi.braindanceapp.analytics.PublicContent
import dev.vladleesi.braindanceapp.data.library.GameLog
import dev.vladleesi.braindanceapp.data.library.LibraryChanges
import dev.vladleesi.braindanceapp.data.library.LibraryEntry
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryGame
import dev.vladleesi.braindanceapp.data.library.LibraryGameFacts
import dev.vladleesi.braindanceapp.data.library.LibraryList
import dev.vladleesi.braindanceapp.data.library.LibraryOverview
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.ListGameKey
import dev.vladleesi.braindanceapp.data.library.ListItem
import dev.vladleesi.braindanceapp.data.library.LogProblem
import dev.vladleesi.braindanceapp.data.library.LogSave
import dev.vladleesi.braindanceapp.data.library.SyncChangeResult
import dev.vladleesi.braindanceapp.data.library.SyncResponse
import dev.vladleesi.braindanceapp.persistence.BraindanceDatabase
import dev.vladleesi.braindanceapp.persistence.EMPTY_OBJECT
import dev.vladleesi.braindanceapp.persistence.normalizedJson
import dev.vladleesi.braindanceapp.persistence.parseObject
import dev.vladleesi.braindanceapp.persistence.parseServerTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlin.random.Random
import kotlin.time.Clock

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
    private val itemRows = database.listItemRows()
    private val itemCounts = database.listItemCounts()
    private val queue = database.queue()
    private val pending = database.pending()
    private val state = database.syncState()

    /**
     * What visit counting must know and the database does not keep, in memory and per account, changed inside the
     * transaction of the write that causes it so that a batch reads a waiting change and its marks together.
     * [removedOnServer]: games the phone knew the server held when the player removed them, or whose removal the server
     * answered as applied. A removal of a game that Undo put back keeps it. [putBack]: games Undo put back, whether or
     * not the server held them, until the player's own add by hand. Both together make an Undo that is no add.
     */
    private val removedOnServer = MutableStateFlow(emptySet<Long>())
    private val putBack = MutableStateFlow(emptySet<Long>())

    /** Games whose log an Undo sends again and the server has not answered for. */
    private val restoredByUndo = MutableStateFlow(emptySet<Long>())

    /**
     * The waiting changes, by [PendingRow.seq], of games that start over, until the server takes their clears. The
     * fields do not tell such a change from a save of the whole log, which must never lose a day to a refusal. So this
     * is in memory, and after a restart the change counts as a save.
     */
    private val startingOver = MutableStateFlow(emptySet<Long>())

    private fun now(): Long = clock.now().toEpochMilliseconds()

    /**
     * Runs [block] as one write transaction with a ledger of the date keys it changes. Every write of a row that a page
     * shows goes through the ledger's helpers, so [DateLedger.changed] at the end of [block] is what pages read before
     * must stop trusting. A transaction that throws leaves the database as it was and reports nothing.
     */
    private suspend fun <T> dateTransaction(block: suspend DateLedger.() -> T): T =
        database.withWriteTransaction { DateLedger().block() }

    private fun DateLedger.done(): WriteResult = WriteResult.Done(changed())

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
        /** The player took back the removal of a game that is off the shelf, with Undo. */
        undoOfRemoval: Boolean = false,
    ): WriteResult =
        dateTransaction {
            val sync = checkNotNull(state.get())
            val row = entries.get(gameId)
            val onShelf = row != null && row.shelf != SHELF_ABSENT
            if (!onShelf) libraryFull()?.let { return@dateTransaction it }
            val now = now()
            val restore = if (onShelf) null else restoreFields
            val shelf = if (status == WISHLIST) SHELF_WISHLIST else SHELF_COLLECTION
            val waiting = pending.get(KIND_ENTRY, gameId.toString())
            // A game the player removed and adds again by hand starts with an empty log. The add takes the place of a
            // removal the server has not answered for, so it has to clear every field itself.
            val startsOver = waiting?.removed == true && !undoOfRemoval
            // A change the server has not seen leaves its own date in force when the game ends where the server holds
            // it. A crossing, or a return after a removal, is dated by the server again, so by now until it says.
            val unsent = waiting?.sentRevision == null
            val sameShelfAsServer = row?.serverStatus != null && shelfOf(row.serverStatus) == shelf
            val keepsServerDate = unsent && sameShelfAsServer
            val staysOnSameShelf = onShelf && row.shelf == shelf
            putEntry(
                row,
                EntryRow(
                    gameId = gameId,
                    shelf = shelf,
                    status = status,
                    fields = if (onShelf) row.fields else normalizedJson(restore),
                    // The server dates a game again when it enters the library or crosses between the wishlist and the
                    // collection, so the page does not show the other side's date until the server's arrives.
                    addedAt =
                        when {
                            keepsServerDate -> row.serverAddedAt ?: now
                            staysOnSameShelf -> row.addedAt
                            else -> now
                        },
                    serverStatus = row?.serverStatus,
                    serverFields = row?.serverFields,
                    serverAddedAt = row?.serverAddedAt,
                    serverVersion = row?.serverVersion,
                    seenGeneration = row?.seenGeneration ?: sync.generation,
                ),
            )
            val set =
                buildMap<String, JsonElement> {
                    if (startsOver) putAll(EMPTY_LOG)
                    putAll(parseObject(restore))
                    put(STATUS_FIELD, JsonPrimitive(status))
                }
            merge(PendingTarget.entry(gameId), JsonObject(set), removed = false, now)
            if (startsOver) startingOver.update { it + waiting.seq }
            dropEntryIfNoop(gameId)
            hint?.let { storeHint(gameId, it) }
            // Only the player's own press from outside the library ends the mark. A move, a removal or a later Undo of
            // the same game does not.
            if (undoOfRemoval) {
                putBack.update { it + gameId }
                restoredByUndo.update { it + gameId }
            } else if (!onShelf) {
                putBack.update { it - gameId }
                restoredByUndo.update { it - gameId }
            }
            done()
        }

    /** The refusal of one more game, or null while the library has room. */
    private suspend fun libraryFull(): WriteResult.Refused? {
        val cap = checkNotNull(state.get()).capsGames ?: return null
        if (entries.countOnShelves() < cap) return null
        return WriteResult.Refused(LibraryFailure.LibraryFull(cap))
    }

    /** Takes the game off its shelf and returns what an undo of that needs. */
    suspend fun removeEntry(gameId: Long): RemovedEntry =
        dateTransaction {
            val row = entries.get(gameId) ?: return@dateTransaction RemovedEntry(null, null, false, changed())
            val waiting = pending.get(KIND_ENTRY, gameId.toString())?.takeIf { !it.removed }
            removedOnServer.update {
                when {
                    row.serverStatus != null -> it + gameId
                    gameId in putBack.value -> it
                    else -> it - gameId
                }
            }
            putEntry(row, row.copy(shelf = SHELF_ABSENT, status = null))
            merge(PendingTarget.entry(gameId), EMPTY_OBJECT, removed = true, now())
            dropEntryIfNoop(gameId)
            val isDropped = pending.get(KIND_ENTRY, gameId.toString()) == null
            RemovedEntry(row.withServerValues(waiting), waiting, isDropped, changed())
        }

    /** Puts a removed game back on the shelf of [status], for an Undo of the removal [removed] tells of. */
    suspend fun takeBackRemoval(
        gameId: Long,
        status: String,
        removed: RemovedEntry,
        restoreFields: Boolean,
        hint: LibraryGameFacts?,
    ): WriteResult {
        restoreUnheardRemoval(gameId, removed, hint)?.let { return it }
        val taken = removed.overWhatIsHeld(entries.get(gameId))
        return setStatus(
            gameId,
            // A newer status of the server's stays too, within the collection.
            taken?.status?.takeIf { status != WISHLIST } ?: status,
            removed.fieldsToSendAgain(taken).takeIf { restoreFields },
            hint,
            undoOfRemoval = true,
        )
    }

    /**
     * Takes back a removal the server has not heard of as if it was never pressed: the entry and the change that waited
     * for it come back as they were, cleared fields and their times included, and nothing is queued that did not wait
     * before. Where the server never held the game and a pull has since brought the copy another device made, the
     * change that waited goes back over that copy, with its own times. Null when the server may have the removal, or
     * has one from elsewhere, so the entry has to be sent again.
     */
    private suspend fun restoreUnheardRemoval(
        gameId: Long,
        removed: RemovedEntry,
        hint: LibraryGameFacts?,
    ): WriteResult? =
        dateTransaction {
            val before = removed.row?.takeIf { it.shelf != SHELF_ABSENT } ?: return@dateTransaction null
            val row = entries.get(gameId)
            val current = pending.get(KIND_ENTRY, gameId.toString())
            val waiting = removed.waiting
            // A dropped removal is of a game the server did not hold, so one back with nothing waiting is its copy.
            val isAddedElsewhere = removed.isDropped && current == null && row != null && row.shelf != SHELF_ABSENT
            if (!isAddedElsewhere && !isUnheard(removed, before, row, current)) return@dateTransaction null
            if (isAddedElsewhere && waiting == null) return@dateTransaction null
            // The server's side of the row is what an answer or a pull has brought since the removal.
            val held = row ?: before.copy(seenGeneration = checkNotNull(state.get()).generation)
            if (waiting == null && held.serverStatus == null) return@dateTransaction null
            if (!isAddedElsewhere) libraryFull()?.let { return@dateTransaction it }
            if (isAddedElsewhere) {
                layOver(held, checkNotNull(waiting))
            } else if (waiting != null) {
                putEntry(
                    row,
                    held.copy(
                        shelf = before.shelf,
                        status = before.status,
                        fields = before.fields,
                        addedAt = before.addedAt,
                    ),
                )
                pending.upsert(
                    waiting.copy(
                        revision = (current?.revision ?: waiting.revision) + 1,
                        sentRevision = current?.sentRevision,
                        attempts = current?.attempts ?: waiting.attempts,
                        nextAttemptAt = current?.nextAttemptAt ?: waiting.nextAttemptAt,
                        seq = current?.seq ?: waiting.seq,
                    ),
                )
            } else {
                pending.delete(KIND_ENTRY, gameId.toString())
                putEntry(
                    row,
                    held.copy(
                        shelf = shelfOf(held.serverStatus),
                        status = held.serverStatus,
                        fields = held.serverFields,
                        addedAt = held.serverAddedAt ?: before.addedAt,
                    ),
                )
            }
            putBack.update { it + gameId }
            dropEntryIfNoop(gameId)
            hint?.let { storeHint(gameId, it) }
            done()
        }

    /** Puts the change that waited before a removal over [row], the copy the server holds. */
    private suspend fun DateLedger.layOver(
        row: EntryRow,
        waiting: PendingRow,
    ) {
        val set = parseObject(waiting.fields)
        val status = (set[STATUS_FIELD] as? JsonPrimitive)?.contentOrNull ?: row.status
        val fields = JsonObject(parseObject(row.fields) + (set - STATUS_FIELD))
        putEntry(row, row.copy(shelf = shelfOf(status), status = status, fields = normalizedJson(fields)))
        pending.upsert(waiting.copy(revision = waiting.revision + 1))
    }

    private fun isUnheard(
        removed: RemovedEntry,
        before: EntryRow,
        row: EntryRow?,
        current: PendingRow?,
    ): Boolean {
        if (row != null && row.shelf != SHELF_ABSENT) return false
        if (current == null) return removed.isDropped
        // A mark at this revision says the removal went out. A game the server held then and holds no longer was
        // removed on another device since.
        val isRemovedElsewhere = before.serverStatus != null && row?.serverStatus == null
        return current.removed && current.sentRevision != current.revision && !isRemovedElsewhere
    }

    /**
     * Writes the fields the player changed to a game in the collection, and queues only those, so that a field this
     * device holds no copy of is never cleared on the server. Nothing is written for a game not in the collection, or
     * when [replacesUnseen] says that this device's copy changed under the player. The answer comes with what moved.
     */
    suspend fun saveLog(
        gameId: Long,
        edits: JsonObject,
        replacesUnseen: (GameLog) -> Boolean,
    ): Pair<LogSave, ChangedDates> =
        dateTransaction {
            val row =
                entries.get(gameId)?.takeIf { it.shelf == SHELF_COLLECTION }
                    ?: return@dateTransaction LogSave.Failed(LogProblem.NotInCollection) to changed()
            val shown = row.withServerValues(pending.get(KIND_ENTRY, gameId.toString()))
            if (replacesUnseen(shown.toGameLog())) {
                return@dateTransaction LogSave.Failed(LogProblem.ChangedElsewhere) to changed()
            }
            val status = (edits[STATUS_FIELD] as? JsonPrimitive)?.contentOrNull ?: shown.status
            val fields = JsonObject(parseObject(shown.fields) + (edits - STATUS_FIELD))
            putEntry(row, row.copy(status = status, fields = normalizedJson(fields)))
            merge(PendingTarget.entry(gameId), edits, removed = false, now())
            dropEntryIfNoop(gameId)
            LogSave.Saved to changed()
        }

    suspend fun createList(
        id: String,
        name: String,
        description: String?,
    ): WriteResult =
        dateTransaction {
            val sync = checkNotNull(state.get())
            val cap = sync.capsLists
            if (cap != null && lists.countPresent() >= cap) {
                return@dateTransaction WriteResult.Refused(LibraryFailure.ListLimit(cap))
            }
            val now = now()
            lists.upsert(ListRow(id, true, name, description, now, null, null, null, sync.generation))
            merge(PendingTarget.list(id), listFields(name, description), removed = false, now)
            done()
        }

    suspend fun editList(
        id: String,
        name: String,
        description: String?,
    ): WriteResult =
        dateTransaction {
            val row =
                lists.get(id)?.takeIf { it.present }
                    ?: return@dateTransaction WriteResult.Refused(LibraryFailure.ListGone)
            lists.upsert(row.copy(name = name, description = description))
            merge(PendingTarget.list(id), listFields(name, description), removed = false, now())
            dropListIfNoop(id)
            done()
        }

    /** Shows the list on the player's public profile, or hides it. Only this field is queued. */
    suspend fun setListPublic(
        id: String,
        isPublic: Boolean,
    ): WriteResult =
        dateTransaction {
            val row =
                lists.get(id)?.takeIf { it.present }
                    ?: return@dateTransaction WriteResult.Refused(LibraryFailure.ListGone)
            lists.upsert(row.copy(isPublic = isPublic))
            merge(
                PendingTarget.list(id),
                JsonObject(mapOf(PUBLIC_FIELD to JsonPrimitive(isPublic))),
                removed = false,
                now(),
            )
            dropListIfNoop(id)
            done()
        }

    /**
     * Hides the list, drops the changes waiting for its games, and queues its delete. Returns the list's name and every
     * game it showed, or null when there is no such list.
     */

    suspend fun deleteList(id: String): DeletedList? =
        dateTransaction {
            val row = lists.get(id)?.takeIf { it.present } ?: return@dateTransaction null
            lists.upsert(row.copy(present = false))
            hideItemsOf(id)
            pending.deleteItemsOfList(id)
            merge(PendingTarget.list(id), EMPTY_OBJECT, removed = true, now())
            DeletedList(row.name, changed())
        }

    suspend fun setOnList(
        listId: String,
        gameId: Long,
        on: Boolean,
        hint: LibraryGameFacts? = null,
    ): WriteResult =
        dateTransaction {
            val sync = checkNotNull(state.get())
            val list =
                lists.get(listId)?.takeIf { it.present }
                    ?: return@dateTransaction WriteResult.Refused(LibraryFailure.ListGone)
            val item = items.get(listId, gameId)
            val wasOnList = item?.present == true
            if (on == wasOnList) return@dateTransaction done()
            if (on) {
                val perList = sync.capsGamesPerList
                if (perList != null && itemCounts.countInList(listId) >= perList) {
                    return@dateTransaction WriteResult.Refused(LibraryFailure.ListFull(list.name, perList))
                }
                val total = sync.capsListGamesTotal
                if (total != null && itemCounts.countInAllLists() >= total) {
                    return@dateTransaction WriteResult.Refused(LibraryFailure.ListItemsFull(total))
                }
            }
            val now = now()
            putItem(
                item,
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
            done()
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
        val previous = existing?.takeIf { !it.removed }
        val fields =
            when {
                removed -> EMPTY_OBJECT
                previous != null -> JsonObject(parseObject(previous.fields) + set)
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
                // Only an entry's fields have times of their own.
                fieldTimes = if (kind == KIND_ENTRY && !removed) fieldTimesAfter(previous, set) else null,
            ),
        )
    }

    /**
     * A change that leaves the entry as the server holds it is no change, unless a request is in flight. One that
     * writes the whole log is kept all the same: a game that starts over clears every field, and the server may hold
     * one this device has never seen.
     */
    private suspend fun DateLedger.dropEntryIfNoop(gameId: Long) {
        val row = entries.get(gameId) ?: return
        val change = pending.get(KIND_ENTRY, gameId.toString()) ?: return
        val same =
            if (row.shelf == SHELF_ABSENT) {
                row.serverStatus == null
            } else {
                row.status == row.serverStatus && normalizedJson(row.fields) == normalizedJson(row.serverFields)
            }
        if (same && change.sentRevision == null && !change.writesWholeLog()) {
            pending.delete(KIND_ENTRY, gameId.toString())
            if (row.shelf == SHELF_ABSENT) {
                dropEntry(row, gameId)
            } else {
                // The server never saw the change, so its date stands, not the one a crossing or a return gave it.
                putEntry(row, row.copy(addedAt = row.serverAddedAt ?: row.addedAt))
            }
        }
    }

    /** The dates are not counted: a refusal can take them out of a change. */
    private fun PendingRow.writesWholeLog(): Boolean =
        parseObject(fields).keys.containsAll(EMPTY_LOG.keys - DATE_FIELDS)

    private suspend fun dropListIfNoop(id: String) {
        val row = lists.get(id) ?: return
        val change = pending.get(KIND_LIST, id) ?: return
        if (row.matchesServer() && change.sentRevision == null) pending.delete(KIND_LIST, id)
    }

    private fun ListRow.matchesServer(): Boolean =
        present &&
            serverName != null &&
            name == serverName &&
            description == serverDescription &&
            isPublic == serverIsPublic

    private suspend fun DateLedger.dropItemIfNoop(
        listId: String,
        gameId: Long,
    ) {
        val row = items.get(listId, gameId) ?: return
        val key = "$listId/$gameId"
        val change = pending.get(KIND_LIST_ITEM, key) ?: return
        if (row.present == row.serverPresent && change.sentRevision == null) {
            pending.delete(KIND_LIST_ITEM, key)
            if (row.present) {
                // As for an entry: a put back that cancels a removal is not a new date.
                putItem(row, row.copy(addedAt = row.serverAddedAt ?: row.addedAt))
            } else {
                dropItem(row, listId, gameId)
            }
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

    // The only writes of rows that pages show. Each tells the ledger what the row showed before, as the caller
    // holds it.

    private suspend fun DateLedger.putEntry(
        before: EntryRow?,
        row: EntryRow,
    ) {
        entries.upsert(row)
        entryWritten(row.gameId, before, row)
    }

    private suspend fun DateLedger.dropEntry(
        before: EntryRow?,
        gameId: Long,
    ) {
        entries.delete(gameId)
        entryWritten(gameId, before, null)
    }

    private suspend fun DateLedger.putItem(
        before: ListItemRow?,
        row: ListItemRow,
    ) {
        items.upsert(row)
        itemWritten(ListGameKey(row.listId, row.gameId), before, row)
    }

    private suspend fun DateLedger.dropItem(
        before: ListItemRow?,
        listId: String,
        gameId: Long,
    ) {
        items.delete(listId, gameId)
        itemWritten(ListGameKey(listId, gameId), before, null)
    }

    // The bulk statements read the rows they change first, which is what the ledger needs and they do not give.

    private suspend fun DateLedger.hideItemsOf(listId: String) {
        val rows = itemRows.forList(listId)
        items.hideForList(listId)
        rows.forEach { itemWritten(ListGameKey(listId, it.gameId), it, it.copy(present = false)) }
    }

    private suspend fun DateLedger.purgeItemsOf(listId: String) {
        val rows = itemRows.forList(listId)
        items.deleteForList(listId)
        rows.forEach { itemWritten(ListGameKey(listId, it.gameId), it, null) }
    }

    private suspend fun DateLedger.restoreItemsOf(listId: String) {
        val before = itemRows.forList(listId)
        items.restoreForList(listId)
        val after = itemRows.forList(listId).associateBy { it.gameId }
        before.forEach { itemWritten(ListGameKey(listId, it.gameId), it, after[it.gameId]) }
    }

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
            // What visit counting may take from the answers is decided here, with the changes themselves.
            val counting = chosen.mapNotNull { row -> countingReadOf(row)?.let { (row.kind to row.entityKey) to it } }
            chosen.forEach { queue.markSent(it.kind, it.entityKey) }
            SentBatch(chosen.map { it.copy(sentRevision = it.revision) }, known, counting.toMap())
        }

    private suspend fun countingReadOf(row: PendingRow): CountingRead? =
        when (row.kind) {
            KIND_ENTRY -> {
                val gameId = checkNotNull(row.gameId)
                // A game that Undo put back after the server held it is no add: nothing of its batch counts. The two
                // marks are read here, with the change, because the removal may be answered after the Undo.
                val putBackAfterHeld = gameId in putBack.value && gameId in removedOnServer.value
                if (putBackAfterHeld) null else CountingRead(entries.get(gameId)?.serverStatus != null, false)
            }
            KIND_LIST -> lists.get(row.entityKey)?.let { CountingRead(it.serverName != null, it.serverIsPublic) }
            else -> null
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
        pending.get(KIND_LIST, listId) ?: return true
        // A list change waiting with the server not having the list means its creation is still to come.
        val list = lists.get(listId)
        if (list?.serverName != null) return true
        return chosen.any { it.kind == KIND_LIST && it.entityKey == listId }
    }

    /** The time the next change that is not due yet becomes due. */
    suspend fun nextDueAt(): Long? = queue.earliestAttempt()

    /** Makes every waiting change due now, for a request the player made. */
    suspend fun makeAllDue() = queue.makeDueBy(now())

    /**
     * Applies what the server answered for [sent]. [sent] has the revision each change was sent at. What the answers
     * made true for the first time comes back in [Pushed.counted], for the caller to report after this transaction
     * committed.
     */
    suspend fun applyResults(
        sent: SentBatch,
        response: SyncResponse,
    ): Pushed =
        dateTransaction {
            // A change that went out in parts has an answer for each, in the order they were sent.
            val byKey = response.results.groupBy { resultKey(it) }
            var failure: LibraryFailure? = null
            var capsStale = false
            var serverChanged = false
            var unmatched = 0
            val touched = HashSet<Long>()
            val counted = ArrayList<AnalyticsEvent>()
            val ordered = sent.sortedBy { order(it.kind) }
            for (row in ordered) {
                val current = pending.get(row.kind, row.entityKey) ?: continue
                val answers = byKey[row.kind to row.entityKey].orEmpty()
                val result = answers.combined(row.parts().size)
                if (result == null) {
                    unmatched += 1
                    keepSent(current)
                    continue
                }
                row.gameId?.let { touched += it }
                val isRestored = result.outcome in SETTLED_OUTCOMES && takeRestoredByUndo(row)
                when (result.outcome) {
                    OUTCOME_APPLIED, OUTCOME_IGNORED -> {
                        // Read first: accepting the answer replaces what the phone knew of the server's entry.
                        val knownAddedAt = serverAddedAtOf(row)
                        if (accepted(row, current, result)) {
                            serverChanged = true
                            val isLost = losesLog(row, current, result) || row.losesPart(current, answers, knownAddedAt)
                            if (isLost) failure = LibraryFailure.ChangeNotSaved
                            // Only `applied` says this answer is the one that changed the server. The first answer
                            // is the one for the status.
                            if (result.outcome == OUTCOME_APPLIED) {
                                counted += firstTimeOf(row, answers.first(), sent.readOf(row))
                                // A removal the server applied is proof that it held the game, whenever it was pressed.
                                if (row.removed &&
                                    row.kind == KIND_ENTRY
                                ) {
                                    removedOnServer.update { it + checkNotNull(row.gameId) }
                                }
                            }
                        } else {
                            unmatched += 1
                        }
                    }
                    OUTCOME_REJECTED -> {
                        // Parts the server took before refusing one are what it holds now.
                        shadowParts(current, answers)
                        counted += firstTimeOf(row, answers.first(), sent.readOf(row))
                        if (isRestored && !current.removed && row.isBeatenByAnOlderRemoval(answers)) {
                            sendOnceMore(current)
                        } else {
                            val rejected = rejected(current, result.error)
                            failure = rejected.failure ?: failure
                            capsStale = capsStale || rejected.capsStale
                        }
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
            Pushed(PushEffects(failure, capsStale, serverChanged, touched, unmatched), changed(), counted)
        }

    /** Whether [sent] carries a log an Undo sends again. Told once: the first answer for it is the one that counts. */
    private fun takeRestoredByUndo(sent: PendingRow): Boolean {
        val gameId = sent.gameId?.takeIf { sent.kind == KIND_ENTRY && !sent.removed } ?: return false
        if (gameId !in restoredByUndo.value) return false
        restoredByUndo.update { it - gameId }
        return true
    }

    /**
     * Sends a restored log once more, all of it as of now. A removal sent before the Undo got to the server after a
     * newer status from another device, which leaves the server without one. Fixing the time here, once, leaves in
     * force any removal made from now on.
     */
    private suspend fun sendOnceMore(current: PendingRow) =
        pending.upsert(
            current.copy(
                modifiedAt = now(),
                fieldTimes = null,
                sentRevision = null,
                revision = current.revision + 1,
                attempts = 0,
                nextAttemptAt = 0,
            ),
        )

    private suspend fun serverAddedAtOf(row: PendingRow): Long? =
        row.gameId?.takeIf { row.kind == KIND_ENTRY }?.let { entries.get(it)?.serverAddedAt }

    /**
     * Whether an answer dropped what the player wrote about a game: a removal made later on another device wins over
     * the change, and the server says so only by ignoring it. A change that moved the game and nothing else is not
     * told about, and neither is one the player has changed again, which goes out once more.
     */
    private fun losesLog(
        sent: PendingRow,
        current: PendingRow,
        result: SyncChangeResult,
    ): Boolean {
        val isIgnoredSet = sent.kind == KIND_ENTRY && !sent.removed && result.outcome == OUTCOME_IGNORED
        val isGone = result.entry.let { it == null || it.removed || it.status == null }
        val wasSentAsItIs = current.sentRevision == current.revision
        return isIgnoredSet && isGone && wasSentAsItIs && sent.writesLog()
    }

    /** Whether the change writes a value into the log: a cleared field loses nothing with a game that is gone. */
    private fun PendingRow.writesLog(): Boolean =
        parseObject(fields).any { (name, value) -> name != STATUS_FIELD && value !is JsonNull }

    /**
     * What an `applied` answer made true that a press began, judged by [read], what the device knew when the batch was
     * read. The answer tells a row the change made from one that was there: see "Where each action is reported" in
     * `docs/analytics.md` for the rules and what they miss.
     */
    private fun firstTimeOf(
        sent: PendingRow,
        result: SyncChangeResult,
        read: CountingRead?,
    ): List<AnalyticsEvent> {
        if (sent.removed || read == null || result.outcome != OUTCOME_APPLIED) return emptyList()
        val fields = parseObject(sent.fields)
        return when (sent.kind) {
            KIND_ENTRY -> {
                val status = LibraryStatus.fromApiName((fields[STATUS_FIELD] as? JsonPrimitive)?.contentOrNull)
                val entry = result.entry
                val madeNow =
                    entry != null &&
                        !entry.removed &&
                        entry.status != null &&
                        // Version 1 holds for a phone whose clock is ahead, whose change is dated by the server.
                        (entry.version == FIRST_VERSION || parseServerTime(entry.addedAt) == sent.timeOf(STATUS_FIELD))
                val add = status?.let(AnalyticsEvent::LibraryAdd)
                listOfNotNull(add.takeIf { madeNow && !read.onServer })
            }
            else -> {
                val list = result.list?.takeUnless { it.deleted }
                val chosePublic = (fields[PUBLIC_FIELD] as? JsonPrimitive)?.booleanOrNull == true
                val madeNow = list != null && list.version == FIRST_VERSION
                listOfNotNull(
                    AnalyticsEvent.ListCreate().takeIf { madeNow && !read.onServer },
                    AnalyticsEvent.MakePublic(PublicContent.List).takeIf {
                        list != null && chosePublic && list.isPublic && !read.isPublic && (read.onServer || madeNow)
                    },
                )
            }
        }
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

    /**
     * Puts off every change [isHeld] picks, all to one time, so that a server that cannot take them is asked once a
     * step for all of them and not once for each. The server refused the request that carried [refused] whole, so
     * nothing of those was applied and their marks are cleared.
     */
    suspend fun putOff(
        refused: List<PendingRow>,
        isHeld: (PendingRow) -> Boolean,
    ) = database.withWriteTransaction {
        val held = queue.due(Long.MAX_VALUE, Int.MAX_VALUE).filter(isHeld)
        if (held.isEmpty()) return@withWriteTransaction
        val sent = refused.map { it.kind to it.entityKey }.toSet()
        val attempts = held.maxOf { it.attempts } + 1
        val at = now() + SyncBackoff.delay(attempts, random).inWholeMilliseconds
        held.forEach {
            val mark = if ((it.kind to it.entityKey) in sent) null else it.sentRevision
            pending.upsert(it.copy(sentRevision = mark, attempts = attempts, nextAttemptAt = at))
        }
    }

    /** Drops a change the server refused as invalid, back to the server's state, unless a newer one was merged. */
    suspend fun discard(
        row: PendingRow,
        error: String?,
    ): Discarded =
        dateTransaction {
            val current = pending.get(row.kind, row.entityKey) ?: return@dateTransaction Discarded(null, changed())
            val failure = rejected(current, error).failure
            Discarded(failure, changed())
        }

    /** Whether the answer settled the change. False: it said too little, and the change waits to be sent again. */
    private suspend fun DateLedger.accepted(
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

    private suspend fun DateLedger.acceptedEntry(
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
                    dropEntry(row, gameId)
                } else {
                    row?.let {
                        putEntry(
                            it,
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
        val shadowed = shadowed(row, gameId, entry)
        if (unchanged) {
            pending.delete(KIND_ENTRY, current.entityKey)
            if (shadowed.serverStatus != null) {
                putEntry(
                    row,
                    shadowed.copy(
                        shelf = shelfOf(shadowed.serverStatus),
                        status = shadowed.serverStatus,
                        fields = shadowed.serverFields,
                        addedAt = parseServerTime(entry.addedAt),
                    ),
                )
            } else {
                dropEntry(row, gameId)
            }
        } else {
            putEntry(row, shadowed)
            pending.upsert(current.copy(sentRevision = null))
            if (sent.writesWholeLog()) startingOver.update { it - current.seq }
            dropEntryIfNoop(gameId)
        }
        return true
    }

    /** [row] with what [entry] says the server holds, and what the player sees left as it is. */
    private suspend fun shadowed(
        row: EntryRow?,
        gameId: Long,
        entry: LibraryEntry,
    ): EntryRow {
        val present = !entry.removed && entry.status != null
        val addedAt = parseServerTime(entry.addedAt)
        return EntryRow(
            gameId = gameId,
            shelf = row?.shelf ?: SHELF_ABSENT,
            status = row?.status,
            fields = row?.fields,
            addedAt = row?.addedAt ?: addedAt,
            serverStatus = if (present) entry.status else null,
            serverFields = if (present) entry.fieldsJson() else null,
            serverAddedAt = if (present) addedAt else null,
            serverVersion = entry.version,
            seenGeneration = checkNotNull(state.get()).generation,
        )
    }

    /** Records what the server holds of an entry after the parts of a change it took. */
    private suspend fun DateLedger.shadowParts(
        current: PendingRow,
        answers: List<SyncChangeResult>,
    ) {
        if (current.kind != KIND_ENTRY) return
        val entry = answers.lastOrNull { it.outcome != OUTCOME_REJECTED && it.entry != null }?.entry ?: return
        val gameId = checkNotNull(current.gameId)
        val row = entries.get(gameId) ?: return
        putEntry(row, shadowed(row, gameId, entry))
    }

    private suspend fun DateLedger.acceptedList(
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
                serverIsPublic = list.isPublic,
                serverVersion = list.version,
                seenGeneration = generation,
            )
        if (unchanged) {
            lists.upsert(shadowed.copy(name = list.name, description = list.description, isPublic = list.isPublic))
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
    private suspend fun DateLedger.acceptedItem(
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
                if (sent.removed) revert(current) else dropItem(row, listId, gameId)
                pending.delete(KIND_LIST_ITEM, current.entityKey)
            } else {
                if (!sent.removed && row != null) {
                    putItem(row, row.copy(serverPresent = false, serverAddedAt = null))
                }
                pending.upsert(current.copy(sentRevision = null))
                dropItemIfNoop(listId, gameId)
            }
            return true
        }
        if (!unchanged) {
            if (row != null) {
                putItem(
                    row,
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
            item.removed -> dropItem(row, listId, gameId)
            else -> {
                val addedAt = parseServerTime(item.addedAt)
                putItem(
                    row,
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
    private suspend fun DateLedger.rejected(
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
        val areDatesRefused = error in DATE_ERRORS && !newer && current.kind == KIND_ENTRY
        if (areDatesRefused && takeBackDates(current, error)) {
            return Rejection(LibraryFailure.DatesNotSaved, capsStale)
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
                else -> LibraryFailure.ChangeNotSaved
            }
        return Rejection(failure, capsStale)
    }

    /**
     * Takes the refused day out of a change and shows the server's in its place. A day the player cleared stays
     * cleared, and a game that starts over, which clears both, keeps that clear in the refused day's place, so that an
     * old day of the server's never comes back. The day [error] names is refused, or every day sent where it names
     * none of them, and the dates as a whole once no day is left to take. The rest of the change, notes and verdict
     * among it, goes out again at once. False when the change sets no date, so that it is refused as a whole.
     */
    private suspend fun DateLedger.takeBackDates(
        current: PendingRow,
        error: String?,
    ): Boolean {
        val refused = parseObject(current.fields)
        val sent = refused.keys.filter { it in DATE_FIELDS }
        if (sent.isEmpty()) return false
        val days = sent.filter { refused[it] !is JsonNull }
        val dropped = days.filter { error == "invalid_$it" }.ifEmpty { days.ifEmpty { sent } }.toSet()
        val startsOver = days.isNotEmpty() && current.seq in startingOver.value
        val rest =
            JsonObject(if (startsOver) refused + dropped.associateWith { JsonNull } else refused - dropped)
        if (rest.isEmpty()) {
            pending.delete(current.kind, current.entityKey)
            revert(current)
            return true
        }
        val gameId = checkNotNull(current.gameId)
        entries.get(gameId)?.let { row ->
            val server = if (startsOver) emptyMap() else parseObject(row.serverFields).filterKeys { it in dropped }
            val fields = JsonObject(parseObject(row.fields) - dropped + server)
            putEntry(row, row.copy(fields = normalizedJson(fields)))
        }
        pending.upsert(current.copy(fields = rest.toString(), sentRevision = null, attempts = 0, nextAttemptAt = 0))
        dropEntryIfNoop(gameId)
        return true
    }

    /** Puts what the player sees back to what the server holds, or removes what the server never had. */
    private suspend fun DateLedger.revert(current: PendingRow) {
        when (current.kind) {
            KIND_ENTRY -> {
                val gameId = checkNotNull(current.gameId)
                val row = entries.get(gameId) ?: return
                if (row.serverStatus == null) {
                    dropEntry(row, gameId)
                } else {
                    putEntry(
                        row,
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
                    lists.upsert(
                        row.copy(
                            present = true,
                            name = row.serverName,
                            description = row.serverDescription,
                            isPublic = row.serverIsPublic,
                        ),
                    )
                    restoreItemsOf(id)
                }
            }
            else -> {
                val listId = checkNotNull(current.listId)
                val gameId = checkNotNull(current.gameId)
                val row = items.get(listId, gameId) ?: return
                if (row.serverPresent) {
                    putItem(row, row.copy(present = true, addedAt = row.serverAddedAt ?: row.addedAt))
                } else {
                    dropItem(row, listId, gameId)
                }
            }
        }
    }

    /** Removes a list, its games, and every change waiting for either. */
    private suspend fun DateLedger.purgeList(id: String) {
        lists.delete(id)
        purgeItemsOf(id)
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
        dateTransaction {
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
                changedDates = changed(),
            )
        }

    private fun gameRow(
        id: Long,
        game: LibraryGame,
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
    private suspend fun DateLedger.applyList(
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
                // A visibility waiting to be sent stays what the player chose. Otherwise the server's value shows.
                isPublic =
                    if (change != null && PUBLIC_FIELD in parseObject(change.fields)) {
                        row?.isPublic ?: list.isPublic
                    } else {
                        list.isPublic
                    },
                serverIsPublic = list.isPublic,
            )
        lists.upsert(
            if (change == null) {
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

    private suspend fun DateLedger.applyEntry(
        entry: LibraryEntry,
        generation: Long,
    ) {
        val gameId = entry.igdbGameId
        val change = pending.get(KIND_ENTRY, gameId.toString())
        val row = entries.get(gameId)
        val present = !entry.removed && entry.status != null
        if (!present) {
            if (change == null) {
                dropEntry(row, gameId)
            } else if (row != null) {
                putEntry(
                    row,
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
        putEntry(
            row,
            if (change == null) {
                shadowed.copy(shelf = shelfOf(entry.status), status = entry.status, fields = fields, addedAt = addedAt)
            } else {
                shadowed
            },
        )
    }

    private suspend fun DateLedger.applyItem(
        item: ListItem,
        generation: Long,
    ) {
        val key = "${item.listId}/${item.igdbGameId}"
        val change = pending.get(KIND_LIST_ITEM, key)
        val row = items.get(item.listId, item.igdbGameId)
        if (item.removed) {
            if (change == null) {
                dropItem(row, item.listId, item.igdbGameId)
            } else if (row != null) {
                putItem(
                    row,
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
        putItem(
            row,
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
    private suspend fun DateLedger.sweep(generation: Long) {
        // What a page may show goes first into the ledger: the statements delete rows without reading them.
        entries.visibleUnseen(generation).forEach { entryWritten(it.gameId, it, null) }
        entries.sweep(generation)
        itemRows.visibleUnseen(generation).forEach { itemWritten(ListGameKey(it.listId, it.gameId), it, null) }
        items.sweep(generation)
        lists.sweep(generation)
        itemRows.visibleOrphans().forEach { itemWritten(ListGameKey(it.listId, it.gameId), it, null) }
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
        /** The list change field that sets a list's visibility, as the sync contract names it. */
        const val PUBLIC_FIELD = "public"
        const val WISHLIST = "wishlist"
        const val OUTCOME_APPLIED = "applied"
        const val OUTCOME_IGNORED = "ignored"
        const val OUTCOME_REJECTED = "rejected"
        const val OUTCOME_DEFERRED = "deferred"
        private val SETTLED_OUTCOMES = setOf(OUTCOME_APPLIED, OUTCOME_IGNORED, OUTCOME_REJECTED)
        const val ERROR_LIBRARY_FULL = "library_full"
        const val ERROR_LIST_LIMIT = "list_limit_reached"
        const val ERROR_LIST_DELETED = "list_deleted"
        const val ERROR_LIST_NOT_FOUND = "list_not_found"
        const val ERROR_LIST_FULL = "list_full"
        const val ERROR_LIST_ITEMS_FULL = "list_items_full"
        const val ERROR_GAME_NOT_FOUND = "game_not_found"
        const val ERROR_INVALID_DATES = "invalid_dates"
        const val ERROR_STATUS_REQUIRED = "status_required"
        const val FIRST_VERSION = 1L

        /** The codes that blame the dates of a change. The server refuses a whole request for a day out of range. */
        private val DATE_ERRORS = setOf(ERROR_INVALID_DATES, "invalid_started_on", "invalid_finished_on")
        private const val DUE_SCAN_LIMIT = 2_000

        /** What the contract allows of a feed cursor: opaque text of base64url characters, at most 72. */
        private val CURSOR_FORMAT = Regex("[A-Za-z0-9_-]{1,72}")
        private val CAP_ERRORS = setOf(ERROR_LIBRARY_FULL, ERROR_LIST_LIMIT, ERROR_LIST_FULL, ERROR_LIST_ITEMS_FULL)
    }
}
