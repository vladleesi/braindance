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
    private val analytics: Analytics = Analytics.None,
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
        withdrawUndoOfAdoptedAdd(gameId)
        if (redatingEntries.remove(gameId)) {
            stampEntry(gameId, ++writeSequence)
            publish()
        }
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
        val work = entryWork.getOrPut(gameId) { Work() }
        work.desired = intent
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
                    confirmed[gameId] =
                        Confirmed(standing, before?.listIds.orEmpty(), outcome.value?.version, before?.readAt)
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
        val fields = if (round.intent.restoreFields) removedFields[round.gameId] else null
        val saved = remote.save(round.gameId, entryChange(status, fields), ifMatch = version, createOnly = createOnly)
        if (createOnly && epoch == round.started) createdVersions[round.gameId] = saved.entry.version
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
        if (entry == null) return Sent.Done(null)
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
                touched(round.gameId)
                learnDatesChange(round.gameId, before, state.record(), writeSequence)
                confirmed[round.gameId] = state.toConfirmed(timeSource.markNow())
                countConfirmed(before?.standing, state.record().standing)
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
            val state = askServerAbout(key.gameId, user, started)
            if (epoch != started) return Settlement.Reverted(failure = null)
            if (state != null) {
                val before = confirmed[key.gameId]
                touched(key.gameId)
                learnDatesChange(key.gameId, before, state.record(), writeSequence)
                confirmed[key.gameId] = state.toConfirmed(timeSource.markNow())
                if ((key.listId in state.listIds) == wanted) {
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
                // Once for the list: sending again after a lost answer reaches this line only after its one success.
                analytics.track(AnalyticsEvent.ListCreate())
            }
            ListStep.Edit -> {
                // Read before the answer replaces it. A list the overview lacks was made here, so it was private.
                val wasPublic = summaryBase?.lists?.firstOrNull { it.id == listId }?.isPublic ?: false
                // An edit made while this one was on its way stays, and is sent next.
                if (work.edit == sentEdit) work.edit = null
                if (header != null) mutateSummary { it.withList(header) }
                // The server's answer decides: a list that was public already, or a choice it did not keep, is no news.
                val becamePublic = sentEdit?.isPublic == true && header?.isPublic == true && !wasPublic
                if (becamePublic) analytics.track(AnalyticsEvent.MakePublic(PublicContent.List))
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
        createdVersions.clear()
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

/**
 * What the server holds for a game, as far as this repository knows. [version] is the entry's version. It is null when
 * there is no entry, and when a page showed where the game stands without one.
 */
private data class Confirmed(
    val standing: GameStanding,
    val listIds: Set<String>,
    val version: Long?,
    val readAt: TimeMark?,
) {
    val record: GameRecord get() = GameRecord(standing, listIds)
}

private fun GameState.toConfirmed(readAt: TimeMark?): Confirmed =
    record().let { Confirmed(it.standing, it.listIds, entry?.version, readAt) }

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
