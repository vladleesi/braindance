// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.analytics.Analytics
import dev.vladleesi.braindanceapp.analytics.AnalyticsEvent
import dev.vladleesi.braindanceapp.data.Outcome
import dev.vladleesi.braindanceapp.data.auth.AccountLeftListener
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.SessionEndListener
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.games.GameItem
import dev.vladleesi.braindanceapp.data.games.GamesRemote
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.ImportRecord
import dev.vladleesi.braindanceapp.data.library.ImportRequest
import dev.vladleesi.braindanceapp.data.library.ImportRow
import dev.vladleesi.braindanceapp.data.library.ImportRowResult
import dev.vladleesi.braindanceapp.data.library.ImportsInfo
import dev.vladleesi.braindanceapp.data.library.LibraryException
import dev.vladleesi.braindanceapp.data.library.LibraryProblem
import dev.vladleesi.braindanceapp.data.library.LibraryRemote
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LibrarySummary
import dev.vladleesi.braindanceapp.data.library.RemoteLibraryRepository
import dev.vladleesi.braindanceapp.data.profile.ProfileException
import dev.vladleesi.braindanceapp.data.profile.ProfileRemote
import dev.vladleesi.braindanceapp.data.safeCall
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.ScreenViewModel
import dev.vladleesi.braindanceapp.ui.common.toYearCards
import dev.vladleesi.braindanceapp.ui.search.GameSearchViewModel
import dev.vladleesi.braindanceapp.ui.search.SearchState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlin.uuid.Uuid

/** The routes an import reads and writes. */
class ImportRemotes(
    val library: LibraryRemote,
    val games: GamesRemote,
    val profiles: ProfileRemote,
)

/**
 * The import of games into the library, one for the whole page, so that the picks outlive the page that shows them.
 * Nothing of it is written to storage.
 *
 * **The draft** is what the player chose, and which games have an answer. It belongs to one account. A session that
 * ends by itself ([sessionEnded]) hides it until the same account signs in again, another account deletes it, and so
 * does its own account leaving on purpose ([accountLeft]).
 *
 * **A run** is one press of Import, "Try again" or "Save the rest". It belongs to the session of that moment and to a
 * number. Before every request and after every answer both must still match, so a run never sends as another account
 * and a late answer is dropped. The same holds for the reads of standings and of the profile.
 *
 * Like the library, it is not thread safe and runs on the main thread.
 */
class ImportViewModel(
    /** Also told of every batch, so that the library's pages stay right. */
    private val library: RemoteLibraryRepository,
    private val remotes: ImportRemotes,
    /** This page's own search, so that the one in the header keeps its text. */
    val search: GameSearchViewModel,
    private val sessions: SessionManager,
    private val analytics: Analytics,
    private val clock: Clock = Clock.System,
) : ScreenViewModel(),
    SessionEndListener,
    AccountLeftListener {
    private val saver = ImportSaver(remotes.library)
    private var draft = Draft(userId = null)

    /** Grows with every run that starts and every run that is ended. */
    private var runs = 0

    /** Grows with every review, so an older one does not end the newer one's reading. */
    private var reviews = 0

    private var closed = false
    private var checking = false
    private val standings = HashMap<Int, GameStanding>()
    private val popular = HashMap<ImportPlatform, List<GameCardModel>>()
    private var popularFailed = false

    /** Grows with every request for a list, so that only the newest one can say that it failed. */
    private var popularRequests = 0

    /** The platforms whose own list did not come, so that the list of all time stands for it. */
    private val popularOfAll = HashSet<ImportPlatform>()
    private val mutableState = MutableStateFlow(snapshot())

    val state: StateFlow<ImportState> = mutableState.asStateFlow()

    override fun onLoad() {
        viewModelScope.launch { library.account.collect(::follow) }
        viewModelScope.launch {
            search.state.collect { found ->
                if (found is SearchState.Results) readStandings(found.games.map { it.id }.filterNot { it in standings })
            }
        }
    }

    /** Asks again what may have changed since the page was last shown. */
    override fun onRefresh() {
        if (library.account.value !is AuthState.SignedIn) return
        checkOpen()
        when (draft.step) {
            ImportStep.Pick, ImportStep.Where -> readStandings(tiles())
            ImportStep.Review -> {
                checkReview()
                readStandings(tiles() - draft.picks.keys)
            }
            else -> Unit
        }
    }

    /** The games the picker can show: the picks, the popular ones and what the search found. */
    private fun tiles(): List<Int> {
        val found = (search.state.value as? SearchState.Results)?.games.orEmpty()
        return (draft.picks.keys + (found + popular[draft.platform].orEmpty()).map { it.id }).distinct()
    }

    override fun sessionEnded() {
        val saving = draft.step == ImportStep.Saving
        endRun()
        // A run the player had stopped stays stopped.
        if (saving && draft.stopped.isCompleted) endAsStopped()
        standings.clear()
        draft.review = Review()
        search.forget()
        publish()
    }

    override fun accountLeft(userId: String) {
        if (draft.userId != userId) return
        replaceDraft(userId = null)
        publish()
    }

    private fun follow(account: AuthState) {
        if (account is AuthState.SignedIn && draft.userId != account.userId) replaceDraft(account.userId)
        publish()
        onRefresh()
    }

    private fun replaceDraft(userId: String?) {
        endRun()
        draft = Draft(userId)
        standings.clear()
        closed = false
        checking = false
        search.forget()
    }

    /** Ends the run without waiting for it. A batch that is on its way may still be saved. */
    private fun endRun() {
        runs += 1
        draft.uncertain += draft.sending
        draft.sending = emptyList()
        if (draft.step == ImportStep.Saving) {
            draft.step = ImportStep.Stopped
            // A draft that is replaced never shows again, so a run seen stopped here lost its session.
            draft.stop = ImportStopReason.SignedOut
        }
    }

    private fun checkOpen() {
        val current = draft
        val key = sessions.sessionKey()
        viewModelScope.launch {
            val open =
                try {
                    remotes.library.imports().open
                } catch (error: LibraryException) {
                    // A server without the route has no imports. Any other failure is met again at Import.
                    error.problem !is LibraryProblem.NotFound
                }
            if (current === draft && key == sessions.sessionKey() && draft.step != ImportStep.Saving) {
                closed = !open
                publish()
            }
        }
    }

    // Picking

    fun choosePlatform(platform: ImportPlatform) {
        if (draft.step != ImportStep.Platform) return
        draft.platform = platform
        draft.step = ImportStep.Pick
        loadPopular()
        publish()
    }

    /** Loads the popular games of the platform, or else the popular games of all time. */
    fun loadPopular() {
        val platform = draft.platform ?: return
        popularFailed = false
        val request = ++popularRequests
        publish()
        popular[platform]?.let { return readStandings(it.map(GameCardModel::id)) }
        viewModelScope.launch {
            val own = platform.popular?.let { name -> cardsOrNull { remotes.games.popularByPlatform(name) } }
            val found = own ?: cardsOrNull { remotes.games.allTime() }
            if (found == null) {
                if (request == popularRequests) popularFailed = true
            } else {
                popular[platform] = found
                if (own == null && platform.popular != null) popularOfAll += platform
                readStandings(found.map { it.id })
            }
            publish()
        }
    }

    private suspend fun cardsOrNull(load: suspend () -> List<GameItem>): List<GameCardModel>? =
        (safeCall(load) as? Outcome.Success)
            ?.value
            ?.toYearCards()
            ?.take(POPULAR_SHOWN)
            ?.ifEmpty { null }

    /** Picks a game that shows on the page, or takes the pick back. A game in the collection cannot be picked. */
    fun toggle(gameId: Int) {
        if (draft.step != ImportStep.Pick) return
        // A game picked again starts without what the review said about it before.
        draft.changes.remove(gameId)
        if (draft.picks.remove(gameId) == null) {
            if (standings[gameId] is GameStanding.InCollection) return
            val results = search.state.value as? SearchState.Results
            val shown = results?.games.orEmpty() + popular[draft.platform].orEmpty()
            draft.picks[gameId] = shown.firstOrNull { it.id == gameId } ?: return
        }
        publish()
    }

    /** Goes to the next step when this one has what it needs. */
    fun next() {
        when (draft.step) {
            ImportStep.Pick -> if (draft.picks.isNotEmpty()) draft.step = ImportStep.Where
            ImportStep.Where ->
                if (draft.status != null) {
                    draft.step = ImportStep.Review
                    checkReview()
                }
            else -> Unit
        }
        publish()
    }

    fun back() {
        draft.step =
            when (draft.step) {
                ImportStep.Pick -> ImportStep.Platform
                ImportStep.Where -> ImportStep.Pick
                ImportStep.Review -> ImportStep.Where
                else -> return
            }
        publish()
    }

    /** The one answer for all picked games. */
    fun answer(status: LibraryStatus) {
        if (draft.step != ImportStep.Where) return
        draft.status = status
        publish()
    }

    // Review

    /** Gives one game of the review its own status, or leaves it out with null. */
    fun change(
        gameId: Int,
        status: LibraryStatus?,
    ) {
        if (draft.step != ImportStep.Review) return
        draft.changes[gameId] = status
        publish()
    }

    fun putBack(gameId: Int) {
        if (draft.step != ImportStep.Review) return
        draft.changes.remove(gameId)
        publish()
    }

    /**
     * Reads what the review says: where the games stand, what the library holds, and who can see it. It is taken as a
     * whole, and only from the newest review, so that Import sends what the page shows.
     */
    private fun checkReview() {
        val current = draft
        val key = sessions.sessionKey()
        val number = ++reviews
        checking = true
        standings.keys.removeAll(current.picks.keys)
        current.review = Review()
        publish()
        val isCurrent = { number == reviews && current === draft && key == sessions.sessionKey() }
        viewModelScope.launch {
            val review =
                coroutineScope {
                    val found = async { fetchStandings(current.picks.keys.toList(), isCurrent) }
                    val audiences = async { readAudiences() }
                    library.refreshSummary()
                    Review(found.await(), library.memory.value.summary, audiences.await())
                }
            if (!isCurrent()) return@launch
            current.review = review
            checking = false
            publish()
        }
    }

    /** A read for the picker, dropped once a newer review has read. */
    private fun readStandings(gameIds: List<Int>) {
        if (gameIds.isEmpty()) return
        val current = draft
        val key = sessions.sessionKey()
        val review = reviews
        viewModelScope.launch {
            fetchStandings(gameIds) { review == reviews && current === draft && key == sessions.sessionKey() }
            publish()
        }
    }

    /** Reads where the games stand and keeps it, as far as the reading gets while [isCurrent]. */
    private suspend fun fetchStandings(
        gameIds: List<Int>,
        isCurrent: () -> Boolean,
    ): Map<Int, GameStanding> {
        val read = HashMap<Int, GameStanding>()
        for (chunk in gameIds.chunked(STANDINGS_PER_REQUEST)) {
            if (!isCurrent()) break
            val found =
                try {
                    remotes.library.standings(chunk.map(Int::toLong)).games.associate {
                        it.igdbGameId.toInt() to
                            it.status
                    }
                } catch (error: LibraryException) {
                    // The games stay unknown: they can be picked, and the server decides.
                    break
                }
            if (!isCurrent()) break
            for (gameId in chunk) read[gameId] = GameStanding.ofApiName(found[gameId])
            standings += read
        }
        return read
    }

    /** Who sees the collection and the wishlist, or null when the profile does not come. */
    private suspend fun readAudiences(): Pair<ImportAudience, ImportAudience>? {
        val mine =
            try {
                remotes.profiles.mine()
            } catch (error: ProfileException) {
                return null
            }

        fun audience(shown: Boolean) =
            if (mine.publicProfile && !mine.hidden && shown) ImportAudience.Everyone else ImportAudience.OnlyYou
        return audience(mine.showGames) to audience(mine.showWishlist)
    }

    private fun rows(): List<ImportReviewRow> {
        val answer = draft.status ?: return emptyList()
        // A review that could not check every pick asks for no move.
        val checkedAll = draft.picks.keys.all { it in draft.review.standings }
        return draft.picks.values.map { game ->
            val changed = draft.changes[game.id]
            val status = changed ?: answer
            val standing = draft.review.standings[game.id]
            val onWishlist = standing == GameStanding.OnWishlist
            val kind =
                when {
                    game.id in draft.changes && changed == null -> ImportRowKind.LeftOut
                    standing is GameStanding.InCollection -> ImportRowKind.Owned
                    onWishlist && status == LibraryStatus.Wishlist -> ImportRowKind.Owned
                    else -> ImportRowKind.Add
                }
            ImportReviewRow(
                game = game,
                status = if (standing is GameStanding.InCollection) standing.status else status,
                kind = kind,
                leavesWishlist = checkedAll && onWishlist && kind == ImportRowKind.Add,
            )
        }
    }

    /** How many games of [rows] the library does not hold yet. One on the wishlist is in it already. */
    private fun newGames(rows: List<ImportReviewRow>): Int =
        rows.count { it.kind == ImportRowKind.Add && draft.review.standings[it.game.id] != GameStanding.OnWishlist }

    private fun overBy(rows: List<ImportReviewRow>): Int {
        val room = draft.review.cap ?: return 0
        val new = newGames(rows)
        return if (new == 0) 0 else (draft.review.held + new - room).coerceAtLeast(0)
    }

    // Saving

    /** Saves the games the review shows as new. */
    fun startImport() {
        if (draft.step != ImportStep.Review || checking) return
        val rows = rows()
        val adding = rows.filter { it.kind == ImportRowKind.Add }
        if (adding.isEmpty() || overBy(rows) > 0) return
        draft.rows =
            adding.mapNotNull { row ->
                // Only a game already in the collection can be without a status, and none of these is in it.
                val status = row.status ?: return@mapNotNull null
                ImportRow(row.game.id.toLong(), status.apiName, fromWishlist = true.takeIf { row.leavesWishlist })
            }
        draft.owned = rows.count { it.kind == ImportRowKind.Owned }
        draft.results.clear()
        draft.lostEarlier.clear()
        draft.foundCounted.clear()
        draft.uncertain.clear()
        draft.givenUp.clear()
        draft.importId = null
        run()
    }

    /** "Try again" and "Save the rest": sends the games without an answer that no stop gave up. */
    fun saveRest() {
        if (draft.step == ImportStep.Stopped) run()
    }

    /** Sends again only the games the server put off. */
    fun retryPostponed() {
        if (draft.step != ImportStep.Done) return
        if (draft.results.values.removeAll { it.result == DEFERRED }) run()
    }

    /** Sends no further batch. The one on its way is waited for. */
    fun stop() {
        if (draft.step == ImportStep.Saving) draft.stopped.complete(Unit)
    }

    /** Ends a stopped import with what is in. */
    fun stopHere() {
        if (draft.step == ImportStep.Stopped) endAsStopped()
    }

    /** The player stopped the import: what was not sent is given up, and the result shows. */
    private fun endAsStopped() {
        draft.step = ImportStep.Done
        draft.giveUpTheRest()
        finishUnlessPutOff()
        publish()
    }

    /** "Leave the import" and "Import more". */
    fun leave() {
        finish()
        replaceDraft(draft.userId)
        publish()
    }

    /** The page with the result was left, so the games still put off are no longer waited for. */
    fun leftDone() {
        if (draft.step == ImportStep.Done) finish()
    }

    private fun run() {
        val current = draft
        val key = sessions.sessionKey()
        val number = ++runs
        current.step = ImportStep.Saving
        current.stop = null
        current.stopped = CompletableDeferred()
        publish()
        viewModelScope.launch { save(current) { number == runs && key == sessions.sessionKey() } }
    }

    private suspend fun save(
        current: Draft,
        isCurrent: () -> Boolean,
    ) {
        val info =
            try {
                remotes.library.imports()
            } catch (error: LibraryException) {
                if (isCurrent()) {
                    // Nothing was sent, so a run the player has stopped is over, whatever this answer was.
                    if (current.stopped.isCompleted) return endAsStopped()
                    stopAt(
                        when (error.problem) {
                            LibraryProblem.Network -> ImportStopReason.Connection
                            LibraryProblem.SessionEnded -> ImportStopReason.SignedOut
                            is LibraryProblem.NotFound -> ImportStopReason.Off
                            else -> ImportStopReason.Other
                        },
                    )
                }
                return
            }
        if (!isCurrent()) return
        if (current.stopped.isCompleted) return endAsStopped()
        if (!info.open) return stopAt(ImportStopReason.Off)
        closed = false
        useImport(info)
        val pending = current.unanswered()
        for (batch in pending.chunked(info.limits.rowsPerRequest.coerceIn(1, ROWS_PER_REQUEST))) {
            if (current.stopped.isCompleted) break
            current.sending = batch.map { it.igdbGameId.toInt() }
            val lostBefore = current.sending.filterTo(HashSet()) { it in current.uncertain }
            val request =
                ImportRequest(checkNotNull(current.importId), checkNotNull(current.startedAt), SOURCE, MODE, batch)
            val games = batch.map { it.igdbGameId }
            val onItsWay = library.importStarted(games)
            val end =
                saver.send(request, mayAttempt = { isCurrent() && !current.stopped.isCompleted }) { pause ->
                    withTimeoutOrNull(pause) { current.stopped.await() }
                }
            if (!isCurrent()) {
                library.noteImported(onItsWay)
                return settle(current, batch, end, lostBefore)
            }
            when (end) {
                is BatchEnd.Answered -> {
                    for (row in end.answer.results) {
                        current.results[row.igdbGameId.toInt()] = row
                        current.uncertain -= row.igdbGameId.toInt()
                    }
                    current.record = end.answer.record
                    library.noteImported(onItsWay, end.answer.results)
                }
                is BatchEnd.Stopped -> {
                    if (end.uncertain) current.uncertain += current.sending
                    library.noteImported(onItsWay, answerLost = end.uncertain)
                    if (!current.stopped.isCompleted) {
                        current.sending = emptyList()
                        return stopAt(end.reason, end.retryAfter)
                    }
                }
            }
            current.sending = emptyList()
            publish()
        }
        if (current.stopped.isCompleted) return endAsStopped()
        current.step = ImportStep.Done
        finishUnlessPutOff()
        publish()
    }

    /**
     * The run ended while [batch] was on its way, so the batch counts as uncertain. A refused token is the one answer
     * still worth hearing: the refusal is what ended the session, and it saved nothing. It says nothing about the
     * answers that were [lostBefore] this batch went.
     */
    private fun settle(
        current: Draft,
        batch: List<ImportRow>,
        end: BatchEnd,
        lostBefore: Set<Int>,
    ) {
        val refused = end is BatchEnd.Stopped && end.reason == ImportStopReason.SignedOut && !end.uncertain
        if (!refused || current !== draft) return
        for (row in batch) row.igdbGameId.toInt().let { if (it !in lostBefore) current.uncertain -= it }
        publish()
    }

    /**
     * Keeps the import's ID, so that sending a game again adds nothing twice, unless the server takes no more games
     * for it. The games left then go as a new import, which only adds what is missing.
     */
    private fun useImport(info: ImportsInfo) {
        val now = runCatching { Instant.parse(info.now) }.getOrNull()
        val started = draft.startedAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
        val old = now != null && started != null && now - started >= IMPORT_LIFETIME
        if (draft.importId != null && !old && !draft.spent) return
        finish()
        // Under another ID the server cannot say whether it was this import that added them.
        draft.lostEarlier += draft.uncertain
        draft.importId = Uuid.random().toString()
        draft.startedAt = info.now
        draft.record = null
        draft.counted = false
        draft.spent = false
    }

    private fun stopAt(
        reason: ImportStopReason,
        retryAfter: Duration? = null,
    ) {
        draft.step = ImportStep.Stopped
        draft.stop = reason
        draft.retryAt = retryAfter?.let { clock.now() + it }
        if (reason == ImportStopReason.NewImport) draft.spent = true
        if (reason == ImportStopReason.Off) closed = true
        publish()
        val userId = draft.userId
        if (reason == ImportStopReason.SignedOut &&
            userId != null
        ) {
            viewModelScope.launch { sessions.endSessionOf(userId) }
        }
    }

    /** A game put off may still be tried, and the count is sent once, so it waits for that. */
    private fun finishUnlessPutOff() {
        if (draft.results.values.none { it.result == DEFERRED }) finish()
    }

    /**
     * Counts an import once, with what the server says it changed, and with the games found in the library whose first
     * answer was lost.
     */
    private fun finish() {
        val record = draft.record ?: return
        val found = draft.foundAgain().filterNot { it in draft.foundCounted }
        val changed = record.added + record.moved + record.updated + found.size
        if (draft.counted || changed == 0) return
        draft.counted = true
        draft.foundCounted += found
        analytics.track(AnalyticsEvent.LibraryImport(SOURCE, changed))
    }

    // State

    /** Whether closing the page now would lose something the player can see, or cut off a run. */
    fun warnsBeforeClosing(): Boolean {
        if (draft.step == ImportStep.Saving) return true
        val gate = gate()
        return (gate == null || gate == ImportGate.Closed) && draft.step != ImportStep.Done && draft.picks.isNotEmpty()
    }

    /** Whether picks wait, hidden, for their player to sign in again. */
    fun keepsHiddenPicks(): Boolean = gate() == ImportGate.SignedOut && draft.step != ImportStep.Done

    private fun publish() {
        mutableState.value = snapshot()
    }

    private fun gate(): ImportGate? {
        val account = library.account.value
        return when {
            account == AuthState.Unknown -> ImportGate.Loading
            account !is AuthState.SignedIn ->
                if (draft.picks.isEmpty()) ImportGate.Guest else ImportGate.SignedOut
            closed -> ImportGate.Closed
            else -> null
        }
    }

    private fun snapshot(): ImportState {
        val gate = gate()
        // Closed imports hide nothing from the account that picked.
        val shown = gate == null || gate == ImportGate.Closed
        val rows = if (shown) rows() else emptyList()
        val picked = if (shown) draft.picks else emptyMap()
        val results = draft.results.values
        val foundAgain = draft.foundAgain().size
        val unchanged = results.count { it.result == "unchanged" } - foundAgain
        // A lost answer may still have saved a game, so it does not count as not imported.
        val notImported = draft.givenUp.count { it !in draft.uncertain }
        return ImportState(
            gate = gate,
            step = draft.step,
            platform = if (shown) draft.platform else null,
            popular = if (shown) popular[draft.platform] else null,
            popularFailed = popularFailed,
            popularOfAll = draft.platform in popularOfAll,
            picks = picked.values.toList(),
            standings =
                when {
                    !shown -> emptyMap()
                    draft.step == ImportStep.Review -> draft.review.standings
                    else -> standings.toMap()
                },
            status = if (shown) draft.status else null,
            rows = rows,
            checking = checking,
            held = draft.review.held,
            newGames = newGames(rows),
            overBy = overBy(rows),
            collectionAudience = draft.review.collectionAudience,
            wishlistAudience = draft.review.wishlistAudience,
            total = draft.rows.size - notImported,
            saved = draft.rows.count { it.igdbGameId.toInt() in draft.results },
            imported = results.count { it.changedLibrary },
            places = if (shown) places() else emptyList(),
            unchanged = unchanged,
            foundAgain = foundAgain,
            already = draft.owned + unchanged,
            failed =
                results.mapNotNull { row ->
                    if (row.result != DEFERRED && row.result != "rejected") return@mapNotNull null
                    val game = picked[row.igdbGameId.toInt()] ?: return@mapNotNull null
                    ImportFailedRow(game, if (row.result == DEFERRED) null else row.code ?: row.result)
                },
            unsure = draft.uncertain.mapNotNull { picked[it] },
            unsureCount = draft.uncertain.size,
            notImported = notImported,
            stop = draft.stop,
            retryAt = draft.retryAt,
        )
    }

    /**
     * The destinations of the games added or moved, as they were sent. An updated game keeps its status, so it has
     * none.
     */
    private fun places(): List<ImportPlace> {
        val sentTo = draft.rows.associate { it.igdbGameId to it.status }
        return draft.results.values
            .filter { it.result == "added" || it.result == "moved" }
            .mapNotNull { sentTo[it.igdbGameId] }
            .groupingBy { it }
            .eachCount()
            .map { (status, games) -> ImportPlace(status, games) }
    }

    /** What one review read about the account: where the picks stand, its games, its room, and who sees them. */
    private class Review(
        val standings: Map<Int, GameStanding> = emptyMap(),
        summary: LibrarySummary? = null,
        audiences: Pair<ImportAudience, ImportAudience>? = null,
    ) {
        val held = summary?.let { it.collectionTotal + it.wishlistCount } ?: 0
        val cap = summary?.caps?.games
        val collectionAudience = audiences?.first ?: ImportAudience.Unknown
        val wishlistAudience = audiences?.second ?: ImportAudience.Unknown
    }

    private class Draft(
        val userId: String?,
    ) {
        var step = ImportStep.Platform
        var platform: ImportPlatform? = null
        val picks = LinkedHashMap<Int, GameCardModel>()
        var status: LibraryStatus? = null

        /** What the last review read, or nothing while one is reading. */
        var review = Review()

        /** The games of the review with their own status, or null for one left out. */
        val changes = HashMap<Int, LibraryStatus?>()

        /** The games of the last press of Import, and how many the review left out as already owned. */
        var rows = emptyList<ImportRow>()
        var owned = 0
        var importId: String? = null
        var startedAt: String? = null

        /** Whether the server takes no more games for [importId]. */
        var spent = false
        var record: ImportRecord? = null
        var counted = false
        val results = LinkedHashMap<Int, ImportRowResult>()
        val uncertain = LinkedHashSet<Int>()

        /** The games whose answer was lost under an import ID that was replaced, and those of them already counted. */
        val lostEarlier = HashSet<Int>()
        val foundCounted = HashSet<Int>()

        /** The games a stop gave up, which no later press sends. */
        val givenUp = HashSet<Int>()

        /** The games of the batch that is on its way. */
        var sending = emptyList<Int>()

        /** Completes when the player stops the run. */
        var stopped = CompletableDeferred<Unit>()
        var stop: ImportStopReason? = null
        var retryAt: Instant? = null

        /** Games of [lostEarlier] that the server has since found in the library. */
        fun foundAgain(): List<Int> =
            lostEarlier.filter { results[it]?.let { row -> row.result == "unchanged" && row.status != null } == true }

        fun unanswered(): List<ImportRow> =
            rows.filter { it.igdbGameId.toInt().let { id -> id !in results && id !in givenUp } }

        fun giveUpTheRest() {
            givenUp += unanswered().map { it.igdbGameId.toInt() }
        }
    }

    private companion object {
        const val SOURCE = "picks"
        const val MODE = "fill"
        const val DEFERRED = "deferred"
        const val ROWS_PER_REQUEST = 100
        const val STANDINGS_PER_REQUEST = 100
        const val POPULAR_SHOWN = 24
        val IMPORT_LIFETIME = 24.hours
    }
}

/** Whether the import added, moved or updated the game. */
private val ImportRowResult.changedLibrary: Boolean
    get() = result == "added" || result == "moved" || result == "updated"
