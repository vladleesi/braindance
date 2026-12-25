// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.SessionEndListener
import dev.vladleesi.braindanceapp.logger.BLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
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
 * game on a list) one request runs at a time and the newest intent replaces the one waiting, so a burst of taps sends
 * at most two requests and the server ends up in the last state. An intent equal to what the server already holds
 * sends nothing. A definitive failure takes the item back to the server's state and says why. When the answer to a
 * write is lost, the repository asks the server where the item stands and only then decides, so a change that did
 * arrive is not reported as lost.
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
) : LibraryRepository,
    SessionEndListener {
    private var owner: String? = null

    /** Grows whenever the memory is emptied, so work that started before cannot touch what came after. */
    private var epoch = 0
    private var revision = 0L
    private var summaryBase: LibrarySummary? = null
    private var summaryEtag: String? = null
    private var summaryReadAt: TimeMark? = null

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

    /** The fields an entry had when it was removed, so taking the removal back can restore them. */
    private val removedFields = HashMap<Long, EntryFields?>()
    private var undoPlan: UndoPlan? = null
    private var lastNoticeId = 0
    private val mutableNotice = MutableStateFlow<LibraryNotice?>(null)
    private val mutableMemory = MutableStateFlow(LibraryMemory.Empty)

    override val account: StateFlow<AuthState> get() = sessions

    // A browser's session is read before any page shows, so it is never left unread.
    override val accountUnreadable: StateFlow<Boolean> = MutableStateFlow(false)
    override val memory: StateFlow<LibraryMemory> = mutableMemory.asStateFlow()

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
        val read = scope.async { fetchSummary(user) }
        summaryRead = read
        read.invokeOnCompletion { if (summaryRead === read) summaryRead = null }
        return read.await()
    }

    private fun summaryIsYoungerThan(maxAge: Duration): Boolean {
        val age = summaryReadAt?.elapsedNow() ?: return false
        return summaryBase != null && age < maxAge
    }

    private suspend fun fetchSummary(user: String): LibraryRead<Unit> {
        val generation = summaryGeneration
        val etag = summaryEtag
        return read(user, { remote.overview(etag) }) { answer, _ ->
            when (answer) {
                is Revalidated.NotModified -> if (generation == summaryGeneration) summaryReadAt = timeSource.markNow()
                is Revalidated.Fresh ->
                    if (generation == summaryGeneration) {
                        summaryBase = answer.value.toSummary()
                        summaryEtag = answer.etag
                        summaryReadAt = timeSource.markNow()
                        forgetListsMissingFrom(summaryBase)
                        publish()
                    }
            }
        }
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
                        confirmed[gameId] =
                            Confirmed(record.standing, record.listIds, before?.fields, timeSource.markNow())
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
                    limit = PAGE_SIZE,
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
                    limit = PAGE_SIZE,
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
        if (redatingEntries.remove(gameId)) {
            stampEntry(gameId, ++writeSequence)
            publish()
        }
    }

    private fun finishMemberWork(key: ListGameKey) {
        memberWork.remove(key)
        if (redatingItems.remove(key)) {
            stampItem(key, ++writeSequence)
            publish()
        }
    }

    /** Ends the work of a list game that a list delete or a gone list cancels. The caller publishes. */
    private fun cancelMemberWork(key: ListGameKey) {
        memberWork.remove(key)?.job?.cancel()
        if (redatingItems.remove(key)) stampItem(key, ++writeSequence)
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
                confirmed[gameId] = known.copy(standing = standing)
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
        if (gameId !in entryWork || before == after) return
        if (before == null) {
            summaryReadAt = null
        } else {
            mutateSummary { it.adjust(before, -1).adjust(after, 1) }
        }
    }

    /** Drops the idle bookkeeping of a list the overview no longer holds, such as one another device deleted. */
    private fun forgetListsMissingFrom(summary: LibrarySummary?) {
        val ids = summary?.lists?.map { it.id }?.toSet() ?: return
        for ((listId, work) in listWork.entries.toList()) {
            if (work.createWith == null && work.job == null && listId !in ids) listWork.remove(listId)
        }
    }

    // Commands on entries

    override fun setStatus(
        gameId: Long,
        status: LibraryStatus,
    ) = withRecord(gameId) { record ->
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
        post(content, undoToStanding(gameId, prior))
    }

    override fun removeFromCollection(gameId: Long) =
        withRecord(gameId) { record ->
            val prior = record.standing as? GameStanding.InCollection ?: return@withRecord
            submitEntry(gameId, EntryIntent(null))
            // A status this app does not know cannot be put back, so there is nothing to take back.
            val undo = prior.status?.let { UndoPlan.Entry(gameId, EntryIntent(it, restoreFields = true)) }
            post(LibraryNoticeContent.RemovedFromCollection, undo)
        }

    override fun removeFromWishlist(gameId: Long) =
        withRecord(gameId) { record ->
            if (record.standing != GameStanding.OnWishlist) return@withRecord
            submitEntry(gameId, EntryIntent(null))
            post(LibraryNoticeContent.RemovedFromWishlist, UndoPlan.Entry(gameId, EntryIntent(LibraryStatus.Wishlist)))
        }

    /** The plan that puts a game back to [prior]. A standing with an unknown status cannot be restored. */
    private fun undoToStanding(
        gameId: Long,
        prior: GameStanding,
    ): UndoPlan? =
        when (prior) {
            GameStanding.NotInLibrary -> UndoPlan.Entry(gameId, EntryIntent(null))
            GameStanding.OnWishlist -> UndoPlan.Entry(gameId, EntryIntent(LibraryStatus.Wishlist))
            is GameStanding.InCollection -> prior.status?.let { UndoPlan.Entry(gameId, EntryIntent(it)) }
        }

    override fun setOnList(
        listId: String,
        gameId: Long,
        onList: Boolean,
    ) = withRecord(gameId) { record ->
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
     */
    private fun withRecord(
        gameId: Long,
        command: (GameRecord) -> Unit,
    ) {
        val user = adoptUser() ?: return
        visibleRecord(gameId)?.let {
            command(it)
            return
        }
        val started = epoch
        scope.launch {
            val result = readGame(gameId)
            if (epoch != started || signedInUser() != user) return@launch
            when (result) {
                is LibraryRead.Value -> command(visibleRecord(gameId) ?: result.value)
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
        val work = entryWork.getOrPut(gameId) { Work() }
        work.desired = intent
        publish()
        if (work.job == null) work.job = scope.launch { runEntryWork(gameId, user, work) }
    }

    private suspend fun runEntryWork(
        gameId: Long,
        user: String,
        work: Work<EntryIntent>,
    ) {
        val started = epoch
        while (true) {
            val intent = work.desired ?: break
            val known = confirmed[gameId]
            if (known != null && known.standing == intent.standing) {
                work.desired = null
                publish()
                break
            }
            // The account may have changed after the intent was made: nothing is sent for anyone else's session.
            if (signedInUser() != user || epoch != started) return
            val outcome = sendEntry(gameId, intent)
            if (epoch != started) return
            when (outcome) {
                is Sent.Done -> {
                    val before = confirmed[gameId]
                    touched(gameId)
                    confirmed[gameId] =
                        Confirmed(
                            outcome.value.standing,
                            before?.listIds.orEmpty(),
                            outcome.value.fields,
                            before?.readAt,
                        )
                    countConfirmed(before?.standing, outcome.value.standing)
                    if (work.desired == intent) work.desired = null
                    confirmWrite()
                }
                is Sent.Failed ->
                    when (val settled = settleEntry(gameId, intent, outcome.problem, user, started)) {
                        Settlement.Arrived -> if (work.desired == intent) work.desired = null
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

    private suspend fun sendEntry(
        gameId: Long,
        intent: EntryIntent,
    ): Sent<ConfirmedEntry> =
        try {
            val status = intent.status
            if (status == null) {
                removeEntry(gameId)
            } else {
                val fields = if (intent.restoreFields) removedFields[gameId] else null
                val saved = remote.save(gameId, entryChange(status, fields))
                Sent.Done(ConfirmedEntry(saved.entry.standing(), saved.entry.toFields()))
            }
        } catch (error: LibraryException) {
            Sent.Failed(error.problem)
        }

    /** Reads the fields first when they are not known, so that the removal can be taken back. */
    private suspend fun removeEntry(gameId: Long): Sent<ConfirmedEntry> {
        val fields =
            confirmed[gameId]?.fields
                ?: try {
                    remote.entry(gameId).takeUnless { it.removed }?.toFields()
                } catch (error: LibraryException) {
                    // An entry that is not there is already removed.
                    if (error.problem !is LibraryProblem.NotFound) throw error
                    null
                }
        removedFields[gameId] = fields
        try {
            remote.remove(gameId)
        } catch (error: LibraryException) {
            if (error.problem !is LibraryProblem.NotFound) throw error
        }
        return Sent.Done(ConfirmedEntry(GameStanding.NotInLibrary, fields = null))
    }

    /**
     * What a failed entry write leaves: [Settlement.Arrived] when it turned out to have reached the server after all,
     * else [Settlement.Reverted] with what to tell. The server's own standing replaces the memory's when it can be
     * read.
     */
    private suspend fun settleEntry(
        gameId: Long,
        intent: EntryIntent,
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
            val server = askServerAbout(gameId, user, started)
            if (epoch != started) return Settlement.Reverted(failure = null)
            if (server != null) {
                val before = confirmed[gameId]
                touched(gameId)
                learnDatesChange(gameId, before, server, writeSequence)
                confirmed[gameId] = Confirmed(server.standing, server.listIds, null, timeSource.markNow())
                if (server.standing == intent.standing) {
                    countConfirmed(before?.standing, server.standing)
                    confirmWrite()
                    return Settlement.Arrived
                }
                countConfirmed(before?.standing, server.standing)
            } else {
                // Not even a read gets through: the standing is unknown, so it is read again on the next view.
                confirmed[gameId]?.let { confirmed[gameId] = it.copy(readAt = null) }
            }
        }
        return Settlement.Reverted(problem.toFailure(listName = null))
    }

    private suspend fun askServerAbout(
        gameId: Long,
        user: String,
        started: Int,
    ): GameRecord? =
        try {
            remote.gameState(gameId).record().takeIf { epoch == started && signedInUser() == user }
        } catch (error: LibraryException) {
            BLogger.debug(error, message = "The check after a lost answer failed: ${error.problem}")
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
        val work = memberWork.getOrPut(key) { Work() }
        work.desired = onList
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
                    countMember(key.listId, wanted, outcome.value)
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
            val server = askServerAbout(key.gameId, user, started)
            if (epoch != started) return Settlement.Reverted(failure = null)
            if (server != null) {
                val before = confirmed[key.gameId]
                touched(key.gameId)
                learnDatesChange(key.gameId, before, server, writeSequence)
                confirmed[key.gameId] =
                    Confirmed(server.standing, server.listIds, before?.fields, timeSource.markNow())
                if ((key.listId in server.listIds) == wanted) {
                    countMember(key.listId, wanted, null)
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
    ): String {
        val id = Uuid.random().toString()
        val user = adoptUser() ?: return id
        val work = ListWork(created = CompletableDeferred(), createWith = NewListData(name, description))
        listWork[id] = work
        publish()
        work.job = scope.launch { runListWork(id, user, work) }
        return id
    }

    override fun editList(
        listId: String,
        name: String,
        description: String?,
    ) {
        val user = adoptUser() ?: return
        val work = workForList(listId) ?: return
        work.edit = (work.edit ?: ListEdit()).copy(rename = ListRename(name, description))
        publish()
        if (work.job == null) work.job = scope.launch { runListWork(listId, user, work) }
    }

    override fun setListPublic(
        listId: String,
        isPublic: Boolean,
    ) {
        val user = adoptUser() ?: return
        val work = workForList(listId) ?: return
        work.edit = (work.edit ?: ListEdit()).copy(isPublic = isPublic)
        publish()
        if (work.job == null) work.job = scope.launch { runListWork(listId, user, work) }
    }

    override fun deleteList(listId: String) {
        val user = adoptUser() ?: return
        val name = visibleList(listId)?.name ?: return
        val work = workForList(listId) ?: return
        // What is queued for the list goes with it. A member request already in flight is cancelled too, so the
        // list's own delete is the only write left.
        for (key in memberWork.keys.filter { it.listId == listId }) cancelMemberWork(key)
        work.edit = null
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
            val step =
                when {
                    work.delete -> ListStep.Delete
                    work.createWith != null -> ListStep.Create
                    work.edit != null -> ListStep.Edit
                    else -> break
                }
            if (step == ListStep.Delete && work.createWith != null && !work.createSent) {
                // Never reached the server, so there is nothing to delete.
                listWork.remove(listId)
                work.created.complete(false)
                publish()
                return
            }
            val sentEdit = work.edit
            val outcome = sendListStep(step, listId, work)
            if (epoch != started) return
            when (outcome) {
                is Sent.Done -> {
                    applyListStep(step, listId, work, outcome.value, sentEdit)
                    confirmWrite()
                    if (step == ListStep.Delete) return
                }
                is Sent.Failed -> {
                    settleList(step, listId, work, outcome.problem, user)
                    if (epoch != started) return
                    if (step == ListStep.Create) return
                    break
                }
            }
        }
        if (epoch == started) work.job = null
    }

    private suspend fun sendListStep(
        step: ListStep,
        listId: String,
        work: ListWork,
    ): Sent<ListHeader?> =
        try {
            when (step) {
                ListStep.Create -> {
                    val data = checkNotNull(work.createWith)
                    work.createSent = true
                    try {
                        Sent.Done(remote.createList(listId, data.name, data.description).list.toHeader())
                    } catch (error: LibraryException) {
                        // The answer may have been lost after the list was made. The ID makes sending it again safe.
                        if (!error.problem.isLostAnswer()) throw error
                        Sent.Done(remote.createList(listId, data.name, data.description).list.toHeader())
                    }
                }
                ListStep.Edit -> {
                    val edit = checkNotNull(work.edit)
                    val change =
                        ListChange(
                            name = edit.rename?.let { field(it.name) },
                            description = edit.rename?.let { it.description?.let(::field) ?: clearField },
                            isPublic = edit.isPublic,
                        )
                    Sent.Done(remote.updateList(listId, change).toHeader())
                }
                ListStep.Delete -> {
                    try {
                        remote.deleteList(listId)
                    } catch (error: LibraryException) {
                        if (error.problem !is LibraryProblem.NotFound) throw error
                    }
                    Sent.Done(null)
                }
            }
        } catch (error: LibraryException) {
            Sent.Failed(error.problem)
        } catch (error: LibraryContractException) {
            BLogger.warning(error, message = "The library answer broke its contract")
            Sent.Failed(LibraryProblem.Unknown(status = 0, code = null))
        }

    private fun applyListStep(
        step: ListStep,
        listId: String,
        work: ListWork,
        header: ListHeader?,
        sentEdit: ListEdit?,
    ) {
        when (step) {
            ListStep.Create -> {
                val data = checkNotNull(work.createWith)
                work.createWith = null
                work.created.complete(true)
                mutateSummary { summary ->
                    val shown = header ?: ListHeader(listId, data.name, data.description, 0)
                    summary.withList(shown)
                }
            }
            ListStep.Edit -> {
                // An edit made while this one was on its way stays, and is sent next.
                if (work.edit == sentEdit) work.edit = null
                if (header != null) mutateSummary { it.withList(header) }
            }
            ListStep.Delete -> {
                listWork.remove(listId)
                mutateSummary { summary -> summary.copy(lists = summary.lists.filterNot { it.id == listId }) }
                for ((gameId, record) in confirmed.entries.toList()) {
                    if (listId in record.listIds) {
                        touched(gameId)
                        confirmed[gameId] = record.copy(listIds = record.listIds - listId)
                    }
                }
            }
        }
        publish()
    }

    private fun settleList(
        step: ListStep,
        listId: String,
        work: ListWork,
        problem: LibraryProblem,
        user: String,
    ) {
        val name = visibleList(listId)?.name
        when (step) {
            ListStep.Create -> {
                listWork.remove(listId)
                work.created.complete(false)
            }
            ListStep.Edit -> work.edit = null
            ListStep.Delete -> {
                work.delete = false
                // A lost answer leaves it open whether the list is gone, so the next overview decides.
                if (problem.isLostAnswer()) summaryReadAt = null
            }
        }
        if (problem.isListGone() && step != ListStep.Create) dropList(listId)
        if (problem == LibraryProblem.SessionEnded) {
            if (signedInUser() == user) scope.launch { endSession(user) }
        } else {
            post(LibraryNoticeContent.Failed(problem.toFailure(listName = name)), undo = null)
        }
        publish()
    }

    /** Forgets a list the server says is gone, and what was queued for it. */
    private fun dropList(listId: String) {
        listWork.remove(listId)?.job?.cancel()
        for (key in memberWork.keys.filter { it.listId == listId }) cancelMemberWork(key)
        mutateSummary { summary -> summary.copy(lists = summary.lists.filterNot { it.id == listId }) }
        for ((gameId, record) in confirmed.entries.toList()) {
            if (listId in record.listIds) {
                touched(gameId)
                confirmed[gameId] = record.copy(listIds = record.listIds - listId)
            }
        }
        publish()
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
            is UndoPlan.Entry -> submitEntry(plan.gameId, plan.intent)
            is UndoPlan.Member -> submitMember(plan.listId, plan.gameId, plan.on)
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
        confirmed.clear()
        lastWrite.clear()
        // The sequence is never lowered: a read that started before keeps a position no new key can undercut.
        entryDatesFrom.clear()
        itemDatesFrom.clear()
        seenStandings.clear()
        seenLists.clear()
        redatingEntries.clear()
        redatingItems.clear()
        gameReads.clear()
        (entryWork.values.mapNotNull { it.job } + memberWork.values.mapNotNull { it.job }).forEach(Job::cancel)
        entryWork.clear()
        memberWork.clear()
        for (work in listWork.values) {
            work.job?.cancel()
            work.created.complete(false)
        }
        listWork.clear()
        removedFields.clear()
        undoPlan = null
        mutableNotice.value = null
        mutableMemory.value = LibraryMemory.Empty.copy(revision = revision)
    }

    /** The server confirmed a change: counts that were asked for before it are no longer current. */
    private fun confirmWrite() {
        revision += 1
        summaryGeneration += 1
        publish()
    }

    private fun countConfirmed(
        before: GameStanding?,
        after: GameStanding,
    ) {
        if (before == null) {
            summaryReadAt = null
            return
        }
        mutateSummary { it.adjust(before, -1).adjust(after, 1) }
    }

    private fun countMember(
        listId: String,
        added: Boolean,
        countFromServer: Int?,
    ) {
        mutateSummary { summary ->
            summary.copy(
                lists =
                    summary.lists.map { list ->
                        if (list.id != listId) {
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
        mutableMemory.value = LibraryMemory(user, visibleSummary(), games, revision, visibleDates())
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
        return GameRecord(standing, listIds)
    }

    private fun visibleSummary(): LibrarySummary? {
        var summary = summaryBase ?: return null
        for ((gameId, work) in entryWork) {
            val wanted = work.desired ?: continue
            val prior = confirmed[gameId]?.standing ?: continue
            summary = summary.adjust(prior, -1).adjust(wanted.standing, 1)
        }
        var lists = summary.lists
        for ((listId, work) in listWork) {
            val data = work.createWith
            if (data != null && lists.none { it.id == listId }) {
                lists = lists + ListSummary(listId, data.name, data.description, gameCount = 0, coverUrls = emptyList())
            }
            val edit = work.edit
            if (edit != null) {
                lists =
                    lists.map {
                        if (it.id != listId) return@map it
                        val renamed =
                            edit.rename?.let { rename -> it.copy(name = rename.name, description = rename.description) }
                                ?: it
                        renamed.copy(isPublic = edit.isPublic ?: renamed.isPublic)
                    }
            }
            if (work.delete) lists = lists.filterNot { it.id == listId }
        }
        for ((key, work) in memberWork) {
            val wanted = work.desired ?: continue
            val has = confirmed[key.gameId]?.listIds?.contains(key.listId) ?: continue
            if (wanted == has) continue
            val change = if (wanted) 1 else -1
            lists =
                lists.map {
                    if (it.id ==
                        key.listId
                    ) {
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
        const val PAGE_SIZE = 48
        val GAME_REUSE = 60.seconds
        const val GAME_NOT_FOUND = "game_not_found"
        const val LIBRARY_FULL = "library_full"
        const val LIST_FULL = "list_full"
        const val LIST_ITEMS_FULL = "list_items_full"
        const val LIST_LIMIT_REACHED = "list_limit_reached"
        const val LIST_DELETED = "list_deleted"
    }
}

/** What the server holds for a game, as far as this repository knows. [fields] is null until a write or a read says. */
private data class Confirmed(
    val standing: GameStanding,
    val listIds: Set<String>,
    val fields: EntryFields?,
    val readAt: TimeMark?,
) {
    val record: GameRecord get() = GameRecord(standing, listIds)
}

private class ConfirmedEntry(
    val standing: GameStanding,
    val fields: EntryFields?,
)

/** What an entry should become: [status] null removes it. [restoreFields] puts back what a removal cleared. */
private data class EntryIntent(
    val status: LibraryStatus?,
    val restoreFields: Boolean = false,
) {
    val standing: GameStanding get() = status?.let(::standingOf) ?: GameStanding.NotInLibrary
}

private fun standingOf(status: LibraryStatus): GameStanding =
    if (status == LibraryStatus.Wishlist) GameStanding.OnWishlist else GameStanding.InCollection(status)

/** The newest wish for one item, and the coroutine sending it. */
private class Work<I> {
    var desired: I? = null
    var job: Job? = null
}

private class NewListData(
    val name: String,
    val description: String?,
)

/** What a list is waiting to change: its name and description, its visibility, or both. */
private data class ListEdit(
    val rename: ListRename? = null,
    val isPublic: Boolean? = null,
)

private data class ListRename(
    val name: String,
    val description: String?,
)

private class ListWork(
    /** Completes with whether the list exists on the server. A list from the overview already does. */
    val created: CompletableDeferred<Boolean>,
    var createWith: NewListData? = null,
) {
    var createSent = false
    var edit: ListEdit? = null
    var delete = false
    var job: Job? = null
}

private enum class ListStep { Create, Edit, Delete }

/** How a write that failed ended: it reached the server after all, or it did not and the item is taken back. */
private sealed interface Settlement {
    data object Arrived : Settlement

    class Reverted(
        val failure: LibraryFailure?,
    ) : Settlement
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
    class Entry(
        val gameId: Long,
        val intent: EntryIntent,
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
