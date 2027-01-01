// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.analytics.Analytics
import dev.vladleesi.braindanceapp.analytics.AnalyticsEvent
import dev.vladleesi.braindanceapp.analytics.PublicContent
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.SessionEndListener
import dev.vladleesi.braindanceapp.logger.BLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlin.uuid.Uuid

/**
 * The library held in the open page's memory, never in browser storage: the only state that outlives a page is the
 * server's. It has no storage dependency by design.
 *
 * **Ownership.** Everything belongs to one signed-in account. Whatever ends a session ([sessionEnded], called by the
 * session manager before it publishes the new state), and any change of account seen on [account], empties the memory,
 * cancels queued and running writes, and makes the latest notice inert. A read or write that finishes for an account
 * that is no longer the signed-in one is dropped, and each write checks the account again right before it is sent.
 *
 * **Changes.** A command updates [memory] at once and posts its notice at once. Per item (a game's entry, a list, a
 * game on a list) one request runs at a time and the newest intent replaces the one waiting, so a burst of taps ends in
 * the last state and sends a second request only when the first found the game changed elsewhere. An intent equal to
 * what the server already holds sends nothing. A definitive failure takes the item back to the server's state and says
 * why. When the answer to a write is lost, the repository asks the server where the item stands and only then decides,
 * so a change that did arrive is not reported as lost.
 *
 * **Lists.** Making and deleting a list are changes as above. Saving a list's name, description and visibility is not:
 * [saveList] reads the list first, sends only what the form touched with the version it read, and the page changes only
 * when the server answers (see there).
 *
 * **Other devices.** What the page shows of a game may be older than the server's entry. A change to an entry names
 * what this repository knew when the player pressed: a first add may only create, a move carries the entry's version, a
 * game a page showed without its version is read first, and a removal reads the entry and deletes the version it read,
 * only when it has the status the page showed. When the server refuses because the entry changed, the repository asks
 * where the game stands. The same status with a newer version is sent again with the new version, and a game gone
 * elsewhere is created again. Any other state is kept: it shows, with a notice that the change was not saved. An Undo
 * applies only while the game stands where the change left it, and the Undo of an add removes only the entry that add
 * created, so it is withdrawn when the entry turns out to be another device's.
 *
 * The code is not thread safe: it runs in [scope], which must be one thread, as the browser's is.
 */
@Suppress("TooManyFunctions", "LargeClass")
class RemoteLibraryRepository(
    private val remote: LibraryRemote,
    private val sessions: StateFlow<AuthState>,
    /**
     * Ends the session of the account [endSession] is given on this device when the backend refuses it after a refresh.
     * It is called only while the work that learned of it is still for that account and this memory's epoch, so a late
     * answer of an old account never ends the session of a new one (D23). The session manager checks the account again.
     */
    private val endSession: suspend (userId: String) -> Unit,
    private val scope: CoroutineScope,
    private val timeSource: TimeSource = TimeSource.Monotonic,
    /**
     * Told when the server confirms that a game entered the library because of a press here ([runEntryWork]), that a
     * list was made, or that a list became public ([applyListStep]).
     */
    private val analytics: Analytics,
) : LibraryRepository,
    SessionEndListener {
    private var owner: String? = null

    /** Grows whenever the memory is emptied, so work that started before cannot touch what came after. */
    private var epoch = 0
    private var revision = 0L
    private var importRevision = 0L
    private var summaryBase: LibrarySummary? = null
    private var summaryEtag: String? = null
    private var summaryReadAt: TimeMark? = null

    /** The validator of the last overview that had one. A read made without sending one leaves it as it is. */
    private var seenEtag: String? = null

    /** Whether an overview failed, or was not taken, since the last one that answered: the pages may be behind. */
    private var overviewMissed = false

    /**
     * Whether the counts held, or being read, may or may not hold a change: one of this account that an overview read
     * met on its way, or one that a failed write found. No sum moves them until a new overview is read.
     */
    private var countsUnsure = false

    /** Whether that new overview is still to be asked for, which happens once no change is left. */
    private var countsReadOwed = false

    /** Grows with every confirmed change, so an overview that was asked for earlier is not taken as newer. */
    private var summaryGeneration = 0
    private var summaryRead: Deferred<LibraryRead<Unit>>? = null
    private val confirmed = HashMap<Long, Confirmed>()

    /** Grows whenever the server confirms or settles a change to any game. */
    private var writeSequence = 0L

    /**
     * The [writeSequence] at each game's last confirmed change. A read that started before it may have been answered
     * before the change, so it must not overwrite what the change confirmed. A read that started later is current. A
     * change still on its way is no reason to drop a read: the memory shows the intent over whatever the read says the
     * server holds.
     */
    private val lastWrite = HashMap<Long, Long>()
    private val gameReads = HashMap<Long, Deferred<LibraryRead<GameRecord>>>()
    private val entryWork = HashMap<Long, Work<EntryIntent>>()
    private val memberWork = HashMap<ListGameKey, Work<Boolean>>()

    /** The batches of an import that are on their way. */
    private val importsInFlight = HashSet<ImportBatch>()

    /**
     * The games that an import and a change of the player touched together. Which of the two the server applied last is
     * not known here, so they are read again once no change to them is left.
     */
    private val importOverlap = HashSet<Long>()

    /**
     * Per game, the [writeSequence] from which a read of its shelf date is current: the server dates the game again
     * when it changes side (collection, wishlist, none), so a date read before then is not its date. A value only
     * grows. The same per game on a list, for the list date, which only a change of that list's membership moves.
     */
    private val entryDatesFrom = HashMap<Long, Long>()
    private val itemDatesFrom = HashMap<ListGameKey, Long>()

    /**
     * What page reads showed of games this repository does not hold in [confirmed]: the standing a page last gave each
     * game, and the lists a list page showed it on. A later read that shows another side, or the game off such a list,
     * has found a change of another device, which the server dated again. A game that is held is compared with what is
     * held instead, and its entry here is dropped.
     */
    private val seenStandings = HashMap<Long, GameStanding>()
    private val seenLists = HashMap<Long, MutableSet<String>>()

    /** The games and list memberships whose change of side or membership is on its way: no read is current for them. */
    private val redatingEntries = HashSet<Long>()
    private val redatingItems = HashSet<ListGameKey>()
    private val listWork = HashMap<String, ListWork>()

    /** The version of each list as the newest answer of the server gave it, so an older answer never replaces it. */
    private val listVersions = HashMap<String, Long>()

    /** The fields an entry had when it was removed, so taking the removal back can restore them. */
    private val removedFields = HashMap<Long, EntryFields?>()

    /**
     * The version of each entry this memory's own add created, which is the only one the Undo of that add may delete.
     * A game is missing when its last add found the entry already there.
     */
    private val createdVersions = HashMap<Long, Long>()
    private var undoPlan: UndoPlan? = null
    private var lastNoticeId = 0
    private val mutableNotice = MutableStateFlow<LibraryNotice?>(null)
    private val mutableMemory = MutableStateFlow(LibraryMemory.Empty)

    override val account: StateFlow<AuthState> get() = sessions

    // A browser's session is read before any page shows, so it is never left unread.
    override val accountUnreadable: StateFlow<Boolean> = MutableStateFlow(false)
    override val memory: StateFlow<LibraryMemory> = mutableMemory.asStateFlow()
    override val summaryTellsOfChanges get() = true

    override fun retryAccount() = Unit

    override val notice: StateFlow<LibraryNotice?> = mutableNotice.asStateFlow()

    private val observer: Job =
        scope.launch {
            sessions.collect { state ->
                val user = (state as? AuthState.SignedIn)?.userId
                if (owner != null && user != owner) reset()
            }
        }

    /** Stops following the session and cancels everything that runs. */
    fun close() {
        observer.cancel()
        reset()
    }

    override fun sessionEnded() = reset()

    // Reads

    override suspend fun refreshSummary(maxAge: Duration?): LibraryRead<Unit> {
        val user = adoptUser() ?: return LibraryRead.Failed(LibraryReadFailure.SignedOut)
        if (maxAge != null && summaryIsYoungerThan(maxAge)) return LibraryRead.Value(Unit)
        summaryRead?.let { return it.await() }
        return startSummaryRead(user).await()
    }

    private fun startSummaryRead(user: String): Deferred<LibraryRead<Unit>> {
        val read = scope.async { fetchSummary(user) }
        summaryRead = read
        read.invokeOnCompletion { if (summaryRead === read) summaryRead = null }
        return read
    }

    private fun summaryIsYoungerThan(maxAge: Duration): Boolean {
        val age = summaryReadAt?.elapsedNow() ?: return false
        return summaryBase != null && age < maxAge
    }

    private suspend fun fetchSummary(user: String): LibraryRead<Unit> {
        val generation = summaryGeneration
        val etag = summaryEtag
        val result =
            read(user, { remote.overview(etag) }) { answer, _ ->
                // An answer to a read that a change has overtaken says nothing.
                if (generation == summaryGeneration) {
                    when (answer) {
                        is Revalidated.NotModified -> acceptUnchangedSummary()
                        is Revalidated.Fresh -> acceptSummary(answer)
                    }
                }
            }
        // Something newer overtook this read: a confirmed change, or an overview that was asked for again.
        val overtaken = generation != summaryGeneration
        if (overtaken && result is LibraryRead.Value) return LibraryRead.Dropped
        if (!overtaken && result is LibraryRead.Failed) {
            overviewMissed = true
            if (countsUnsure) countsReadOwed = true
        }
        return result
    }

    /** Unchanged since the page's own overview, which a read after a publish ended may settle. */
    private fun acceptUnchangedSummary() {
        overviewMissed = false
        summaryReadAt = timeSource.markNow()
        for (work in listWork.values) if (!work.inFlight) work.unsettled = false
        publish()
    }

    private fun acceptSummary(answer: Revalidated.Fresh<LibraryOverview>) {
        // What the overview says of each list: its version, and that an unanswered publish is over.
        listVersions.clear()
        for (list in answer.value.lists) {
            listVersions[list.id] = list.version
            listWork[list.id]?.takeUnless { it.inFlight }?.unsettled = false
        }
        // Only the validator says that the library changed, whoever changed it. Without one, it may have.
        val changed = answer.etag == null || (seenEtag != null && answer.etag != seenEtag)
        if (changed || overviewMissed) revision += 1
        overviewMissed = false
        seenEtag = answer.etag ?: seenEtag
        summaryBase = answer.value.toSummary()
        summaryEtag = answer.etag
        summaryReadAt = timeSource.markNow()
        countsUnsure = false
        countsReadOwed = false
        if (hasPendingChanges()) markCountsUnsure()
        forgetListsMissingFrom(summaryBase)
        publish()
    }

    override suspend fun readGame(gameId: Long): LibraryRead<GameRecord> {
        val user = adoptUser() ?: return LibraryRead.Failed(LibraryReadFailure.SignedOut)
        val known = confirmed[gameId]
        val age = known?.readAt?.elapsedNow()
        if (known != null && age != null && age < GAME_REUSE) {
            visibleRecord(gameId)?.let { return LibraryRead.Value(it) }
        }
        gameReads[gameId]?.let { return it.await() }
        val read =
            scope.async {
                read(user, { remote.gameState(gameId) }) { state, startedAt ->
                    val record = state.record()
                    if (mayAbsorb(gameId, startedAt)) {
                        val before = confirmed[gameId]
                        confirmed[gameId] = state.toConfirmed(timeSource.markNow())
                        learnDatesChange(gameId, before, record, startedAt)
                        countReadChange(gameId, before?.standing, record.standing)
                        publish()
                    }
                    visibleRecord(gameId) ?: record
                }
            }
        gameReads[gameId] = read
        read.invokeOnCompletion { if (gameReads[gameId] === read) gameReads.remove(gameId) }
        return read.await()
    }

    override suspend fun shelf(request: ShelfRequest): LibraryRead<LibraryPage<ShelfEntry>> {
        val user = adoptUser() ?: return LibraryRead.Failed(LibraryReadFailure.SignedOut)
        return read(user, { startedAt ->
            val answer =
                remote.shelf(
                    shelf = if (request.wishlist) Shelf.Wishlist else Shelf.Collection,
                    status = request.status,
                    order = request.sort.toShelfOrder(),
                    query = request.query,
                    cursor = request.cursor,
                    limit = LibraryRules.pageSize(request.shown),
                )
            (answer as? Revalidated.Fresh)?.value?.toPage(startedAt) ?: throw LibraryContractException("No page")
        }) { page, startedAt ->
            absorb(page.items.map { it.gameId to it.standing }, startedAt, listId = null)
            page
        }
    }

    override suspend fun listGames(request: ListRequest): LibraryRead<ListGamesResult> {
        val user = adoptUser() ?: return LibraryRead.Failed(LibraryReadFailure.SignedOut)
        // A list made a moment ago may still be on its way to the server.
        if (listWork[request.listId]?.created?.await() == false) {
            return LibraryRead.Failed(LibraryReadFailure.NotFound)
        }
        return read(user, { startedAt ->
            remote
                .listGames(
                    id = request.listId,
                    order = request.sort.toListOrder(),
                    query = request.query,
                    cursor = request.cursor,
                    limit = LibraryRules.pageSize(request.shown),
                ).toResult(startedAt)
        }) { result, startedAt ->
            absorb(result.page.items.map { it.gameId to it.standing }, startedAt, listId = request.listId)
            result
        }
    }

    /**
     * Runs [call] for [user] and hands its value to [accept], unless the account changed meanwhile. [accept] runs only
     * for the account that asked, so a late answer never reaches memory or a screen. Each read takes its own position
     * in the [writeSequence], which [call] and [accept] both get: it tells which games changed after the server
     * answered, and stamps the rows of a page for the dates they carry.
     */
    private suspend fun <T, R> read(
        user: String,
        call: suspend (Long) -> T,
        accept: (T, Long) -> R,
    ): LibraryRead<R> {
        val started = epoch
        val startedAt = ++writeSequence
        val value =
            try {
                call(startedAt)
            } catch (error: CancellationException) {
                throw error
            } catch (error: LibraryException) {
                if (epoch != started || signedInUser() != user) return LibraryRead.Dropped
                return LibraryRead.Failed(readFailure(error.problem, user))
            } catch (error: ListGoneException) {
                if (epoch != started || signedInUser() != user) return LibraryRead.Dropped
                return LibraryRead.Failed(LibraryReadFailure.NotFound)
            } catch (error: LibraryContractException) {
                BLogger.warning(error, message = "The library answer broke its contract")
                if (epoch != started || signedInUser() != user) return LibraryRead.Dropped
                return LibraryRead.Failed(LibraryReadFailure.Unreadable)
            }
        if (epoch != started || signedInUser() != user) return LibraryRead.Dropped
        return LibraryRead.Value(accept(value, startedAt))
    }

    private suspend fun readFailure(
        problem: LibraryProblem,
        user: String,
    ): LibraryReadFailure =
        when (problem) {
            LibraryProblem.SessionEnded -> {
                // The refresh already ran and the token is still refused: the session is over. The caller checked that
                // the read is still for [user] and this epoch.
                endSession(user)
                LibraryReadFailure.SignedOut
            }
            LibraryProblem.Network -> LibraryReadFailure.Network
            is LibraryProblem.NotFound -> LibraryReadFailure.NotFound
            is LibraryProblem.RateLimited -> LibraryReadFailure.TooManyRequests
            is LibraryProblem.Unavailable -> LibraryReadFailure.Unavailable
            else -> LibraryReadFailure.Unreadable
        }

    /** Whether a read that started at [startedAt] may set what is confirmed for [gameId]. */
    private fun mayAbsorb(
        gameId: Long,
        startedAt: Long,
    ): Boolean = (lastWrite[gameId] ?: 0L) <= startedAt

    /** Marks that the server confirmed or settled a change to [gameId], so an older read cannot overwrite it. */
    private fun touched(gameId: Long) {
        writeSequence += 1
        lastWrite[gameId] = writeSequence
    }

    /** Makes reads of the shelf date of [gameId] current from [from] on, and never earlier than they were. */
    private fun stampEntry(
        gameId: Long,
        from: Long,
    ) {
        entryDatesFrom[gameId] = maxOf(entryDatesFrom[gameId] ?: 0L, from)
    }

    private fun stampItem(
        key: ListGameKey,
        from: Long,
    ) {
        itemDatesFrom[key] = maxOf(itemDatesFrom[key] ?: 0L, from)
    }

    /**
     * What a read of [gameId] at position [at] shows of a change made by something else, another device: the game on
     * another side, or off lists, than this repository knew it. The server dated it again, so what was read earlier is
     * outdated and what a read from [at] on gives is current. What was known is what is held ([before]), or for a game
     * not held what the pages showed of it. A game with nothing known shows no change, so the first read of a game
     * that no change touched hides nothing.
     */
    private fun learnDatesChange(
        gameId: Long,
        before: Confirmed?,
        after: GameRecord,
        at: Long,
    ) {
        val side = before?.standing ?: seenStandings[gameId]
        val changedSide = side != null && !side.isOnTheSameSideAs(after.standing)
        if (changedSide) stampEntry(gameId, at)
        val lists = before?.listIds ?: seenLists[gameId].orEmpty()
        for (listId in lists - after.listIds) stampItem(ListGameKey(listId, gameId), at)
        if (before != null) {
            for (listId in after.listIds - lists) stampItem(ListGameKey(listId, gameId), at)
        }
        seenStandings.remove(gameId)
        seenLists.remove(gameId)
    }

    /**
     * The work of an entry ended. A change that moved the game to another side leaves the dates read before it
     * outdated for good: reads that started until now are older than this stamp, later ones are current.
     */
    private fun finishEntryWork(gameId: Long) {
        entryWork.remove(gameId)
        withdrawUndoOfAdoptedAdd(gameId)
        if (redatingEntries.remove(gameId)) {
            stampEntry(gameId, ++writeSequence)
            publish()
        }
        settleChanges()
    }

    /**
     * An add whose entry turned out not to be this memory's own, because another device made it first or the answer
     * of this add was lost, cannot be taken back: the Undo would delete an entry this tab did not create. A new notice
     * with the same words replaces it, because the toast shows each id once.
     */
    private fun withdrawUndoOfAdoptedAdd(gameId: Long) {
        val plan = undoPlan as? UndoPlan.Entry ?: return
        val adopted = plan.intent.undoesAdd && plan.gameId == gameId && gameId !in createdVersions
        if (adopted) mutableNotice.value?.let { post(it.content, undo = null) }
    }

    private fun finishMemberWork(key: ListGameKey) {
        memberWork.remove(key)
        if (redatingItems.remove(key)) {
            stampItem(key, ++writeSequence)
            publish()
        }
        settleChanges()
    }

    /** Ends the work of a list game that a list delete or a gone list cancels. The caller publishes. */
    private fun cancelMemberWork(key: ListGameKey) {
        memberWork.remove(key)?.job?.cancel()
        if (redatingItems.remove(key)) stampItem(key, ++writeSequence)
        settleChanges()
    }

    /**
     * Keeps what a page says about games already in memory, so a reload shows the server's standing. A game that is not
     * in memory is remembered as the page showed it ([listId] is the list of a list page), and a later page that shows
     * it on another side has found a change of another device.
     */
    private fun absorb(
        standings: List<Pair<Long, GameStanding>>,
        startedAt: Long,
        listId: String?,
    ) {
        var changed = false
        for ((gameId, standing) in standings) {
            if (!mayAbsorb(gameId, startedAt)) continue
            val known = confirmed[gameId]
            if (known == null) {
                if (listId != null) seenLists.getOrPut(gameId) { HashSet() } += listId
                val seen = seenStandings.put(gameId, standing)
                val changedSide = seen != null && !seen.isOnTheSameSideAs(standing)
                if (changedSide) {
                    stampEntry(gameId, startedAt)
                    changed = true
                }
            } else if (known.standing != standing) {
                // The page gives no version, and the one held belongs to the standing it replaces.
                confirmed[gameId] = known.copy(standing = standing, version = null)
                // Another device moved the game across: the server dated it again, so older rows lose their date.
                if (!known.standing.isOnTheSameSideAs(standing)) stampEntry(gameId, startedAt)
                countReadChange(gameId, known.standing, standing)
                changed = true
            }
        }
        if (changed) publish()
    }

    /**
     * A read moved what is confirmed for [gameId] from [before] to [after] while a change to the game was on its way.
     * The server may have answered after it applied that change, so the change would find nothing to count when it is
     * confirmed. The overview's counts move here instead, once, and the change counts nothing more. Without a change on
     * its way, a differing read is another device's doing, and the next revalidation of the overview settles it.
     */
    private fun countReadChange(
        gameId: Long,
        before: GameStanding?,
        after: GameStanding,
    ) {
        if (gameId !in entryWork || countsUnsure || before == after) return
        if (before == null) {
            summaryReadAt = null
        } else {
            mutateSummary { it.adjust(before, -1).adjust(after, 1) }
        }
    }

    // Counts that met a change

    /** Whether a change of this account is running or queued, a batch of an import included. */
    private fun hasPendingChanges(): Boolean =
        importsInFlight.isNotEmpty() ||
            entryWork.values.any { it.desired != null } ||
            memberWork.values.any { it.desired != null }

    private fun markCountsUnsure() {
        if (summaryBase == null && summaryRead == null) return
        countsUnsure = true
        countsReadOwed = true
    }

    /** Once the last change is done, however it ended, reads the overview that a change met. */
    private fun readUnsureCounts() {
        val user = owner ?: return
        if (!countsReadOwed || hasPendingChanges()) return
        countsReadOwed = false
        readOverviewAgain(user)
    }

    /** A change is done. The overview is asked for first, so that the pages that read on the news join that read. */
    private fun settleChanges() {
        readUnsureCounts()
        rereadImportOverlap()
    }

    /** Drops the idle bookkeeping of a list the overview no longer holds, such as one another device deleted. */
    private fun forgetListsMissingFrom(summary: LibrarySummary?) {
        val ids = summary?.lists?.map { it.id }?.toSet() ?: return
        for ((listId, work) in listWork.entries.toList()) {
            if (work.createWith == null && work.job == null && listId !in ids) listWork.remove(listId)
        }
    }

    // Imports

    /**
     * A batch of an import is about to send [games]. [noteImported] ends the batch this gives, however it went. A batch
     * of a memory that was emptied since, such as of another account, ends nothing.
     */
    fun importStarted(games: List<Long>): ImportBatch {
        val signedIn = adoptUser() != null
        val batch = ImportBatch(games)
        if (!signedIn) return batch
        importsInFlight += batch
        markOverlap(games.filter(::hasWork))
        return batch
    }

    /**
     * Keeps pages right after [batch]: [answered] says where its games stand now, and with [answerLost] no answer tells
     * whether they were saved, so they are read again when next opened. A read that started before is dropped, and a
     * read of a game this memory does not hold is made again, so its page does not stay without an answer. A game the
     * player changed too is read from the server instead ([rereadImportOverlap]).
     */
    fun noteImported(
        batch: ImportBatch,
        answered: List<ImportRowResult> = emptyList(),
        answerLost: Boolean = false,
    ) {
        if (adoptUser() == null || !importsInFlight.remove(batch)) return
        if (answered.isEmpty() && !answerLost) return settleChanges()
        val games = batch.games
        markOverlap(games.filter(::hasWork))
        val readAgain = games.filter { it !in importOverlap && it in gameReads && it !in confirmed }
        for (gameId in games) {
            touched(gameId)
            stampEntry(gameId, writeSequence)
            gameReads.remove(gameId)
        }
        for (row in answered) {
            if (row.igdbGameId in importOverlap) continue
            val held = confirmed[row.igdbGameId] ?: continue
            // The version and the log held belong to the entry before the import, so the game is read again.
            confirmed[row.igdbGameId] =
                held.copy(standing = GameStanding.ofApiName(row.status), version = null, readAt = null, log = null)
        }
        if (answerLost) games.forEach(::forgetReadTime)
        summaryReadAt = null
        importRevision += 1
        confirmWrite()
        for (gameId in readAgain) scope.launch { readGame(gameId) }
        rereadImportOverlap()
    }

    /**
     * An undo changed games that no answer names, so nothing held or on its way about a game is current. A game the
     * player is changing is read again once the change is over.
     */
    fun noteUndone() {
        if (adoptUser() == null) return
        val held = confirmed.keys + gameReads.keys
        val readAgain = gameReads.keys.filterNot(::hasWork)
        for (gameId in held) {
            touched(gameId)
            stampEntry(gameId, writeSequence)
        }
        val changing = held.filter(::hasWork)
        confirmed.keys.retainAll(changing.toSet())
        gameReads.clear()
        summaryReadAt = null
        importRevision += 1
        markOverlap(changing)
        confirmWrite()
        for (gameId in readAgain) scope.launch { readGame(gameId) }
        rereadImportOverlap()
    }

    /** Whether a change of the player to [gameId] is running or queued. */
    private fun hasWork(gameId: Long): Boolean = gameId in entryWork || memberWork.keys.any { it.gameId == gameId }

    private fun isOnItsWayInAnImport(gameId: Long): Boolean = importsInFlight.any { gameId in it.games }

    private fun markOverlap(games: List<Long>) {
        if (games.isEmpty()) return
        importOverlap += games
        markCountsUnsure()
    }

    /** Makes the next [readGame] of [gameId] ask the server. */
    private fun forgetReadTime(gameId: Long) {
        confirmed[gameId]?.let { confirmed[gameId] = it.copy(readAt = null) }
    }

    /**
     * Once no change of the player to a game of [importOverlap] is left, reads those games from the server. The new
     * [importRevision] tells the pages to check the overview. A game whose batch is still on its way stays, to be read
     * once more after it.
     */
    private fun rereadImportOverlap() {
        if (importOverlap.isEmpty() || importOverlap.any(::hasWork)) return
        val games = importOverlap.toList()
        importOverlap.retainAll(::isOnItsWayInAnImport)
        for (gameId in games) {
            touched(gameId)
            gameReads.remove(gameId)
            forgetReadTime(gameId)
        }
        importRevision += 1
        publish()
        for (gameId in games) scope.launch { readGame(gameId) }
    }

    // The log of one game, read and saved for [RemoteGameLogs]

    /** The entry as the server holds it now, after any change of it that is still on its way. */
    internal suspend fun readEntryForLog(gameId: Long): LibraryRead<LibraryEntry> {
        val user = adoptUser() ?: return LibraryRead.Failed(LibraryReadFailure.SignedOut)
        entryWork[gameId]?.job?.join()
        val result =
            read(user, { remote.entry(gameId) }) { entry, startedAt ->
                if (mayAbsorb(gameId, startedAt)) learnEntry(gameId, entry, startedAt)
                entry
            }
        if (result == LibraryRead.Failed(LibraryReadFailure.NotFound)) {
            // The page still shows the game as it was.
            forgetReadTime(gameId)
            scope.launch { readGame(gameId) }
        }
        return result
    }

    /**
     * Saves [change] to the entry of [gameId] if it is still at [version], and gives the entry as saved, or null when
     * the account or this memory is no longer the one the save was for. The request goes on when the caller is gone,
     * so the pages show what was saved.
     */
    internal suspend fun saveEntryForLog(
        gameId: Long,
        change: LibraryEntryChange,
        version: Long,
    ): LibraryEntry? {
        val user = adoptUser() ?: return null
        val started = epoch
        return scope
            .async {
                // The account can have changed before the request starts: nothing is sent for anyone else's session.
                if (!isStillFor(user, started)) return@async null
                val entry =
                    try {
                        remote.save(gameId, change, ifMatch = version, once = true).entry
                    } catch (error: LibraryException) {
                        if (!isStillFor(user, started)) return@async null
                        if (error.problem == LibraryProblem.SessionEnded) {
                            endSession(user)
                            return@async null
                        }
                        forgetReadTime(gameId)
                        throw error
                    }
                if (!isStillFor(user, started)) return@async null
                // The player has said what the entry holds now, which no earlier removal may bring back.
                removedFields.remove(gameId)
                touched(gameId)
                learnEntry(gameId, entry, writeSequence)
                confirmWrite()
                entry
            }.await()
    }

    /** Takes what an answer says of one entry. A game not read yet keeps waiting for the read that knows its lists. */
    private fun learnEntry(
        gameId: Long,
        entry: LibraryEntry,
        at: Long,
    ) {
        val before = confirmed[gameId] ?: return
        val standing = entry.standing()
        learnDatesChange(gameId, before, GameRecord(standing, before.listIds), at)
        confirmed[gameId] = Confirmed(standing, before.listIds, entry.version, before.readAt, entry.logSummary())
        if (before.standing != standing) countConfirmed(before.standing, standing)
        publish()
    }

    // Commands on entries

    override fun setStatus(
        gameId: Long,
        status: LibraryStatus,
    ) = withRecord(gameId, standingOf(status)) { record ->
        val prior = record.standing
        val target = standingOf(status)
        if (prior == target) return@withRecord
        val content =
            when {
                status == LibraryStatus.Wishlist -> LibraryNoticeContent.AddedToWishlist
                prior == GameStanding.NotInLibrary -> LibraryNoticeContent.AddedToStatus(status)
                prior == GameStanding.OnWishlist -> LibraryNoticeContent.MovedFromWishlist(status)
                else -> LibraryNoticeContent.MovedToStatus(status)
            }
        submitEntry(gameId, EntryIntent(status))
        post(content, undoToStanding(gameId, prior, given = target))
    }

    override fun removeFromCollection(gameId: Long) =
        withRecord(gameId, GameStanding.NotInLibrary) { record ->
            val prior = record.standing as? GameStanding.InCollection ?: return@withRecord
            submitEntry(gameId, EntryIntent(null))
            // A status this app does not know cannot be put back, so there is nothing to take back.
            val undo =
                prior.status?.let {
                    UndoPlan.Entry(gameId, EntryIntent(it, restoreFields = true), from = GameStanding.NotInLibrary)
                }
            post(LibraryNoticeContent.RemovedFromCollection, undo)
        }

    override fun removeFromWishlist(gameId: Long) =
        withRecord(gameId, GameStanding.NotInLibrary) { record ->
            if (record.standing != GameStanding.OnWishlist) return@withRecord
            submitEntry(gameId, EntryIntent(null))
            val undo = UndoPlan.Entry(gameId, EntryIntent(LibraryStatus.Wishlist), from = GameStanding.NotInLibrary)
            post(LibraryNoticeContent.RemovedFromWishlist, undo)
        }

    /**
     * The plan that puts a game back to [prior] after a change that gave it the standing [given]. A standing with an
     * unknown status cannot be restored. The plan applies only while the game stands at [given], and taking back an add
     * removes only the entry that add created, so a game another device changed in between is not deleted.
     */
    private fun undoToStanding(
        gameId: Long,
        prior: GameStanding,
        given: GameStanding,
    ): UndoPlan? =
        when (prior) {
            GameStanding.NotInLibrary -> UndoPlan.Entry(gameId, EntryIntent(null, undoesAdd = true), from = given)
            GameStanding.OnWishlist -> UndoPlan.Entry(gameId, EntryIntent(LibraryStatus.Wishlist), from = given)
            is GameStanding.InCollection -> prior.status?.let { UndoPlan.Entry(gameId, EntryIntent(it), from = given) }
        }

    override fun setOnList(
        listId: String,
        gameId: Long,
        onList: Boolean,
    ) = withRecord(gameId, target = null) { record ->
        if ((listId in record.listIds) == onList) return@withRecord
        val name = visibleList(listId)?.name ?: return@withRecord
        submitMember(listId, gameId, onList)
        if (onList) {
            post(LibraryNoticeContent.AddedToList(listId, name), undo = null)
        } else {
            post(LibraryNoticeContent.RemovedFromList(name), UndoPlan.Member(listId, gameId, on = true))
        }
    }

    /**
     * Runs [command] with where [gameId] stands now. A game this repository has not read yet is read first, so the
     * command knows what it changes and how to take it back. Commands issued before that read returns share it, and
     * each runs with where the game stands after the ones before it, not with what the server answered, so the last
     * one issued is the one that holds.
     *
     * [target] is the standing an entry command asks for, null for a command that is not about the entry. When the
     * read finds the game where the page the player pressed on did not show it, an entry command that is not already
     * at its target changes nothing and the notice says so, so the press is never dropped silently. The page's
     * standing is compared with what the read confirmed, never with what the commands before this one made visible.
     */
    private fun withRecord(
        gameId: Long,
        target: GameStanding?,
        command: (GameRecord) -> Unit,
    ) {
        val user = adoptUser() ?: return
        visibleRecord(gameId)?.let {
            command(it)
            return
        }
        // The read clears what the pages showed of the game.
        val shown = seenStandings[gameId]
        val started = epoch
        scope.launch {
            val result = readGame(gameId)
            if (epoch != started || signedInUser() != user) return@launch
            when (result) {
                is LibraryRead.Value -> {
                    val record = visibleRecord(gameId) ?: result.value
                    val pageWasStale = shown != null && shown != confirmed[gameId]?.standing
                    if (pageWasStale && target != null && record.standing != target) {
                        post(LibraryNoticeContent.Failed(LibraryFailure.Other), undo = null)
                    } else {
                        command(record)
                    }
                }
                is LibraryRead.Failed -> post(LibraryNoticeContent.Failed(result.failure.toFailure()), undo = null)
                LibraryRead.Dropped -> Unit
            }
        }
    }

    private fun submitEntry(
        gameId: Long,
        intent: EntryIntent,
    ) {
        val user = owner ?: return
        val prior = visibleRecord(gameId)?.standing ?: GameStanding.NotInLibrary
        if (!prior.isOnTheSameSideAs(intent.standing)) redatingEntries += gameId
        val overlaps = isOnItsWayInAnImport(gameId)
        val work = entryWork.getOrPut(gameId) { Work() }
        val queued = work.desired
        // A removal can only be taken back with what its own read finds, never with what an earlier one found. One
        // pressed over an Undo that has not arrived removes what the earlier removal read.
        if (intent.status == null && queued?.restoreFields != true) removedFields.remove(gameId)
        // A status picked while an Undo of a removal is still on its way puts back the same fields, and is no new add.
        work.desired =
            if (intent.status != null && queued?.restoreFields == true) {
                intent.copy(restoreFields = true, isUndo = queued.isUndo)
            } else {
                intent
            }
        if (overlaps) markOverlap(listOf(gameId))
        publish()
        if (work.job == null) {
            // What the tab knows now, before a read that lands before the work starts can change it.
            val pressed = confirmed[gameId]
            work.job = scope.launch { runEntryWork(gameId, user, work, pressed) }
        }
    }

    /**
     * Sends the newest intent of [gameId] until it is done. The first send trusts what [pressed] says the tab knew when
     * the player pressed, and a later one what the memory holds. Neither follows a read that lands while the request is
     * on its way: the entry that read found is another device's change, and the server's answer decides what to do.
     */
    private suspend fun runEntryWork(
        gameId: Long,
        user: String,
        work: Work<EntryIntent>,
        pressed: Confirmed?,
    ) {
        val started = epoch
        var pressedKnown = pressed
        while (true) {
            val intent = work.desired ?: break
            val current = confirmed[gameId]
            if (current != null && current.standing == intent.standing) {
                work.desired = null
                publish()
                break
            }
            // The account may have changed after the intent was made: nothing is sent for anyone else's session.
            if (signedInUser() != user || epoch != started) return
            val round = EntryRound(gameId, intent, pressedKnown ?: current, user, started)
            pressedKnown = null
            val outcome = sendEntry(round)
            if (epoch != started) return
            when (outcome) {
                is Sent.Done -> {
                    val before = confirmed[gameId]
                    val standing = outcome.value?.standing() ?: GameStanding.NotInLibrary
                    touched(gameId)
                    val saved = outcome.value
                    confirmed[gameId] =
                        Confirmed(
                            standing,
                            before?.listIds.orEmpty(),
                            saved?.version,
                            before?.readAt,
                            saved?.logSummary(),
                        )
                    countConfirmed(before?.standing, standing)
                    if (work.desired == intent) work.desired = null
                    confirmWrite()
                    reportAdd(round)
                }
                is Sent.Failed ->
                    when (val settled = settleEntry(round, work, outcome.problem)) {
                        Settlement.Arrived -> if (work.desired == intent) work.desired = null
                        EntrySettlement.SendAgain -> Unit
                        is Settlement.Reverted -> {
                            if (epoch != started) return
                            work.desired = null
                            publish()
                            settled.failure?.let { post(LibraryNoticeContent.Failed(it), undo = null) }
                            break
                        }
                    }
            }
            if (epoch != started) return
        }
        if (epoch == started) {
            work.job = null
            if (work.desired == null) finishEntryWork(gameId)
        }
    }

    /**
     * Reports a library add once the server confirmed it. A game the tab knew was outside the library may only be
     * created, so a confirmed save of [round] means the server made the entry for this press. It is judged by what the
     * tab knew when the press began ([EntryRound.known]), never by what a read says meanwhile, since a read that lands
     * during the request can already show an entry that another device made. An Undo, a move between statuses, and a
     * removal report nothing. Two differences are accepted: an add whose answer was lost and that the repository then
     * finds on the server is not counted, because it cannot tell whose entry it is, and a move of a game that another
     * device removed meanwhile is not counted either.
     */
    private fun reportAdd(round: EntryRound) {
        val status = round.intent.status ?: return
        if (round.intent.isUndo || round.known?.standing != GameStanding.NotInLibrary) return
        analytics.track(AnalyticsEvent.LibraryAdd(status))
    }

    /** The entry as the server holds it after the write, or null when it was removed. */
    private suspend fun sendEntry(round: EntryRound): Sent<LibraryEntry?> =
        try {
            val status = round.intent.status
            if (status == null) removeEntry(round) else saveEntry(round, status)
        } catch (error: LibraryException) {
            Sent.Failed(error.problem)
        }

    /**
     * Saves the status with the precondition the tab's knowledge allows. A game the tab knows is not in the library may
     * only be created, because another device may have added it since, and a save over its entry would replace the
     * status and the date it holds. A game in the library is saved only at the version the tab knows. A game a page
     * showed without a version is read first: it is saved at the version read when it still has the status the page
     * showed, and created when it is gone. Any other state ends as a refused precondition.
     */
    private suspend fun saveEntry(
        round: EntryRound,
        status: LibraryStatus,
    ): Sent<LibraryEntry?> {
        val known = round.known
        var createOnly = known?.standing == GameStanding.NotInLibrary
        var version = known?.version
        if (!createOnly && version == null) {
            val state = remote.gameState(round.gameId)
            ensureStillFor(round)
            when (state.record().standing) {
                GameStanding.NotInLibrary -> createOnly = true
                known?.standing -> version = state.entry?.version
                else -> throw LibraryException(LibraryProblem.PreconditionFailed(currentEtag = null))
            }
        }
        if (createOnly) createdVersions.remove(round.gameId)
        // Only an entry created again takes them back: one that was never removed holds its own.
        val fields = if (round.intent.restoreFields && createOnly) removedFields[round.gameId] else null
        val saved = remote.save(round.gameId, entryChange(status, fields), ifMatch = version, createOnly = createOnly)
        if (createOnly && epoch == round.started) createdVersions[round.gameId] = saved.entry.version
        // The entry exists again, so what an earlier removal held is restored or out of date.
        removedFields.remove(round.gameId)
        return Sent.Done(saved.entry)
    }

    /**
     * Removes the entry the player meant, and reads it first so that the removal can be taken back. The entry is
     * deleted only when it is the one the player meant: for the Undo of an add the one that add created, else one that
     * has the status the tab showed. Another is refused as the server refuses a changed version, so the player does
     * not delete what another device kept there. The DELETE names the version that was read, so a change after the
     * read is refused by the server too.
     */
    private suspend fun removeEntry(round: EntryRound): Sent<LibraryEntry?> {
        val gameId = round.gameId
        val entry =
            try {
                remote.entry(gameId).takeUnless { it.removed }
            } catch (error: LibraryException) {
                // An entry that is not there is already removed.
                if (error.problem !is LibraryProblem.NotFound) throw error
                null
            }
        ensureStillFor(round)
        removedFields[gameId] = entry?.toFields()
        if (entry == null) {
            // Removed elsewhere, which the counts may hold already: no sum, they are read again.
            markCountsUnsure()
            return Sent.Done(null)
        }
        val isTheEntryMeant =
            if (round.intent.undoesAdd) {
                entry.version == createdVersions[gameId]
            } else {
                entry.standing() == round.known?.standing
            }
        if (!isTheEntryMeant) {
            throw LibraryException(LibraryProblem.PreconditionFailed(currentEtag = "\"${entry.version}\""))
        }
        try {
            remote.remove(gameId, ifMatch = entry.version)
        } catch (error: LibraryException) {
            if (error.problem !is LibraryProblem.NotFound) throw error
        }
        return Sent.Done(null)
    }

    /**
     * Ends the send with the problem of a session that is over when the account or the memory is no longer the one
     * [round] is for, so that nothing more is sent for it. [settleEntry] ends no session for work that is not current.
     */
    private fun ensureStillFor(round: EntryRound) {
        if (!isStillFor(round.user, round.started)) throw LibraryException(LibraryProblem.SessionEnded)
    }

    private fun isStillFor(
        user: String,
        started: Int,
    ): Boolean = epoch == started && signedInUser() == user

    /**
     * What a failed entry write leaves: [Settlement.Arrived] when it turned out to have reached the server after all,
     * [EntrySettlement.SendAgain] when another device changed the game and the newest intent is to be sent again, else
     * [Settlement.Reverted] with what to tell. The server's own standing replaces the memory's when it can be read.
     */
    private suspend fun settleEntry(
        round: EntryRound,
        work: Work<EntryIntent>,
        problem: LibraryProblem,
    ): EntrySettlement {
        if (problem == LibraryProblem.SessionEnded) {
            // Only while the work is still for this account and this memory: a late 401 ends nothing else.
            if (isStillFor(round.user, round.started)) endSession(round.user)
            return Settlement.Reverted(failure = null)
        }
        // A refused precondition says another device changed the entry: the server's own state decides, as after a lost
        // answer.
        if (problem.isLostAnswer() || problem is LibraryProblem.PreconditionFailed) {
            val state = askServerAbout(round.gameId, round.user, round.started)
            if (epoch != round.started) return Settlement.Reverted(failure = null)
            if (state != null) {
                val before = confirmed[round.gameId]
                // The entry is there, so what an earlier removal held is restored or out of date.
                if (state.record().standing is GameStanding.InCollection) removedFields.remove(round.gameId)
                touched(round.gameId)
                learnDatesChange(round.gameId, before, state.record(), writeSequence)
                confirmed[round.gameId] = state.toConfirmed(timeSource.markNow())
                // What differs may be another device's change, which the counts may hold already: no sum, they are
                // read again.
                markCountsUnsure()
                return judge(round, work, problem, state).also { if (it == Settlement.Arrived) confirmWrite() }
            }
            // Not even a read gets through: the standing is unknown, so it is read again on the next view.
            confirmed[round.gameId]?.let { confirmed[round.gameId] = it.copy(readAt = null) }
        }
        return Settlement.Reverted(problem.toFailure(listName = null))
    }

    /**
     * What the server's answer [state], asked for after [problem] stopped [round], means for the work. The change has
     * arrived when the server holds the standing the round or the newest intent wants. After a refused precondition it
     * is sent again only when the entry has the status the tab knew with a newer version, or is gone: any other state
     * is another device's change to keep. An add that found an entry there, after a refusal or a lost answer, cannot
     * tell whose entry it is, so a removal queued behind it is refused too. A removal queued behind an add that finds
     * the game gone has what the player wanted already.
     */
    private fun judge(
        round: EntryRound,
        work: Work<EntryIntent>,
        problem: LibraryProblem,
        state: GameState,
    ): EntrySettlement {
        val intent = round.intent
        val known = round.known
        val standing = state.record().standing
        val wanted = work.desired
        val reached = standing == intent.standing || standing == wanted?.standing
        val gone = standing == GameStanding.NotInLibrary
        val addRefused = intent.status != null && known?.standing == GameStanding.NotInLibrary && !gone
        val newer = standing == known?.standing && state.entry?.version != known.version
        val changedSince = known != null && known.standing != GameStanding.NotInLibrary && (gone || newer)
        val moved = problem is LibraryProblem.PreconditionFailed && !intent.undoesAdd && changedSince
        return when {
            addRefused && wanted?.status == null -> Settlement.Reverted(problem.toFailure(listName = null))
            reached -> Settlement.Arrived
            !moved -> Settlement.Reverted(problem.toFailure(listName = null))
            // The player ended where the tab began, so there is nothing to add back to a game gone elsewhere.
            gone && wanted?.standing == known.standing -> Settlement.Reverted(failure = null)
            else -> EntrySettlement.SendAgain
        }
    }

    private suspend fun askServerAbout(
        gameId: Long,
        user: String,
        started: Int,
    ): GameState? =
        try {
            remote.gameState(gameId).takeIf { isStillFor(user, started) }
        } catch (error: LibraryException) {
            // Without the error itself, whose cause can quote the answer and its private notes.
            BLogger.debug(message = "The check after a lost answer failed: ${error.problem}")
            null
        }

    // Commands on lists

    private fun submitMember(
        listId: String,
        gameId: Long,
        onList: Boolean,
    ) {
        val user = owner ?: return
        val key = ListGameKey(listId, gameId)
        val wasOnList = listId in visibleRecord(gameId)?.listIds.orEmpty()
        if (wasOnList != onList) redatingItems += key
        val overlaps = isOnItsWayInAnImport(gameId)
        val work = memberWork.getOrPut(key) { Work() }
        work.desired = onList
        if (overlaps) markOverlap(listOf(gameId))
        publish()
        if (work.job == null) work.job = scope.launch { runMemberWork(key, user, work) }
    }

    private suspend fun runMemberWork(
        key: ListGameKey,
        user: String,
        work: Work<Boolean>,
    ) {
        val started = epoch
        // A list made a moment ago must exist on the server first. If it never will, the change goes with it.
        if (listWork[key.listId]?.created?.await() == false) {
            if (epoch == started) {
                work.desired = null
                finishMemberWork(key)
                publish()
            }
            return
        }
        while (epoch == started) {
            val wanted = work.desired ?: break
            val known = confirmed[key.gameId]
            if (known != null && (key.listId in known.listIds) == wanted) {
                work.desired = null
                publish()
                break
            }
            if (signedInUser() != user) return
            val outcome = sendMember(key, wanted)
            if (epoch != started) return
            when (outcome) {
                is Sent.Done -> {
                    val before = confirmed[key.gameId] ?: Confirmed(GameStanding.NotInLibrary, emptySet(), null, null)
                    val ids = if (wanted) before.listIds + key.listId else before.listIds - key.listId
                    touched(key.gameId)
                    confirmed[key.gameId] = before.copy(listIds = ids)
                    countMember(key, wanted, outcome.value)
                    if (work.desired == wanted) work.desired = null
                    confirmWrite()
                }
                is Sent.Failed ->
                    when (val settled = settleMember(key, wanted, outcome.problem, user, started)) {
                        Settlement.Arrived -> if (work.desired == wanted) work.desired = null
                        is Settlement.Reverted -> {
                            if (epoch != started) return
                            work.desired = null
                            publish()
                            settled.failure?.let { post(LibraryNoticeContent.Failed(it), undo = null) }
                            break
                        }
                    }
            }
        }
        if (epoch == started) {
            work.job = null
            if (work.desired == null) finishMemberWork(key)
        }
    }

    /** The list's game count after an add, or null when the server did not say. */
    private suspend fun sendMember(
        key: ListGameKey,
        onList: Boolean,
    ): Sent<Int?> =
        try {
            if (onList) {
                Sent.Done(remote.addToList(key.listId, key.gameId).item.gameCount)
            } else {
                try {
                    remote.removeFromList(key.listId, key.gameId)
                } catch (error: LibraryException) {
                    // A game that is not on the list, or a list that is gone, needs no removal.
                    if (error.problem !is LibraryProblem.NotFound) throw error
                }
                Sent.Done(null)
            }
        } catch (error: LibraryException) {
            Sent.Failed(error.problem)
        }

    private suspend fun settleMember(
        key: ListGameKey,
        wanted: Boolean,
        problem: LibraryProblem,
        user: String,
        started: Int,
    ): Settlement {
        if (problem == LibraryProblem.SessionEnded) {
            // Only while the work is still for this account and this memory: a late 401 ends nothing else.
            if (epoch == started && signedInUser() == user) endSession(user)
            return Settlement.Reverted(failure = null)
        }
        if (problem.isLostAnswer()) {
            val state = askServerAbout(key.gameId, user, started)
            if (epoch != started) return Settlement.Reverted(failure = null)
            if (state != null) {
                val before = confirmed[key.gameId]
                touched(key.gameId)
                learnDatesChange(key.gameId, before, state.record(), writeSequence)
                confirmed[key.gameId] = state.toConfirmed(timeSource.markNow())
                // As for an entry: the counts are read again, not summed.
                markCountsUnsure()
                if ((key.listId in state.listIds) == wanted) {
                    confirmWrite()
                    return Settlement.Arrived
                }
            } else {
                confirmed[key.gameId]?.let { confirmed[key.gameId] = it.copy(readAt = null) }
            }
        }
        val name = visibleList(key.listId)?.name
        if (problem.isListGone()) dropList(key.listId)
        return Settlement.Reverted(problem.toFailure(listName = name))
    }

    override fun createList(
        name: String,
        description: String?,
        isPublic: Boolean,
    ): String {
        val id = Uuid.random().toString()
        val user = adoptUser() ?: return id
        val work = ListWork(created = CompletableDeferred(), createWith = NewListData(name, description, isPublic))
        listWork[id] = work
        publish()
        work.job = scope.launch { runListWork(id, user, work) }
        return id
    }

    override fun deleteList(listId: String) {
        val user = adoptUser() ?: return
        val name = visibleList(listId)?.name ?: return
        val work = workForList(listId) ?: return
        // What is queued for the list goes with it. A member request already in flight is cancelled too, so the
        // list's own delete is the only write left, and no answer of a save can bring the list back.
        for (key in memberWork.keys.filter { it.listId == listId }) cancelMemberWork(key)
        work.stops += 1
        work.delete = true
        publish()
        post(LibraryNoticeContent.ListDeleted(name), undo = null)
        if (work.job == null) work.job = scope.launch { runListWork(listId, user, work) }
    }

    /** The work of a list the overview or this session knows, made on first use. */
    private fun workForList(listId: String): ListWork? {
        listWork[listId]?.let { return it }
        if (visibleList(listId) == null) return null
        return ListWork(created = CompletableDeferred(true)).also { listWork[listId] = it }
    }

    private suspend fun runListWork(
        listId: String,
        user: String,
        work: ListWork,
    ) {
        val started = epoch
        while (epoch == started) {
            if (signedInUser() != user) return
            val deleting = work.delete
            if (!deleting && work.createWith == null) break
            if (deleting && work.createWith != null && !work.createSent) {
                // Never reached the server, so there is nothing to delete.
                listWork.remove(listId)
                work.created.complete(false)
                publish()
                return
            }
            val outcome = sendListStep(deleting, listId, work)
            if (epoch != started) return
            when (outcome) {
                is Sent.Done -> {
                    applyListStep(deleting, listId, work, outcome.value)
                    confirmWrite()
                    if (deleting) return
                }
                is Sent.Failed -> {
                    settleList(deleting, listId, work, outcome.problem, user)
                    if (epoch != started) return
                    // A delete that waited for a create whose answer was lost still goes out: the list may exist.
                    if (deleting) break
                    if (listWork[listId] !== work) return
                }
            }
        }
        if (epoch == started) work.job = null
    }

    private suspend fun sendListStep(
        deleting: Boolean,
        listId: String,
        work: ListWork,
    ): Sent<ServerList?> =
        sending {
            if (deleting) {
                try {
                    remote.deleteList(listId)
                } catch (error: LibraryException) {
                    if (error.problem !is LibraryProblem.NotFound) throw error
                }
                null
            } else {
                val data = checkNotNull(work.createWith)
                work.createSent = true
                try {
                    remote.createList(listId, data.name, data.description, data.isPublic).list.toServerList()
                } catch (error: LibraryException) {
                    // The answer may have been lost after the list was made. The ID makes sending it again safe.
                    if (!error.problem.isLostAnswer()) throw error
                    remote.createList(listId, data.name, data.description, data.isPublic).list.toServerList()
                }
            }
        }

    /** Runs [call], and says how it ended: its value, or why it failed. Only cancellation passes through. */
    private suspend fun <T> sending(call: suspend () -> T): Sent<T> =
        try {
            Sent.Done(call())
        } catch (error: LibraryException) {
            Sent.Failed(error.problem)
        } catch (error: LibraryContractException) {
            BLogger.warning(error, message = "The library answer broke its contract")
            Sent.Failed(LibraryProblem.Unknown(status = 0, code = null))
        }

    private fun applyListStep(
        deleting: Boolean,
        listId: String,
        work: ListWork,
        server: ServerList?,
    ) {
        if (deleting) {
            listWork.remove(listId)
            forgetList(listId)
        } else {
            val data = checkNotNull(work.createWith)
            work.createWith = null
            work.created.complete(true)
            server?.let { listVersions[listId] = it.version }
            mutateSummary { summary ->
                summary.withList(server?.header ?: ListHeader(listId, data.name, data.description, 0, data.isPublic))
            }
            // Once for the list: sending again after a lost answer reaches this line only after its one success.
            analytics.track(AnalyticsEvent.ListCreate())
            if (server?.header?.isPublic == true) analytics.track(AnalyticsEvent.MakePublic(PublicContent.List))
        }
        publish()
    }

    /** Takes a deleted list out of the overview, the versions, and the lists the games are known to be on. */
    private fun forgetList(listId: String) {
        listVersions.remove(listId)
        mutateSummary { summary -> summary.copy(lists = summary.lists.filterNot { it.id == listId }) }
        for ((gameId, record) in confirmed.entries.toList()) {
            if (listId in record.listIds) {
                touched(gameId)
                confirmed[gameId] = record.copy(listIds = record.listIds - listId)
            }
        }
    }

    private fun settleList(
        deleting: Boolean,
        listId: String,
        work: ListWork,
        problem: LibraryProblem,
        user: String,
    ) {
        val name = visibleList(listId)?.name
        if (deleting) {
            work.delete = false
            // A lost answer leaves it open whether the list is gone, so the next overview decides.
            if (problem.isLostAnswer()) summaryReadAt = null
        } else {
            // A delete that waits for a create whose answer may be lost still goes out. Otherwise the list never was.
            if (!work.delete || !problem.isLostAnswer()) listWork.remove(listId) else work.createWith = null
            work.created.complete(false)
            // The list may exist after all, public or not: the overview says, so it is never there unseen.
            if (problem.isLostAnswer()) readOverviewAgain(user)
        }
        if (problem.isListGone()) dropList(listId)
        if (problem == LibraryProblem.SessionEnded) {
            if (signedInUser() == user) scope.launch { endSession(user) }
        } else if (!work.delete) {
            post(LibraryNoticeContent.Failed(problem.toFailure(listName = name)), undo = null)
        }
        publish()
    }

    /** Forgets a list the server says is gone, and what was queued for it. */
    private fun dropList(listId: String) {
        listWork.remove(listId)?.let {
            it.job?.cancel()
            it.stops += 1
        }
        for (key in memberWork.keys.filter { it.listId == listId }) cancelMemberWork(key)
        forgetList(listId)
        publish()
    }

    // Saving a list

    /**
     * Saves what the form touched ([draft]) of the list as the form showed it ([saved]), and tells [done] how it ended.
     * One save of a list runs at a time and the next waits. A switch moved to private goes first, alone and without a
     * version. Then the list is read and compared with what the form showed: a list that is not what the form showed is
     * reported as changed and nothing more is sent. Otherwise only the touched fields that differ are sent, with the
     * version just read, and a refused version is read once more and never retried.
     *
     * What the page shows and what is still to be sent are kept apart. A list whose publish was sent shows as public,
     * and while that request is on its way nothing but its answer settles that. When it ends without an answer, the
     * reads that started before are dropped, unless the session ended. A new overview read is made, unless the list was
     * deleted or gone or the session ended, and only a read that started after the end settles the page. A request the
     * server refused for what it carries proves that nothing was applied, and settles the page as it was. A private
     * answer after a publish without an answer is repeated once, a little later, when its version is not above the
     * publish's, whatever was read meanwhile, because the publish may still land. What is owed stays owed until such an
     * answer is above the publish's or the repeat goes out, so a second press of private before that gets a repeat of
     * its own. The repeat is a save of its own, so it waits its turn, it is dropped when the player moved the switch
     * again or its session, account or list is gone, and it is never told to a form. If it fails, the page shows public
     * again until a new read settles it.
     *
     * A save sends nothing more once its session, account or list is not the one it was made for, and a list dropped
     * meanwhile ends it as gone. The player's own delete, a sign-out and an account change end it without a word, since
     * the form is closed then anyway. A save runs in the repository's scope, so closing its form does not stop it.
     */
    fun saveList(
        listId: String,
        saved: ListHeader,
        draft: ListDraft,
        done: (ListSave) -> Unit,
    ) {
        val user = adoptUser() ?: return
        val work = workForList(listId) ?: return done(ListSave.Gone)
        if (draft.isPublic != null) work.touches += 1
        val saving = Saving(user, epoch, work, work.stops, work.touches, saved, draft)
        val before = work.lastSave
        work.lastSave =
            scope.launch {
                // The save before it, on the same list, ends first.
                before?.join()
                val outcome = runSave(listId, saving)
                // A list dropped meanwhile ends the save as gone. Sign-out, another account or the player's own delete
                // end it without a word.
                val dropped = listWork[listId] !== work && !work.delete
                val silent = saving.isForAnotherAccount() || work.delete
                if (!silent) (outcome ?: ListSave.Gone.takeIf { dropped })?.let(done)
            }
    }

    private fun Saving.isForAnotherAccount(): Boolean = epoch != started || signedInUser() != user

    /** Whether the save must end without a word: the account changed, or the list was deleted or dropped. */
    private fun Saving.isStale(): Boolean = isForAnotherAccount() || work.stops != stops

    /**
     * One request of a save: the change of the list, with the version it must find when [version] is given, or the
     * read of the list when [change] is null. A save that must end without a word, because the account changed or the
     * list was deleted or dropped, sends nothing more and fails as a session that ended does, which no one is told of.
     */
    private suspend fun send(
        saving: Saving,
        listId: String,
        change: ListChange?,
        version: Long? = null,
    ): Sent<ServerList?> {
        if (saving.isStale()) return Sent.Failed(LibraryProblem.SessionEnded)
        val sent =
            sending {
                val list =
                    if (change == null) {
                        remote.listGames(listId, limit = 1).list ?: throw LibraryContractException("No list")
                    } else {
                        remote.updateList(listId, change, version)
                    }
                list.toServerList()
            }
        return if (saving.isStale()) Sent.Failed(LibraryProblem.SessionEnded) else sent
    }

    @Suppress("ReturnCount")
    private suspend fun runSave(
        listId: String,
        saving: Saving,
    ): ListSave? {
        if (!saving.work.created.await()) return ListSave.Gone
        val draft = saving.draft
        val name = draft.name?.let(LibraryRules::cleanName)
        val description = draft.description?.let(LibraryRules::cleanDescription)
        if (draft.isPublic == false) {
            // Without a version: the answer decides whether a publish that was not answered is over.
            when (val sent = send(saving, listId, MAKE_PRIVATE)) {
                is Sent.Failed -> return failure(listId, saving, sent.problem)
                is Sent.Done -> acceptPrivate(listId, saving, sent.value ?: return gone(listId))
            }
        }
        if (draft.name != null && name == null) return ListSave.Rejected(inName = true)
        if (draft.description != null && description == null) return ListSave.Rejected(inName = false)
        if (name == null && description == null && draft.isPublic != true) return ListSave.Saved
        return reconcile(listId, saving, name, description)
    }

    /**
     * A private answer after a publish that had no answer settles the page only with a version above the
     * publish's. An equal one may be the list as it was before that publish, which can still land, so the private
     * choice goes once more a little later, unless the player moved the switch again or the list or session is gone.
     */
    private fun acceptPrivate(
        listId: String,
        saving: Saving,
        server: ServerList,
    ) {
        val work = saving.work
        val owed = work.owed
        val repeat = owed != null && server.version <= owed
        // What is owed stays owed until an answer is above the publish's, or until a repeat goes out.
        if (!repeat) work.owed = null
        acceptList(listId, work, server, settles = !repeat, written = true)
        if (!repeat) return
        scope.launch {
            delay(PRIVATE_AGAIN)
            if (saving.isStale() || work.touches != saving.touches) return@launch
            work.owed = null
            // Like any save, so it waits its turn and ends with the session, the account or the list.
            saveList(listId, saving.saved, ListDraft(isPublic = false)) { again ->
                if (again === ListSave.Unknown || again is ListSave.Refused) {
                    // Whether the server holds it is open again, so the page shows what the publish may have made.
                    work.unsettled = true
                    publish()
                    readOverviewAgain(saving.user)
                }
            }
        }
    }

    @Suppress("ReturnCount")
    private suspend fun reconcile(
        listId: String,
        saving: Saving,
        name: String?,
        description: String?,
    ): ListSave? {
        val saved = saving.saved
        val publish = saving.draft.isPublic == true
        // The second round is the one read after a refused version, which ends the save whatever it finds.
        var afterRefusal = false
        while (true) {
            val read = send(saving, listId, null)
            val server =
                when (read) {
                    is Sent.Failed -> return failure(listId, saving, read.problem)
                    is Sent.Done -> read.value ?: return gone(listId)
                }
            acceptList(listId, saving.work, server, settles = true, written = false)
            val now = server.header
            val newName = name?.takeIf { it != now.name }
            val newText = description?.takeIf { it != now.description.orEmpty() }
            val publishing = publish && !now.isPublic
            if (newName == null && newText == null && !publishing) return ListSave.Saved
            // The list is not what the form showed in some field, or it was refused a version once: nothing more is
            // sent. The switch this save moved to private is no difference.
            val differs =
                now.name != saved.name ||
                    now.description.orEmpty() != saved.description.orEmpty() ||
                    (saving.draft.isPublic != false && now.isPublic != saved.isPublic)
            if (afterRefusal || differs) return ListSave.Changed(now)
            val change =
                ListChange(
                    newName?.let(::field),
                    newText?.let { if (it.isEmpty()) clearField else field(it) },
                    true.takeIf { publishing },
                )
            if (publishing) {
                // The page says public from the send, and nothing but the answer settles that while it is on its way.
                saving.work.unsettled = true
                saving.work.inFlight = true
                publish()
            }
            val sent = send(saving, listId, change, server.version)
            saving.work.inFlight = false
            // The reads that started before this end are stale, whatever the end was. Not when the session ended: the
            // reads that are on their way then are the next session's own.
            if (publishing && !saving.isForAnotherAccount()) summaryGeneration += 1
            when (sent) {
                is Sent.Done -> {
                    val answer = sent.value ?: return gone(listId)
                    acceptList(listId, saving.work, answer, settles = true, written = true)
                    // A list that was private when read and is public in the answer: counted once.
                    if (publishing &&
                        answer.header.isPublic
                    ) {
                        analytics.track(AnalyticsEvent.MakePublic(PublicContent.List))
                    }
                    return ListSave.Saved
                }
                is Sent.Failed ->
                    if (sent.problem !is LibraryProblem.PreconditionFailed) {
                        if (publishing) {
                            // A refusal of the request itself proves nothing was applied. Any other end may follow a
                            // publish that was, so the first private answer later is told apart by its version.
                            saving.work.unsettled = sent.problem !is LibraryProblem.Invalid
                            if (saving.work.unsettled) saving.work.owed = server.version else publish()
                        }
                        return failure(listId, saving, sent.problem)
                    }
            }
            afterRefusal = true
        }
    }

    private fun gone(listId: String): ListSave {
        dropList(listId)
        return ListSave.Gone
    }

    /**
     * Puts what the server says of a list on the page, unless an answer with a newer version came before. An answer,
     * or a read, ends an unanswered publish. [written] says that the answer is to a change of this repository, which
     * makes older reads stale.
     */
    private fun acceptList(
        listId: String,
        work: ListWork,
        server: ServerList,
        settles: Boolean,
        written: Boolean,
    ) {
        val known = listVersions[listId]
        if (known == null || server.version >= known) {
            // A newer list than the overview reads in flight were asked for makes those reads stale.
            if (known != null && server.version > known) summaryGeneration += 1
            listVersions[listId] = server.version
            mutateSummary { summary ->
                if (summary.lists.any { it.id == listId }) summary.withList(server.header) else summary
            }
        }
        if (settles && !work.inFlight) work.unsettled = false
        if (written) confirmWrite() else publish()
    }

    /** What a save that did not finish tells the form, or nothing when the session ended. */
    private fun failure(
        listId: String,
        saving: Saving,
        problem: LibraryProblem,
    ): ListSave? {
        val outcome =
            when {
                problem == LibraryProblem.SessionEnded -> {
                    if (!saving.isStale()) scope.launch { endSession(saving.user) }
                    return null
                }
                problem.isListGone() -> return gone(listId)
                problem is LibraryProblem.Invalid &&
                    (problem.code == INVALID_NAME || problem.code == INVALID_DESCRIPTION) ->
                    return ListSave.Rejected(inName = problem.code == INVALID_NAME)
                problem is LibraryProblem.RateLimited -> ListSave.Refused(tooManyRequests = true)
                problem.isLostAnswer() || problem is LibraryProblem.Unknown -> ListSave.Unknown
                else -> ListSave.Refused(tooManyRequests = false)
            }
        // A publish that was not answered may have happened: the page says public until a read says otherwise.
        if (saving.work.unsettled) readOverviewAgain(saving.user)
        return outcome
    }

    /** One batch of an import on its way, told apart from every other one, also from one with the same games. */
    class ImportBatch internal constructor(
        internal val games: List<Long>,
    )

    /** Reads the overview again, never joining a read that started earlier, which may have been answered before. */
    private fun readOverviewAgain(user: String) {
        summaryEtag = null
        summaryGeneration += 1
        startSummaryRead(user)
    }

    // Notices and undo

    override fun undo(noticeId: Int) {
        // Adopting first empties the memory of another account, so a plan made for that account can never apply here.
        if (adoptUser() == null) return
        val plan = undoPlan
        if (mutableNotice.value?.id != noticeId || plan == null) return
        undoPlan = null
        mutableNotice.value = null
        when (plan) {
            is UndoPlan.Entry -> undoEntry(plan)
            is UndoPlan.Member -> submitMember(plan.listId, plan.gameId, plan.on)
        }
    }

    /**
     * Carries out the Undo of an entry change only while the game stands where that change left it. A game that
     * already stands where the Undo would put it needs nothing, and one that stands anywhere else was changed by
     * another device, whose change the Undo must not overwrite.
     */
    private fun undoEntry(plan: UndoPlan.Entry) {
        when (visibleRecord(plan.gameId)?.standing) {
            plan.intent.standing -> Unit
            plan.from -> submitEntry(plan.gameId, plan.intent.copy(isUndo = true))
            else -> post(LibraryNoticeContent.Failed(LibraryFailure.Other), undo = null)
        }
    }

    override fun dismiss(noticeId: Int) {
        if (mutableNotice.value?.id != noticeId) return
        undoPlan = null
        mutableNotice.value = null
    }

    private fun post(
        content: LibraryNoticeContent,
        undo: UndoPlan?,
    ) {
        lastNoticeId += 1
        undoPlan = undo
        mutableNotice.value = LibraryNotice(lastNoticeId, content, canUndo = undo != null)
    }

    // Memory

    private fun signedInUser(): String? = (sessions.value as? AuthState.SignedIn)?.userId

    /** The signed-in account, which becomes the owner of the memory. The memory of another account is emptied. */
    private fun adoptUser(): String? {
        val user = signedInUser() ?: return null
        if (owner != user) {
            reset()
            owner = user
            publish()
        }
        return user
    }

    private fun reset() {
        epoch += 1
        owner = null
        summaryBase = null
        summaryEtag = null
        summaryReadAt = null
        summaryRead = null
        seenEtag = null
        overviewMissed = false
        countsUnsure = false
        countsReadOwed = false
        confirmed.clear()
        lastWrite.clear()
        // The sequence is never lowered: a read that started before keeps a position no new key can undercut.
        entryDatesFrom.clear()
        itemDatesFrom.clear()
        seenStandings.clear()
        seenLists.clear()
        redatingEntries.clear()
        redatingItems.clear()
        importsInFlight.clear()
        importOverlap.clear()
        gameReads.clear()
        (entryWork.values.mapNotNull { it.job } + memberWork.values.mapNotNull { it.job }).forEach(Job::cancel)
        entryWork.clear()
        memberWork.clear()
        for (work in listWork.values) {
            work.job?.cancel()
            work.stops += 1
            work.created.complete(false)
        }
        listWork.clear()
        listVersions.clear()
        removedFields.clear()
        createdVersions.clear()
        undoPlan = null
        mutableNotice.value = null
        mutableMemory.value = LibraryMemory.Empty.copy(revision = revision, importRevision = importRevision)
    }

    /** The server confirmed a change: an overview that was asked for before it is no longer current. */
    private fun confirmWrite() {
        if (summaryRead != null) {
            markCountsUnsure()
            overviewMissed = true
            summaryRead = null
        }
        summaryGeneration += 1
        readUnsureCounts()
        publish()
    }

    private fun countConfirmed(
        before: GameStanding?,
        after: GameStanding,
    ) {
        if (countsUnsure) return
        if (before == null) {
            summaryReadAt = null
            return
        }
        mutateSummary { it.adjust(before, -1).adjust(after, 1) }
    }

    private fun countMember(
        key: ListGameKey,
        added: Boolean,
        countFromServer: Int?,
    ) {
        // The server's own count is right whatever else happened.
        if (countFromServer == null && countsUnsure) return
        mutateSummary { summary ->
            summary.copy(
                lists =
                    summary.lists.map { list ->
                        if (list.id != key.listId) {
                            list
                        } else {
                            list.copy(
                                gameCount =
                                    countFromServer ?: (list.gameCount + if (added) 1 else -1).coerceAtLeast(0),
                            )
                        }
                    },
            )
        }
    }

    private fun mutateSummary(change: (LibrarySummary) -> LibrarySummary) {
        summaryBase = summaryBase?.let(change)
    }

    private fun publish() {
        val user = owner ?: return
        val games = HashMap<Long, GameRecord>()
        for ((gameId, _) in confirmed) visibleRecord(gameId)?.let { games[gameId] = it }
        for (gameId in entryWork.keys + memberWork.keys.map { it.gameId }) {
            visibleRecord(gameId)?.let { games[gameId] = it }
        }
        mutableMemory.value = LibraryMemory(user, visibleSummary(), games, revision, visibleDates(), importRevision)
    }

    /** The stamps, with every date whose change is on its way held back: no read of it is current yet. */
    private fun visibleDates(): DatesCurrentFrom {
        val shelf = HashMap(entryDatesFrom)
        for (gameId in redatingEntries) shelf[gameId] = DatesCurrentFrom.ON_ITS_WAY
        val lists = HashMap<String, MutableMap<Long, Long>>()
        for ((key, from) in itemDatesFrom) lists.getOrPut(key.listId) { HashMap() }[key.gameId] = from
        for (key in redatingItems) lists.getOrPut(key.listId) { HashMap() }[key.gameId] = DatesCurrentFrom.ON_ITS_WAY
        return DatesCurrentFrom(entries = shelf, listItems = lists)
    }

    private fun visibleRecord(gameId: Long): GameRecord? {
        val base = confirmed[gameId]
        val intent = entryWork[gameId]?.desired
        val members = memberWork.filterKeys { it.gameId == gameId }
        if (base == null && intent == null) return null
        var listIds = base?.listIds.orEmpty()
        for ((key, work) in members) {
            val wanted = work.desired ?: continue
            listIds = if (wanted) listIds + key.listId else listIds - key.listId
        }
        val standing = intent?.standing ?: base?.standing ?: GameStanding.NotInLibrary
        return GameRecord(standing, listIds, base?.log?.takeIf { standing is GameStanding.InCollection })
    }

    private fun visibleSummary(): LibrarySummary? {
        var summary = summaryBase ?: return null
        // Counts that may already hold a change on its way take no sum.
        val counted = if (countsUnsure) emptyMap() else entryWork
        for ((gameId, work) in counted) {
            val wanted = work.desired ?: continue
            val prior = confirmed[gameId]?.standing ?: continue
            summary = summary.adjust(prior, -1).adjust(wanted.standing, 1)
        }
        var lists = summary.lists
        for ((listId, work) in listWork) {
            val data = work.createWith
            if (data != null && lists.none { it.id == listId }) {
                lists =
                    lists +
                    ListSummary(
                        listId,
                        data.name,
                        data.description,
                        gameCount = 0,
                        coverUrls = emptyList(),
                        data.isPublic,
                    )
            }
            // A publish that has not been answered shows as public until an answer or a read says otherwise.
            if (work.unsettled) lists = lists.map { if (it.id == listId) it.copy(isPublic = true) else it }
            if (work.delete) lists = lists.filterNot { it.id == listId }
        }
        val countedMembers = if (countsUnsure) emptyMap() else memberWork
        for ((key, work) in countedMembers) {
            val wanted = work.desired ?: continue
            val has = confirmed[key.gameId]?.listIds?.contains(key.listId) ?: continue
            if (wanted == has) continue
            val change = if (wanted) 1 else -1
            lists =
                lists.map {
                    if (it.id == key.listId) {
                        it.copy(gameCount = (it.gameCount + change).coerceAtLeast(0))
                    } else {
                        it
                    }
                }
        }
        return summary.copy(lists = lists)
    }

    private fun visibleList(listId: String): ListSummary? = visibleSummary()?.lists?.firstOrNull { it.id == listId }

    // Failures

    private fun LibraryProblem.toFailure(listName: String? = null): LibraryFailure {
        val caps = (summaryBase ?: mutableMemory.value.summary)?.caps
        return when (this) {
            LibraryProblem.Network -> LibraryFailure.Network
            is LibraryProblem.RateLimited -> LibraryFailure.TooManyRequests
            is LibraryProblem.Unavailable -> LibraryFailure.Unavailable
            is LibraryProblem.NotFound ->
                if (code == GAME_NOT_FOUND) LibraryFailure.GameNotAddable else LibraryFailure.ListGone
            is LibraryProblem.Conflict ->
                when (code) {
                    LIBRARY_FULL -> LibraryFailure.LibraryFull(caps?.games)
                    LIST_FULL -> LibraryFailure.ListFull(listName, caps?.gamesPerList)
                    LIST_ITEMS_FULL -> LibraryFailure.ListItemsFull(caps?.listGamesTotal)
                    LIST_LIMIT_REACHED -> LibraryFailure.ListLimit(caps?.lists)
                    LIST_DELETED -> LibraryFailure.ListGone
                    else -> LibraryFailure.Other
                }
            else -> LibraryFailure.Other
        }
    }

    private fun LibraryReadFailure.toFailure(): LibraryFailure =
        when (this) {
            LibraryReadFailure.Network -> LibraryFailure.Network
            LibraryReadFailure.TooManyRequests -> LibraryFailure.TooManyRequests
            LibraryReadFailure.Unavailable -> LibraryFailure.Unavailable
            LibraryReadFailure.NotFound -> LibraryFailure.GameNotAddable
            LibraryReadFailure.SignedOut, LibraryReadFailure.Unreadable -> LibraryFailure.Other
        }

    private fun LibraryProblem.isLostAnswer(): Boolean =
        this == LibraryProblem.Network || (this is LibraryProblem.Unavailable && code == null)

    private fun LibraryProblem.isListGone(): Boolean =
        (this is LibraryProblem.NotFound && code != GAME_NOT_FOUND) ||
            (this is LibraryProblem.Conflict && code == LIST_DELETED)

    private companion object {
        val GAME_REUSE = 60.seconds
        const val GAME_NOT_FOUND = "game_not_found"
        const val LIBRARY_FULL = "library_full"
        const val LIST_FULL = "list_full"
        const val LIST_ITEMS_FULL = "list_items_full"
        const val LIST_LIMIT_REACHED = "list_limit_reached"
        const val LIST_DELETED = "list_deleted"
        const val INVALID_NAME = "invalid_name"
        const val INVALID_DESCRIPTION = "invalid_description"
        val PRIVATE_AGAIN = 5.seconds
        val MAKE_PRIVATE = ListChange(isPublic = false)
    }
}

/**
 * What the server holds for a game, as far as this repository knows. [version] is the entry's version. It is null when
 * there is no entry, and when a page showed where the game stands without one.
 */
private data class Confirmed(
    val standing: GameStanding,
    val listIds: Set<String>,
    val version: Long?,
    val readAt: TimeMark?,
    val log: LogSummary? = null,
) {
    val record: GameRecord get() = GameRecord(standing, listIds)
}

private fun GameState.toConfirmed(readAt: TimeMark?): Confirmed =
    record().let { Confirmed(it.standing, it.listIds, entry?.version, readAt, entry?.logSummary()) }

/**
 * What an entry should become: [status] null removes it. [restoreFields] puts back what a removal cleared. [undoesAdd]
 * marks the removal that takes back an add, which deletes only the entry that add created. [isUndo] marks every change
 * that an Undo makes, so that taking back a removal is not counted as an add.
 */
private data class EntryIntent(
    val status: LibraryStatus?,
    val restoreFields: Boolean = false,
    val undoesAdd: Boolean = false,
    val isUndo: Boolean = false,
) {
    val standing: GameStanding get() = status?.let(::standingOf) ?: GameStanding.NotInLibrary
}

private fun standingOf(status: LibraryStatus): GameStanding =
    if (status == LibraryStatus.Wishlist) GameStanding.OnWishlist else GameStanding.InCollection(status)

/**
 * One send of an entry's newest [intent]. [known] is what this repository knew of the game when the send began, which
 * is the state the player acted on, and it stays so while a read lands during the request.
 */
private class EntryRound(
    val gameId: Long,
    val intent: EntryIntent,
    val known: Confirmed?,
    val user: String,
    val started: Int,
)

/** The newest wish for one item, and the coroutine sending it. */
private class Work<I> {
    var desired: I? = null
    var job: Job? = null
}

/** A list waiting to be made. The request that makes it carries [isPublic], so a public list is never seen private. */
private class NewListData(
    val name: String,
    val description: String?,
    val isPublic: Boolean,
)

private class ListWork(
    /** Completes with whether the list exists on the server. A list from the overview already does. */
    val created: CompletableDeferred<Boolean>,
    var createWith: NewListData? = null,
) {
    var createSent = false
    var delete = false
    var job: Job? = null

    /** The page shows the list as public: a publish was sent, and no answer or later read has settled it. */
    var unsettled = false

    /** A publish is on its way, so nothing but its own answer settles the page. */
    var inFlight = false

    /**
     * The version the last publish without an answer was sent with. A private answer not above it is repeated, and it
     * stays owed until one is above it or a repeat goes out.
     */
    var owed: Long? = null

    /** Grows with each save that moves the switch, so a repeat can tell that the player did it again. */
    var touches = 0

    /** The newest save of the list, which the next one waits for. */
    var lastSave: Job? = null

    /** Grows when the saves of the list are stopped: a save that began before it ends without a word. */
    var stops = 0
}

/** A list as the server holds it. */
private class ServerList(
    val header: ListHeader,
    val version: Long,
)

private fun LibraryList.toServerList(): ServerList? = toHeader()?.let { ServerList(it, version) }

/** What one save runs for: the account, the memory it began in, the list's work, and what the form showed and typed. */
@Suppress("LongParameterList")
private class Saving(
    val user: String,
    val started: Int,
    val work: ListWork,
    val stops: Int,
    val touches: Int,
    val saved: ListHeader,
    val draft: ListDraft,
)

/** How a write that failed ended: it reached the server after all, or it did not and the item is taken back. */
private sealed interface Settlement : EntrySettlement {
    data object Arrived : Settlement

    class Reverted(
        val failure: LibraryFailure?,
    ) : Settlement
}

/**
 * How a failed entry write ended: as any [Settlement], or because another device changed the game and the newest
 * intent is sent again.
 */
private sealed interface EntrySettlement {
    data object SendAgain : EntrySettlement
}

private sealed interface Sent<out T> {
    class Done<T>(
        val value: T,
    ) : Sent<T>

    class Failed(
        val problem: LibraryProblem,
    ) : Sent<Nothing>
}

private sealed interface UndoPlan {
    /** [intent] puts the game back, while it stands at [from], the standing the change that is taken back gave it. */
    class Entry(
        val gameId: Long,
        val intent: EntryIntent,
        val from: GameStanding,
    ) : UndoPlan

    class Member(
        val listId: String,
        val gameId: Long,
        val on: Boolean,
    ) : UndoPlan
}

private fun LibrarySummary.adjust(
    standing: GameStanding,
    delta: Int,
): LibrarySummary =
    when (standing) {
        GameStanding.NotInLibrary -> this
        GameStanding.OnWishlist -> copy(wishlistCount = (wishlistCount + delta).coerceAtLeast(0))
        is GameStanding.InCollection ->
            copy(
                collectionTotal = (collectionTotal + delta).coerceAtLeast(0),
                counts =
                    standing.status?.let { status ->
                        counts +
                            (status to ((counts[status] ?: 0) + delta).coerceAtLeast(0))
                    }
                        ?: counts,
            )
    }

/** The summary with [header]'s list added at the end, or updated where it is. */
private fun LibrarySummary.withList(header: ListHeader): LibrarySummary {
    val existing = lists.firstOrNull { it.id == header.id }
    val shown =
        ListSummary(
            id = header.id,
            name = header.name,
            description = header.description,
            gameCount = header.gameCount,
            coverUrls = existing?.coverUrls.orEmpty(),
            isPublic = header.isPublic,
        )
    return copy(lists = if (existing == null) lists + shown else lists.map { if (it.id == header.id) shown else it })
}

private fun LibrarySort.toShelfOrder(): ShelfOrder =
    when (this) {
        LibrarySort.Added -> ShelfOrder.Added
        LibrarySort.Name -> ShelfOrder.Name
        LibrarySort.Release -> ShelfOrder.Release
    }

private fun LibrarySort.toListOrder(): ListOrder =
    when (this) {
        LibrarySort.Added -> ListOrder.Added
        LibrarySort.Name -> ListOrder.Name
        LibrarySort.Release -> ListOrder.Release
    }
