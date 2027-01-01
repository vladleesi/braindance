// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.analytics.Analytics
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.SessionEndListener
import dev.vladleesi.braindanceapp.data.library.FlushResult
import dev.vladleesi.braindanceapp.data.library.GameLog
import dev.vladleesi.braindanceapp.data.library.GameRecord
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryEntryChange
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryGameFacts
import dev.vladleesi.braindanceapp.data.library.LibraryMemory
import dev.vladleesi.braindanceapp.data.library.LibraryNotice
import dev.vladleesi.braindanceapp.data.library.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.library.LibraryOutbox
import dev.vladleesi.braindanceapp.data.library.LibraryPage
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure
import dev.vladleesi.braindanceapp.data.library.LibraryRemote
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LibrarySummary
import dev.vladleesi.braindanceapp.data.library.ListGameKey
import dev.vladleesi.braindanceapp.data.library.ListGamesResult
import dev.vladleesi.braindanceapp.data.library.ListRequest
import dev.vladleesi.braindanceapp.data.library.ListSummary
import dev.vladleesi.braindanceapp.data.library.LogProblem
import dev.vladleesi.braindanceapp.data.library.LogRead
import dev.vladleesi.braindanceapp.data.library.LogSave
import dev.vladleesi.braindanceapp.data.library.LostChanges
import dev.vladleesi.braindanceapp.data.library.OfflineLibrary
import dev.vladleesi.braindanceapp.data.library.ShelfEntry
import dev.vladleesi.braindanceapp.data.library.ShelfRequest
import dev.vladleesi.braindanceapp.logger.BLogger
import dev.vladleesi.braindanceapp.persistence.BraindanceDatabase
import dev.vladleesi.braindanceapp.persistence.DatabaseFiles
import dev.vladleesi.braindanceapp.persistence.SessionSource
import dev.vladleesi.braindanceapp.persistence.open
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.uuid.Uuid

/**
 * The library on this device: Room is the source of truth, and what the player did is stored first and sent to the
 * server later. It implements the same [LibraryRepository] as the web's in-memory one, so the view models are shared.
 *
 * **Threading.** Every write to the database and every change of adoption runs one after another in a single actor, so
 * a wipe that a sign-in follows is always done before the adoption. Changes made through this API return at once: they
 * update [memory] and post a [notice] right away, and the actor stores them. Reads wait for the actor to reach them
 * (so they see the writes before them), then run on the database's query context. Nothing touches the database on the
 * caller's thread.
 *
 * **Ownership.** The database belongs to one account. At adoption a file that belongs to another account is deleted
 * before anything is read. When a session ends, [sessionEnded] empties the memory and cancels the sync at once, and the
 * actor then deletes the files. Reads that were running for the old account answer [LibraryRead.Dropped].
 */
@Suppress("TooManyFunctions", "LargeClass", "LongParameterList")
internal class OfflineLibraryRepository(
    /** Resolved when the database is first needed, never when the repository is built. */
    private val files: Lazy<DatabaseFiles>,
    /** Resolved when the first request is made. */
    private val remote: Lazy<LibraryRemote>,
    private val sessions: SessionSource,
    parentScope: CoroutineScope,
    /** The platform's word on the network, resolved and collected only while the app is in the foreground. */
    private val network: Lazy<NetworkSignal> = lazyOf(NetworkSignal { emptyFlow() }),
    private val clock: Clock = Clock.System,
    private val random: Random = Random.Default,
    /** Where queries run. */
    private val queryContext: CoroutineContext = Dispatchers.IO,
    private val limits: RunLimits = RunLimits(),
    /** Told about every finished run before the people waiting for it are released. Tests read what a run did. */
    private val runObserver: (RunKind, RunReport) -> Unit = { _, _ -> },
    /** Told what the server confirmed, by the sync. */
    private val analytics: Analytics,
) : OfflineLibrary,
    SessionEndListener,
    LibraryOutbox,
    LibrarySync,
    LibraryGameHints {
    /** The repository's own jobs, children of [parentScope], so that [close] ends them all. */
    private val job = SupervisorJob(parentScope.coroutineContext[Job])
    private val scope = CoroutineScope(parentScope.coroutineContext + job)

    // The pieces of one adopted account. They exist from adoption until the wipe.
    private class Handles(
        val epoch: Int,
        val user: String,
        val database: BraindanceDatabase,
        val store: LibraryStore,
        val reads: LibraryReads,
        val engine: SyncEngine,
    )

    private sealed interface Readiness {
        /** Nobody is adopted. */
        data object Idle : Readiness

        /** The first sync is running: reads wait for it. */
        data object Loading : Readiness

        data object Ready : Readiness

        data class Failed(
            val failure: LibraryReadFailure,
        ) : Readiness
    }

    private sealed interface Command {
        class Adopt(
            val user: String,
            val epoch: Int,
        ) : Command

        class Wipe(
            val forget: Boolean,
            val fallbackCount: Int,
            val run: Job?,
        ) : Command

        class Write(
            val epoch: Int,
            val touched: Long?,
            val block: suspend (LibraryStore) -> WriteResult,
        ) : Command

        class Barrier(
            val done: CompletableDeferred<Unit>,
        ) : Command

        class AfterRun(
            val epoch: Int,
            val kind: RunKind,
            val report: RunReport,
            val done: CompletableDeferred<Unit>,
        ) : Command

        class Summary(
            val epoch: Int,
        ) : Command

        class Hint(
            val epoch: Int,
            val gameId: Long,
            val facts: LibraryGameFacts,
        ) : Command

        class Restore(
            val epoch: Int,
            val gameId: Long,
            val status: String,
            val restoreFields: Boolean,
        ) : Command
    }

    private sealed interface UndoPlan {
        /** Puts a game on the shelf of [status], or takes it off when that is null. */
        class Entry(
            val gameId: Long,
            val status: LibraryStatus?,
            /** Takes back a removal. */
            val ofRemoval: Boolean = false,
            /** Brings back the fields the removal dropped. */
            val restoreFields: Boolean = false,
        ) : UndoPlan

        class Member(
            val listId: String,
            val gameId: Long,
        ) : UndoPlan
    }

    private val epoch = MutableStateFlow(0)
    private val handles = MutableStateFlow<Handles?>(null)
    private val readiness = MutableStateFlow<Readiness>(Readiness.Idle)
    private val requestedUser = MutableStateFlow<String?>(null)
    private val commands = Channel<Command>(Channel.UNLIMITED)
    private val mutableMemory = MutableStateFlow(LibraryMemory.Empty)
    private val mutableNotice = MutableStateFlow<LibraryNotice?>(null)
    private val undoPlan = MutableStateFlow<Pair<Int, UndoPlan?>>(0 to null)
    private val noticeIds = MutableStateFlow(0)

    /** The notice of the last change a run found dropped, or 0. */
    private val refusalNoticeId = MutableStateFlow(0)

    /**
     * Set by the session's first sign-out: the id of the last refusal whose notice was gone by then, or 0. Every
     * flush says of any other refusal, also after its notice has closed.
     */
    private val refusalReadBeforeSignOut = MutableStateFlow<Int?>(null)
    private val committedPending = MutableStateFlow(0)
    private val unreadable = MutableStateFlow(false)

    /** Writes queued and then skipped because their session ended first. The wipe that follows reads and resets it. */
    private var skippedWrites = 0

    /** The facts of the last games the player looked at, owned by the actor, for the game that is added later. */
    private val hints = LinkedHashMap<Long, LibraryGameFacts>()
    private val uncommittedWrites = MutableStateFlow(0)
    private val mutablePending = MutableStateFlow(0)
    private val mutableLost = MutableStateFlow(LostChanges.None)
    private val forgetOnEnd = MutableStateFlow(false)

    /**
     * Whether the app is in the foreground, which starts false: the signal is neither resolved nor collected when the
     * app starts, and not before its first screen. The controller has its own flag, true from the start, because the
     * triggers need it that way.
     */
    private val visible = MutableStateFlow(false)
    private var summaryJob: Job? = null

    /** What each removal left behind, kept in the actor so that undoing it can restore the game. */
    private val removedEntries = HashMap<Long, RemovedEntry>()

    private val controller =
        SyncController(
            scope = scope,
            clock = clock,
            random = random,
            execute = { kind ->
                handles.value?.takeIf { it.epoch == epoch.value }?.let { it.engine.run(kind, it.epoch) }
            },
            onReport = ::afterRun,
            pendingCount = { mutablePending.value },
            epoch = { epoch.value },
        )

    override val account: StateFlow<AuthState> get() = sessions.state
    override val memory: StateFlow<LibraryMemory> = mutableMemory.asStateFlow()
    override val notice: StateFlow<LibraryNotice?> = mutableNotice.asStateFlow()
    override val pending: StateFlow<Int> = mutablePending.asStateFlow()
    override val lost: StateFlow<LostChanges> = mutableLost.asStateFlow()
    override val accountUnreadable: StateFlow<Boolean> get() = unreadable.asStateFlow()
    override val summaryTellsOfChanges get() = false

    /**
     * The sync's status with the count of what waits now. The controller counts when a run fails, which a change made
     * or a run that sent some of it since would leave wrong.
     */
    override val status: StateFlow<SyncStatus> =
        combine(controller.status, mutablePending) { sync, waiting ->
            when (sync) {
                is SyncStatus.Offline -> sync.copy(pending = waiting)
                is SyncStatus.Failed -> sync.copy(pending = waiting)
                else -> sync
            }
        }.stateIn(scope, SharingStarted.Eagerly, controller.status.value)

    init {
        scope.launch { actor() }
        controller.start()
        // One coroutine does everything that touches the session at start-up, so that building the repository resolves
        // nothing. On mobile nothing else reads the stored session, so this does, and then follows the account.
        launchGuarded("watch the network") { watchNetwork() }
        launchGuarded("follow the account") {
            restoreSession()
            sessions.state.collect { state ->
                when (state) {
                    is AuthState.SignedIn -> requestAdopt(state.userId)
                    AuthState.SignedOut -> leftoverFiles()
                    AuthState.Unknown -> Unit
                }
            }
        }
    }

    /**
     * Tells the controller about the network while the app is in the foreground, and stops the platform's monitor in
     * the background. Each return to the foreground collects again, so the current state is delivered again, which is
     * what lets a failure that happened while the app was away be retried at once. A signal that cannot be built or
     * collected is logged by its class and sync goes on as if there were none: it only ever speeds a retry up.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun watchNetwork() {
        visible
            .flatMapLatest { shown ->
                if (shown) {
                    flow { emitAll(network.value.states()) }
                        .distinctUntilChanged()
                        .catch { error ->
                            if (error is CancellationException) throw error
                            BLogger.warning(message = "The network could not be watched: ${error::class.simpleName}")
                        }
                } else {
                    emptyFlow()
                }
            }.collect(controller::networkChanged)
    }

    /**
     * Starts [block] on the repository's scope, which has no handler of its own: a failure in it, such as the graph
     * that holds the session manager being closed, is logged by its class and ends only that job.
     */
    private fun launchGuarded(
        what: String,
        block: suspend () -> Unit,
    ) {
        scope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (
                @Suppress("TooGenericExceptionCaught") error: Exception,
            ) {
                BLogger.warning(message = "The library could not $what: ${error::class.simpleName}")
            }
        }
    }

    /** Reads the stored session. A failure is logged by its class only, and the state stays unknown until it works. */
    private suspend fun restoreSession() {
        try {
            sessions.restore()
            unreadable.value = false
        } catch (error: CancellationException) {
            throw error
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            unreadable.value = true
            BLogger.warning(message = "The stored session could not be read: ${error::class.simpleName}")
        }
    }

    override fun retryAccount() {
        launchGuarded("read the stored session again") { restoreSession() }
    }

    /** Whether [close] ran: the repository's jobs are cancelled and its database is closed. */
    internal val closed: Boolean get() = !job.isActive

    /** Stops everything and closes the database without deleting it, as when the process ends. */
    fun close() {
        job.cancel()
        commands.close()
        closeHandles()
    }

    // Session

    override fun sessionEnded() {
        val ended = epoch.updateAndGet { it + 1 }
        // The database goes with the session: no page read before it may show a date of it to the next one.
        mutableMemory.update {
            LibraryMemory.Empty.copy(
                revision = it.revision,
                datesCurrentFrom = it.datesCurrentFrom.afterReplacedDatabase(),
            )
        }
        mutableNotice.value = null
        refusalReadBeforeSignOut.value = null
        undoPlan.value = ended to null
        readiness.value = Readiness.Idle
        requestedUser.value = null
        summaryJob?.cancel()
        val run = controller.cancelRun()
        controller.reset()
        val forget = forgetOnEnd.getAndUpdate { false }
        val count = mutablePending.value
        committedPending.value = 0
        uncommittedWrites.value = 0
        mutablePending.value = 0
        commands.trySend(Command.Wipe(forget, count, run))
    }

    /** A signed-in account becomes the owner of the database. Asked once per account until the session ends. */
    private fun requestAdopt(user: String) {
        if (requestedUser.compareAndSet(null, user)) {
            commands.trySend(Command.Adopt(user, epoch.value))
        }
    }

    /** A start-up with nobody signed in but a database left behind: its changes are counted as lost and deleted. */
    private fun leftoverFiles() {
        if (handles.value == null && requestedUser.value == null) {
            commands.trySend(Command.Wipe(forget = false, fallbackCount = 0, run = null))
        }
    }

    private fun signedInUser(): String? = (sessions.state.value as? AuthState.SignedIn)?.userId

    // The actor

    private suspend fun actor() {
        for (command in commands) {
            try {
                handle(command)
            } catch (error: CancellationException) {
                throw error
            } catch (
                @Suppress("TooGenericExceptionCaught") error: Exception,
            ) {
                // Only the class: a message can carry a title or a name.
                BLogger.warning(message = "A library command failed: ${error::class.simpleName}")
                failed(command)
            }
        }
    }

    private suspend fun handle(command: Command) {
        when (command) {
            is Command.Adopt -> adopt(command)
            is Command.Wipe -> wipe(command)
            is Command.Write -> write(command)
            is Command.Barrier -> command.done.complete(Unit)
            is Command.AfterRun -> afterRunStep(command)
            is Command.Summary -> if (command.epoch == epoch.value) refreshSummaryInMemory()
            is Command.Hint -> hint(command)
            is Command.Restore -> restore(command)
        }
    }

    /** A command that threw: whatever waits for it is released, and a change the player made is taken back. */
    private suspend fun failed(command: Command) {
        when (command) {
            is Command.Write -> {
                uncommittedWrites.update { (it - 1).coerceAtLeast(0) }
                publishPending()
                if (command.epoch == epoch.value) takeBack(command.touched)
            }
            is Command.Restore -> {
                uncommittedWrites.update { (it - 1).coerceAtLeast(0) }
                publishPending()
                if (command.epoch == epoch.value) takeBack(command.gameId)
            }
            is Command.Barrier -> command.done.complete(Unit)
            is Command.AfterRun -> command.done.complete(Unit)
            is Command.Adopt ->
                if (command.epoch == epoch.value) {
                    readiness.value = Readiness.Failed(LibraryReadFailure.Unreadable)
                    // The next read, or the app coming back to the front, asks to adopt again.
                    requestedUser.compareAndSet(command.user, null)
                }
            else -> Unit
        }
    }

    /**
     * A write that could not be stored: the game goes back to what the database holds, and so do the counts the
     * optimistic change moved, and the player is told. The database failing is why we are here, so neither read may
     * end the actor.
     */
    private suspend fun takeBack(gameId: Long?) {
        try {
            reloadGame(gameId)
            refreshSummaryInMemory()
        } catch (error: CancellationException) {
            throw error
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            BLogger.warning(message = "A library write could not be taken back: ${error::class.simpleName}")
        }
        post(LibraryNoticeContent.Failed(LibraryFailure.Other), null)
    }

    private suspend fun adopt(command: Command.Adopt) {
        if (command.epoch != epoch.value) return
        handles.value?.takeIf { it.user == command.user }?.let { return }
        closeHandles()
        var opened = open(command.user, command.epoch)
        if (opened is Opened.Delete) {
            // A file that is corrupt, or that belongs to another account, is not worth keeping. Another account's was
            // counted when its session ended. A corrupt file has no readable owner, so it is taken to be the signed-in
            // account's own and its loss is told, though after a failed delete it may be a leftover of another
            // account's: the notice then says more than was lost. What was pending in it is gone and nobody can say
            // how much.
            if (opened.corrupt) mutableLost.update { it + LostChanges(unreadable = true) }
            files.value.deleteAll()
            opened = open(command.user, command.epoch, fresh = true)
        }
        if (opened is Opened.Later) {
            // Anything else may pass, such as a full disk or a device that is not unlocked yet. The files and the
            // changes in them stay, and the next read or the app coming to the front tries again.
            if (command.epoch == epoch.value) {
                readiness.value = Readiness.Failed(LibraryReadFailure.Unreadable)
                requestedUser.compareAndSet(command.user, null)
            }
            return
        }
        val ready = (opened as Opened.Ready).handles
        if (command.epoch != epoch.value) {
            ready.database.close()
            return
        }
        this.handles.value = ready
        committedPending.value = ready.store.pendingCount()
        publishPending()
        val sync = checkNotNull(ready.store.syncState())
        val summary = ready.reads.summary()
        // A database that was opened, replaced after corruption or for another account, or opened again after a
        // refused write holds dates no page read before it can vouch for.
        mutableMemory.update {
            LibraryMemory(command.user, summary, emptyMap(), it.revision, it.datesCurrentFrom.afterReplacedDatabase())
        }
        readiness.value = if (sync.firstSyncDone) Readiness.Ready else Readiness.Loading
        controller.adopted(sync.retryAt?.let(Instant::fromEpochMilliseconds))
    }

    private sealed interface Opened {
        data class Ready(
            val handles: Handles,
        ) : Opened

        /**
         * The file is another account's or is [corrupt]: delete it and start again. A corrupt file has no readable
         * owner, so it is taken to be the signed-in account's own and its changes as lost. It may be another account's
         * file left after a failed delete, and then the notice of a loss says more than was lost.
         */
        data class Delete(
            val corrupt: Boolean,
        ) : Opened

        /** The file could not be opened now for a reason that may pass: keep it. */
        data object Later : Opened
    }

    /** Opens the database for [user], and says whether it must be deleted first or only tried again later. */
    private suspend fun open(
        user: String,
        epochNow: Int,
        fresh: Boolean = false,
    ): Opened {
        val database = files.value.open(queryContext)
        try {
            val store = LibraryStore(database, clock, random)
            val owner = store.syncState()?.ownerUserId
            if (owner != user) {
                if (owner != null && !fresh) {
                    database.close()
                    return Opened.Delete(corrupt = false)
                }
                store.initialize(user)
            }
            val reads = LibraryReads(database)
            val engine =
                SyncEngine(
                    store,
                    reads,
                    remote.value,
                    clock,
                    { epoch.value },
                    { sessions.endSessionOf(user) },
                    limits,
                    onCancelled = ::afterCancelledRun,
                    analytics = analytics,
                )
            return Opened.Ready(Handles(epochNow, user, database, store, reads, engine))
        } catch (error: CancellationException) {
            database.close()
            throw error
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            database.close()
            if (fresh) throw error
            // Only the class and the SQLite code are logged: a message can carry what was being stored.
            val code = sqliteCode(error)
            BLogger.warning(message = "The library database could not be opened: ${error::class.simpleName} $code")
            return if (isCorruption(error)) Opened.Delete(corrupt = true) else Opened.Later
        }
    }

    private fun closeHandles() {
        handles.value?.database?.close()
        handles.value = null
    }

    /**
     * Ends a session's data: counts what was pending, deletes the files, and tells the player what was lost. The notice
     * is posted even when a file could not be deleted: the changes are lost to this session either way, and the file is
     * counted again by the next start with nobody signed in.
     */
    private suspend fun wipe(command: Command.Wipe) {
        // The cancelled run finishes the commit it is in, and nothing starts after it.
        command.run?.join()
        val known = handles.value
        val lost = if (command.forget) LostChanges.None else lostBy(command, known)
        skippedWrites = 0
        hints.clear()
        closeHandles()
        try {
            files.value.deleteAll()
        } finally {
            removedEntries.clear()
            mutableMemory.update { it.copy(datesCurrentFrom = it.datesCurrentFrom.afterReplacedDatabase()) }
            if (lost.any) mutableLost.update { it + lost }
        }
    }

    /**
     * What the player lost when the session ended with [known] open or not. The database's count and the writes that
     * were queued but skipped because the session ended first are counted. When the database cannot be counted, an open
     * one falls back to the count the player last saw, and one that was never opened says so: nothing can tell whether
     * anything was pending, and a number would understate it.
     */
    private suspend fun lostBy(
        command: Command.Wipe,
        known: Handles?,
    ): LostChanges {
        val counted = countPending(known)
        return when {
            counted != null -> LostChanges(count = counted + skippedWrites)
            known != null -> LostChanges(count = command.fallbackCount + skippedWrites)
            else -> LostChanges(count = skippedWrites, uncounted = true)
        }
    }

    /** The changes in the database, whether this process has it open or only the file exists. */
    private suspend fun countPending(known: Handles?): Int? =
        try {
            when {
                known != null -> known.store.pendingCount()
                files.value.exists() -> {
                    val database = files.value.open(queryContext)
                    try {
                        LibraryStore(database, clock, random).pendingCount()
                    } finally {
                        database.close()
                    }
                }
                else -> 0
            }
        } catch (error: CancellationException) {
            throw error
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            BLogger.warning(message = "The pending library changes could not be counted: ${error::class.simpleName}")
            null
        }

    /**
     * The database a write made in [writeEpoch] may use. Without one the write is skipped, if its session ended, or
     * refused, and null says so: a write and an undone removal share this, so that neither can be dropped in silence.
     */
    private fun handlesForWrite(writeEpoch: Int): Handles? {
        val current = handles.value?.takeIf { it.epoch == writeEpoch && writeEpoch == epoch.value }
        if (current == null) {
            skipWrite(writeEpoch)
            if (writeEpoch == epoch.value) refuseWrite()
        }
        return current
    }

    private suspend fun write(command: Command.Write) {
        val current = handlesForWrite(command.epoch) ?: return
        val result = command.block(current.store)
        committedPending.value = current.store.pendingCount()
        uncommittedWrites.update { (it - 1).coerceAtLeast(0) }
        publishPending()
        when (result) {
            is WriteResult.Done -> {
                stampDates(current, result.changed)
                reloadGame(command.touched)
                scheduleSummary()
                controller.afterWrite()
            }
            is WriteResult.Refused -> {
                reloadGame(command.touched)
                refreshSummaryInMemory()
                post(LibraryNoticeContent.Failed(result.failure), null)
            }
        }
    }

    private suspend fun restore(command: Command.Restore) {
        val current = handlesForWrite(command.epoch) ?: return
        val removed = removedEntries.remove(command.gameId)
        // Only Undo of a removal comes here.
        val result =
            if (removed == null) {
                current.store.setStatus(
                    command.gameId,
                    command.status,
                    null,
                    hints[command.gameId],
                    undoOfRemoval = true,
                )
            } else {
                current.store.takeBackRemoval(
                    command.gameId,
                    command.status,
                    removed,
                    command.restoreFields,
                    hints[command.gameId],
                )
            }
        committedPending.value = current.store.pendingCount()
        uncommittedWrites.update { (it - 1).coerceAtLeast(0) }
        publishPending()
        if (result is WriteResult.Done) stampDates(current, result.changed)
        reloadGame(command.gameId)
        scheduleSummary()
        if (result is WriteResult.Refused) post(LibraryNoticeContent.Failed(result.failure), null)
        controller.afterWrite()
    }

    /**
     * A write whose session ended before it was stored. It is counted as lost with what the database holds, by the
     * wipe that follows it in the queue.
     */
    private fun skipWrite(writeEpoch: Int) {
        if (writeEpoch != epoch.value) skippedWrites += 1
        uncommittedWrites.update { (it - 1).coerceAtLeast(0) }
        publishPending()
    }

    /**
     * A write that reached the actor in its own session with no database open: the account's adoption failed, such as
     * on a full disk, or never began. Nothing can be stored, so the write is refused where the player sees it, as one
     * the database could not take, and the account is asked to be adopted again. It is never dropped without a word,
     * and not counted as lost at the next sign-out, because nothing of it was kept. What
     * [LibraryRepository.createList] returns for it is an id no list has: the notice is the answer.
     */
    private fun refuseWrite() {
        if (readiness.value != Readiness.Idle) readiness.value = Readiness.Failed(LibraryReadFailure.Unreadable)
        post(LibraryNoticeContent.Failed(LibraryFailure.Other), null)
        signedInUser()?.let { user ->
            requestedUser.compareAndSet(user, null)
            requestAdopt(user)
        }
    }

    /**
     * A game page's facts. They are kept in the database only for a game the account holds. For any other game they
     * wait in a small memory of the games looked at last, until the player adds one of them.
     */
    private suspend fun hint(command: Command.Hint) {
        val current = handles.value?.takeIf { it.epoch == command.epoch && command.epoch == epoch.value } ?: return
        if (!current.store.rememberFacts(command.gameId, command.facts)) {
            hints.remove(command.gameId)
            hints[command.gameId] = command.facts
            while (hints.size > HINT_LIMIT) hints.remove(hints.keys.first())
        }
    }

    private fun publishPending() {
        mutablePending.update { committedPending.value + uncommittedWrites.value }
    }

    // After a run

    private suspend fun afterRun(
        kind: RunKind,
        report: RunReport,
    ) {
        runObserver(kind, report)
        val done = CompletableDeferred<Unit>()
        // The epoch the run started under, not the one now: a report from before an account switch is for nobody.
        if (commands.trySend(Command.AfterRun(report.epoch, kind, report, done)).isSuccess) done.await()
    }

    /**
     * A run that a flush took over, or whose session ended, committed some steps before it stopped. Its report is lost
     * with the cancellation, so what it holds is handed to the actor here, ahead of whatever the flush does next. The
     * actor drops it when its account is no longer the current one. Nothing waits for it: the run is being cancelled.
     */
    private fun afterCancelledRun(report: RunReport) {
        commands.trySend(Command.AfterRun(report.epoch, RunKind.Flush, report, CompletableDeferred()))
    }

    private suspend fun afterRunStep(command: Command.AfterRun) {
        try {
            val current = handles.value?.takeIf { it.epoch == command.epoch && command.epoch == epoch.value } ?: return
            val report = command.report
            // First, with no wait before it: nothing may show as pending no more before the refusal does, and a
            // report that waits can outlive its account.
            report.rejection?.let(::postRefusal)
            if (report.listGone) postRefusal(LibraryFailure.ListGone)
            committedPending.value = current.store.pendingCount()
            publishPending()
            val sync = current.store.syncState()
            val failure = report.outcome as? RunOutcome.Failed
            val retryAt = failure?.retryAfter?.let { (clock.now() + it).toEpochMilliseconds() }
            current.store.noteRun(controller.failureCount(), retryAt)
            // Before the games are read again, and whether or not the server's state changed: a date can move alone.
            stampDates(current, report.changedDates)
            if (report.serverChanged) {
                mutableMemory.update { it.copy(revision = it.revision + 1) }
                refreshKnownGames(current, report.touchedGames)
            }
            refreshSummaryInMemory()
            updateReadiness(sync?.firstSyncDone == true, report.outcome)
        } finally {
            command.done.complete(Unit)
        }
    }

    private fun updateReadiness(
        firstSyncDone: Boolean,
        outcome: RunOutcome,
    ) {
        if (readiness.value == Readiness.Idle) return
        readiness.value =
            when {
                firstSyncDone -> Readiness.Ready
                outcome is RunOutcome.Failed -> Readiness.Failed(outcome.toReadFailure())
                outcome == RunOutcome.TimedOut -> Readiness.Failed(LibraryReadFailure.Network)
                outcome == RunOutcome.SessionEnded -> Readiness.Idle
                else -> Readiness.Loading
            }
    }

    private fun RunOutcome.Failed.toReadFailure(): LibraryReadFailure =
        when {
            unreadable -> LibraryReadFailure.Unreadable
            failure == LibraryFailure.Network -> LibraryReadFailure.Network
            failure == LibraryFailure.TooManyRequests -> LibraryReadFailure.TooManyRequests
            failure == LibraryFailure.Unavailable -> LibraryReadFailure.Unavailable
            else -> LibraryReadFailure.Unreadable
        }

    // Memory

    private suspend fun refreshSummaryInMemory() {
        val current = handles.value?.takeIf { it.epoch == epoch.value } ?: return
        val summary = current.reads.summary()
        if (epoch.value == current.epoch) {
            mutableMemory.update { if (it.userId == current.user) it.copy(summary = summary) else it }
        }
    }

    private fun scheduleSummary() {
        if (summaryJob?.isActive == true) return
        val started = epoch.value
        summaryJob =
            scope.launch {
                delay(SUMMARY_DEBOUNCE)
                commands.trySend(Command.Summary(started))
            }
    }

    /**
     * Makes the pages read before a stored write or a sync step stop showing the dates it moved. The memory of an
     * account that is no longer the current one is left alone.
     */
    private fun stampDates(
        current: Handles,
        changed: ChangedDates,
    ) {
        val nothingToStampForThisAccount = changed.isEmpty || epoch.value != current.epoch
        if (nothingToStampForThisAccount) return
        mutableMemory.update { memory ->
            if (memory.userId == current.user) {
                memory.copy(datesCurrentFrom = memory.datesCurrentFrom.stamped(changed.entries, changed.items))
            } else {
                memory
            }
        }
    }

    private suspend fun reloadGame(gameId: Long?) {
        val current = handles.value?.takeIf { it.epoch == epoch.value } ?: return
        if (gameId == null) {
            refreshKnownGames(current, null)
            return
        }
        val record = current.reads.record(gameId)
        if (epoch.value == current.epoch) {
            mutableMemory.update {
                if (it.userId == current.user) {
                    it.copy(games = it.games + (gameId to record))
                } else {
                    it
                }
            }
        }
    }

    /** Reads again the games this process knows, or only [only] of them: what the server changed may include them. */
    private suspend fun refreshKnownGames(
        current: Handles,
        only: Set<Long>?,
    ) {
        val known = mutableMemory.value.games.keys
        val ids = if (only == null || known.size <= KNOWN_REFRESH_LIMIT) known.toList() else known.filter { it in only }
        val records = ids.associateWith { current.reads.record(it) }
        if (epoch.value == current.epoch) {
            mutableMemory.update { if (it.userId == current.user) it.copy(games = it.games + records) else it }
        }
    }

    // Reads

    private suspend fun barrier() {
        val done = CompletableDeferred<Unit>()
        if (commands.trySend(Command.Barrier(done)).isSuccess) done.await()
    }

    private sealed interface Ready {
        data class Ok(
            val handles: Handles,
        ) : Ready

        data class Refused(
            val failure: LibraryReadFailure,
        ) : Ready

        data object Gone : Ready
    }

    /** Waits until the adopted account's first sync is done. A failed first sync is tried again, once per read. */
    private suspend fun awaitReady(started: Int): Ready {
        val user = signedInUser() ?: return Ready.Refused(LibraryReadFailure.SignedOut)
        requestAdopt(user)
        barrier()
        if (epoch.value != started) return Ready.Gone
        var state = readiness.first { it !is Readiness.Loading }
        if (state is Readiness.Failed && retryAllowed()) {
            controller.request(RunKind.User)
            if (epoch.value != started) return Ready.Gone
            state = readiness.first { it !is Readiness.Loading }
        }
        if (epoch.value != started) return Ready.Gone
        return when (state) {
            Readiness.Idle -> Ready.Gone
            Readiness.Loading -> Ready.Gone
            Readiness.Ready -> handles.value?.takeIf { it.epoch == started }?.let(Ready::Ok) ?: Ready.Gone
            is Readiness.Failed -> Ready.Refused(state.failure)
        }
    }

    private fun retryAllowed(): Boolean = controller.retryAfterRemaining() == null

    /**
     * Runs [block] on the account's reads once it is ready, with the count of date changes at that moment, for a page
     * to stamp its rows with. It is taken after every write queued before the read has been stored and stamped, and
     * just before the query, so a row never shows a date that a change before the query has moved.
     */
    private suspend fun <T> read(block: suspend (LibraryReads, Long) -> T): LibraryRead<T> {
        val started = epoch.value
        return when (val ready = awaitReady(started)) {
            Ready.Gone -> LibraryRead.Dropped
            is Ready.Refused -> LibraryRead.Failed(ready.failure)
            is Ready.Ok ->
                try {
                    val value = block(ready.handles.reads, mutableMemory.value.datesCurrentFrom.sequence)
                    if (epoch.value == started) LibraryRead.Value(value) else LibraryRead.Dropped
                } catch (error: CancellationException) {
                    throw error
                } catch (
                    @Suppress("TooGenericExceptionCaught") error: Exception,
                ) {
                    if (epoch.value != started) {
                        LibraryRead.Dropped
                    } else {
                        BLogger.warning(message = "A library read failed: ${error::class.simpleName}")
                        LibraryRead.Failed(LibraryReadFailure.Unreadable)
                    }
                }
        }
    }

    override suspend fun refreshSummary(maxAge: Duration?): LibraryRead<Unit> {
        val started = epoch.value
        val ready = awaitReady(started)
        if (ready is Ready.Gone) return LibraryRead.Dropped
        if (ready is Ready.Refused) return LibraryRead.Failed(ready.failure)
        val current = (ready as Ready.Ok).handles
        val lastPull =
            current.store
                .syncState()
                ?.lastPullAt
                ?.let(Instant::fromEpochMilliseconds)
        val age = lastPull?.let { clock.now() - it }
        val fresh =
            age != null && age < (maxAge ?: SUMMARY_MAX_AGE) && mutableMemory.value.summary != null
        if (fresh) return LibraryRead.Value(Unit)
        if (maxAge == null && age != null && age < SUMMARY_MAX_AGE) return LibraryRead.Value(Unit)
        if (controller.backoffActive()) return LibraryRead.Value(Unit)
        val report = controller.request(RunKind.Auto)
        if (epoch.value != started) return LibraryRead.Dropped
        return when (val outcome = report?.outcome) {
            is RunOutcome.Failed -> LibraryRead.Failed(outcome.toReadFailure())
            RunOutcome.SessionEnded -> LibraryRead.Failed(LibraryReadFailure.SignedOut)
            RunOutcome.TimedOut -> LibraryRead.Failed(LibraryReadFailure.Network)
            RunOutcome.Finished, RunOutcome.Interrupted, null -> LibraryRead.Value(Unit)
        }
    }

    override suspend fun readGame(gameId: Long): LibraryRead<GameRecord> {
        val started = epoch.value
        val read = read { reads, _ -> reads.record(gameId) }
        if (read is LibraryRead.Value && epoch.value == started) {
            val user = signedInUser()
            mutableMemory.update { if (it.userId == user) it.copy(games = it.games + (gameId to read.value)) else it }
        }
        return read
    }

    override suspend fun shelf(request: ShelfRequest): LibraryRead<LibraryPage<ShelfEntry>> =
        read { reads, readSequence ->
            val page = reads.shelfPage(request, LibraryRules.pageSize(request.shown), readSequence)
            LibraryPage(page.items, page.total, page.nextCursor)
        }

    override suspend fun listGames(request: ListRequest): LibraryRead<ListGamesResult> {
        val started = epoch.value
        val read =
            read { reads, readSequence ->
                val header = reads.listHeader(request.listId)
                val size = LibraryRules.pageSize(request.shown)
                val page = if (header == null) null else reads.listPage(request, size, readSequence)
                header to page
            }
        return when (read) {
            is LibraryRead.Value -> {
                val (header, page) = read.value
                if (page == null) {
                    if (epoch.value != started) LibraryRead.Dropped else LibraryRead.Failed(LibraryReadFailure.NotFound)
                } else {
                    LibraryRead.Value(
                        ListGamesResult(
                            header = if (request.cursor == null) header else null,
                            page = LibraryPage(page.items, page.total, page.nextCursor),
                        ),
                    )
                }
            }
            is LibraryRead.Failed -> read
            LibraryRead.Dropped -> LibraryRead.Dropped
        }
    }

    // A game's log, for [OfflineGameLogs]

    suspend fun readLog(gameId: Long): LogRead =
        when (val read = read { reads, _ -> reads.log(gameId) }) {
            is LibraryRead.Value -> read.value?.let(LogRead::Found) ?: LogRead.Gone
            is LibraryRead.Failed -> LogRead.Failed(read.failure.toLogProblem())
            LibraryRead.Dropped -> LogRead.Dropped
        }

    /**
     * Stores the fields in [change] in their turn among the other writes and queues them for the server. It answers
     * when they are on the device, so an editor that closes on [LogSave.Saved] has lost nothing.
     */
    suspend fun saveLog(
        gameId: Long,
        change: LibraryEntryChange,
        replacesUnseen: (GameLog) -> Boolean,
    ): LogSave {
        if (signedInUser() == null) return LogSave.Dropped
        val started = epoch.value
        val edits = Json.encodeToJsonElement(LibraryEntryChange.serializer(), change).jsonObject
        val written = CompletableDeferred<LogSave>()
        enqueueWrite(gameId) { store ->
            val (save, changed) = store.saveLog(gameId, edits, replacesUnseen)
            if (save == LogSave.Saved) endUndoOf(gameId)
            written.complete(save)
            WriteResult.Done(changed)
        }
        barrier()
        return when {
            epoch.value != started -> LogSave.Dropped
            // The write was refused or failed, and a notice says so: what the player typed stays in the editor.
            !written.isCompleted -> LogSave.Failed(LogProblem.Unavailable)
            else -> written.await()
        }
    }

    private fun LibraryReadFailure.toLogProblem(): LogProblem =
        when (this) {
            LibraryReadFailure.Network -> LogProblem.Network
            LibraryReadFailure.TooManyRequests -> LogProblem.TooManyRequests
            else -> LogProblem.Unavailable
        }

    // Changes

    override fun setStatus(
        gameId: Long,
        status: LibraryStatus,
    ) = withRecord(gameId) { user, record ->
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
        showStanding(user, gameId, record, target, prior)
        post(content, undoToStanding(gameId, prior))
        enqueueWrite(gameId) { it.setStatus(gameId, status.apiName, null, hints[gameId]) }
    }

    override fun removeFromCollection(gameId: Long) =
        withRecord(gameId) { user, record ->
            val prior = record.standing as? GameStanding.InCollection ?: return@withRecord
            showStanding(user, gameId, record, GameStanding.NotInLibrary, prior)
            // A status this app does not know cannot be put back, so there is nothing to take back.
            val undo = prior.status?.let { UndoPlan.Entry(gameId, it, ofRemoval = true, restoreFields = true) }
            post(LibraryNoticeContent.RemovedFromCollection, undo)
            enqueueRemoval(gameId)
        }

    override fun removeFromWishlist(gameId: Long) =
        withRecord(gameId) { user, record ->
            if (record.standing != GameStanding.OnWishlist) return@withRecord
            showStanding(user, gameId, record, GameStanding.NotInLibrary, record.standing)
            post(
                LibraryNoticeContent.RemovedFromWishlist,
                UndoPlan.Entry(gameId, LibraryStatus.Wishlist, ofRemoval = true),
            )
            enqueueRemoval(gameId)
        }

    private fun undoToStanding(
        gameId: Long,
        prior: GameStanding,
    ): UndoPlan? =
        when (prior) {
            GameStanding.NotInLibrary -> UndoPlan.Entry(gameId, null)
            GameStanding.OnWishlist -> UndoPlan.Entry(gameId, LibraryStatus.Wishlist)
            is GameStanding.InCollection -> prior.status?.let { UndoPlan.Entry(gameId, it) }
        }

    override fun setOnList(
        listId: String,
        gameId: Long,
        onList: Boolean,
    ) = withRecord(gameId) { user, record ->
        if ((listId in record.listIds) == onList) return@withRecord
        val name =
            mutableMemory.value.summary
                ?.lists
                ?.firstOrNull { it.id == listId }
                ?.name ?: return@withRecord
        mutableMemory.update { memory ->
            if (memory.userId != user) {
                memory
            } else {
                val ids = if (onList) record.listIds + listId else record.listIds - listId
                memory.copy(
                    games = memory.games + (gameId to record.copy(listIds = ids)),
                    summary = memory.summary?.let { it.withListCount(listId, if (onList) 1 else -1) },
                    datesCurrentFrom = memory.datesCurrentFrom.stamped(emptySet(), setOf(ListGameKey(listId, gameId))),
                )
            }
        }
        if (onList) {
            post(LibraryNoticeContent.AddedToList(listId, name), null)
        } else {
            post(LibraryNoticeContent.RemovedFromList(name), UndoPlan.Member(listId, gameId))
        }
        enqueueWrite(gameId) { it.setOnList(listId, gameId, onList, hints[gameId]) }
    }

    override fun createList(
        name: String,
        description: String?,
        isPublic: Boolean,
    ): String {
        val id = Uuid.random().toString()
        val user = signedInUser() ?: return id
        mutableMemory.update { memory ->
            if (memory.userId != user) {
                memory
            } else {
                memory.copy(
                    summary =
                        memory.summary?.let {
                            it.copy(
                                lists =
                                    it.lists + ListSummary(id, name, description, 0, emptyList(), isPublic),
                            )
                        },
                )
            }
        }
        enqueueWrite(null) { it.createList(id, name, description) }
        // A change of its own behind the creation, as a choice made later is.
        if (isPublic) enqueueWrite(null) { it.setListPublic(id, true) }
        return id
    }

    override fun editList(
        listId: String,
        name: String,
        description: String?,
    ) {
        val user = signedInUser() ?: return
        if (mutableMemory.value.summary
                ?.lists
                ?.none { it.id == listId } != false
        ) {
            return
        }
        mutableMemory.update { memory ->
            if (memory.userId != user) {
                memory
            } else {
                memory.copy(
                    summary =
                        memory.summary?.let { summary ->
                            summary.copy(
                                lists =
                                    summary.lists.map {
                                        if (it.id == listId) {
                                            it.copy(name = name, description = description)
                                        } else {
                                            it
                                        }
                                    },
                            )
                        },
                )
            }
        }
        enqueueWrite(null) { it.editList(listId, name, description) }
    }

    override fun setListPublic(
        listId: String,
        isPublic: Boolean,
    ) {
        val user = signedInUser() ?: return
        if (mutableMemory.value.summary
                ?.lists
                ?.none { it.id == listId } != false
        ) {
            return
        }
        mutableMemory.update { memory ->
            if (memory.userId != user) {
                memory
            } else {
                memory.copy(
                    summary =
                        memory.summary?.let { summary ->
                            summary.copy(
                                lists = summary.lists.map { if (it.id == listId) it.copy(isPublic = isPublic) else it },
                            )
                        },
                )
            }
        }
        enqueueWrite(null) { it.setListPublic(listId, isPublic) }
    }

    override fun deleteList(listId: String) {
        val user = signedInUser() ?: return
        val name =
            mutableMemory.value.summary
                ?.lists
                ?.firstOrNull { it.id == listId }
                ?.name ?: return
        mutableMemory.update { memory ->
            if (memory.userId != user) {
                memory
            } else {
                val onTheList = memory.games.filterValues { listId in it.listIds }.keys
                memory.copy(
                    games = memory.games.mapValues { (_, record) -> record.copy(listIds = record.listIds - listId) },
                    datesCurrentFrom =
                        memory.datesCurrentFrom.stamped(emptySet(), onTheList.map { ListGameKey(listId, it) }.toSet()),
                    summary =
                        memory.summary?.let { summary ->
                            summary.copy(
                                lists =
                                    summary.lists.filterNot {
                                        it.id ==
                                            listId
                                    },
                            )
                        },
                )
            }
        }
        post(LibraryNoticeContent.ListDeleted(name), null)
        val epochNow = epoch.value
        uncommittedWrites.update { it + 1 }
        publishPending()
        commands.trySend(
            Command.Write(
                epochNow,
                null,
                block = { store -> WriteResult.Done(store.deleteList(listId)?.changed ?: ChangedDates.None) },
            ),
        )
    }

    /** Runs [command] with where the game stands now. A game this process has not read yet is read first. */
    private fun withRecord(
        gameId: Long,
        command: (String, GameRecord) -> Unit,
    ) {
        val user = signedInUser() ?: return
        mutableMemory.value.takeIf { it.userId == user }?.games?.get(gameId)?.let {
            command(user, it)
            return
        }
        val started = epoch.value
        scope.launch {
            when (val result = readGame(gameId)) {
                is LibraryRead.Value ->
                    if (epoch.value == started && signedInUser() == user) {
                        command(user, result.value)
                    }
                is LibraryRead.Failed -> post(LibraryNoticeContent.Failed(result.failure.toFailure()), null)
                LibraryRead.Dropped -> Unit
            }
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

    /** Shows the new standing at once, with the counts that follow from it. */
    private fun showStanding(
        user: String,
        gameId: Long,
        record: GameRecord,
        target: GameStanding,
        prior: GameStanding,
    ) {
        mutableMemory.update { memory ->
            if (memory.userId != user) {
                memory
            } else {
                memory.copy(
                    games = memory.games + (gameId to record.copy(standing = target)),
                    summary = memory.summary?.adjust(prior, -1)?.adjust(target, 1),
                    // The store reports the same key a moment later. A tap that crosses sides moves it at once, so no
                    // page read before it shows the date of the side the game just left.
                    datesCurrentFrom =
                        if (prior.isOnTheSameSideAs(target)) {
                            memory.datesCurrentFrom
                        } else {
                            memory.datesCurrentFrom.stamped(setOf(gameId), emptySet())
                        },
                )
            }
        }
    }

    /**
     * A change made on this device is a change a page must read again, as much as one the server confirmed: with no
     * connection, nothing else ever moves the revision. A read waits for the writes before it, so one that follows sees
     * the change.
     */
    private fun noteLocalChange() {
        mutableMemory.update { it.copy(revision = it.revision + 1) }
    }

    private fun enqueueWrite(
        gameId: Long?,
        block: suspend (LibraryStore) -> WriteResult,
    ) {
        noteLocalChange()
        uncommittedWrites.update { it + 1 }
        publishPending()
        commands.trySend(Command.Write(epoch.value, gameId, block))
    }

    private fun enqueueRemoval(gameId: Long) {
        noteLocalChange()
        uncommittedWrites.update { it + 1 }
        publishPending()
        commands.trySend(
            Command.Write(
                epoch.value,
                gameId,
                block = { store ->
                    val removed = store.removeEntry(gameId)
                    removedEntries[gameId] = removed
                    WriteResult.Done(removed.changed)
                },
            ),
        )
    }

    // Notices and undo

    override fun undo(noticeId: Int) {
        val user = signedInUser() ?: return
        val (planId, plan) = undoPlan.value
        if (mutableNotice.value?.id != noticeId || planId != noticeId || plan == null) return
        undoPlan.value = noticeId to null
        mutableNotice.value = null
        withRecord(planGame(plan)) { _, record ->
            when (plan) {
                is UndoPlan.Entry -> undoEntry(user, plan, record)
                is UndoPlan.Member -> {
                    mutableMemory.update { memory ->
                        if (memory.userId != user) {
                            memory
                        } else {
                            memory.copy(
                                games =
                                    memory.games + (plan.gameId to record.copy(listIds = record.listIds + plan.listId)),
                                summary = memory.summary?.withListCount(plan.listId, 1),
                                datesCurrentFrom =
                                    memory.datesCurrentFrom.stamped(
                                        emptySet(),
                                        setOf(ListGameKey(plan.listId, plan.gameId)),
                                    ),
                            )
                        }
                    }
                    enqueueWrite(plan.gameId) { it.setOnList(plan.listId, plan.gameId, true, hints[plan.gameId]) }
                }
            }
        }
    }

    /** Puts a removed game back, as a command of the generation [forEpoch]: tests deliver one to a store not open. */
    internal fun restoreAt(
        forEpoch: Int,
        gameId: Long,
        status: LibraryStatus,
        restoreFields: Boolean = true,
    ) {
        noteLocalChange()
        uncommittedWrites.update { it + 1 }
        publishPending()
        commands.trySend(Command.Restore(forEpoch, gameId, status.apiName, restoreFields))
    }

    private fun planGame(plan: UndoPlan): Long =
        when (plan) {
            is UndoPlan.Entry -> plan.gameId
            is UndoPlan.Member -> plan.gameId
        }

    private fun undoEntry(
        user: String,
        plan: UndoPlan.Entry,
        record: GameRecord,
    ) {
        val target = plan.status?.let(::standingOf) ?: GameStanding.NotInLibrary
        showStanding(user, plan.gameId, record, target, record.standing)
        val status = plan.status
        when {
            status == null -> enqueueRemoval(plan.gameId)
            plan.ofRemoval -> restoreAt(epoch.value, plan.gameId, status, plan.restoreFields)
            else -> {
                // The server makes a game that is off the shelf anew, and visit counting must know it was put back.
                val putBack = record.standing == GameStanding.NotInLibrary
                enqueueWrite(plan.gameId) {
                    it.setStatus(plan.gameId, status.apiName, null, hints[plan.gameId], undoOfRemoval = putBack)
                }
            }
        }
    }

    override fun dismiss(noticeId: Int) {
        if (mutableNotice.value?.id != noticeId) return
        undoPlan.value = noticeId to null
        mutableNotice.value = null
    }

    /** A saved log ends the Undo that waits for its game, which would take the game and the log away with it. */
    private fun endUndoOf(gameId: Long) {
        val (noticeId, plan) = undoPlan.value
        if (plan is UndoPlan.Entry && plan.gameId == gameId) dismiss(noticeId)
    }

    private fun post(
        content: LibraryNoticeContent,
        undo: UndoPlan?,
    ): Int {
        val id = noticeIds.updateAndGet { it + 1 }
        undoPlan.value = id to undo
        mutableNotice.value = LibraryNotice(id, content, canUndo = undo != null)
        return id
    }

    /** Says that a change waiting to be sent was dropped, and keeps which notice says it, for a sign-out. */
    private fun postRefusal(failure: LibraryFailure) {
        refusalNoticeId.value = post(LibraryNoticeContent.Failed(failure), null)
    }

    // Outbox

    override suspend fun flush(timeout: Duration): FlushResult {
        val started = epoch.value
        val deadline = clock.now() + timeout
        val isRefusalUp = mutableNotice.value?.id == refusalNoticeId.value
        refusalReadBeforeSignOut.compareAndSet(null, if (isRefusalUp) 0 else refusalNoticeId.value)
        val outcome =
            withTimeoutOrNull(timeout) {
                coroutineScope {
                    // A session that ends while the flush waits, wherever it waits, is the answer at once.
                    val ended = async { epoch.first { it != started }.let { FlushResult.SessionEnded } }
                    val work = async { flushUntilDone(started, deadline) }
                    select<FlushResult> {
                        work.onAwait { it }
                        ended.onAwait { it }
                    }.also { coroutineContext.cancelChildren() }
                }
            }
        return outcome ?: answerAtTheBound(started)
    }

    /**
     * What the flush answers when its time is up. The session may have ended, or it may be unknown whether anybody is
     * signed in, and the device's copy may not be open: none of those is a count of what is pending, so none is
     * reported as "not saved" with nothing in it. Only an open copy with changes in it is.
     */
    private fun answerAtTheBound(started: Int): FlushResult {
        val state = sessions.state.value
        val open = handles.value?.let { it.epoch == started && (state as? AuthState.SignedIn)?.userId == it.user }
        return when {
            epoch.value != started || state == AuthState.SignedOut -> FlushResult.SessionEnded
            state !is AuthState.SignedIn || open != true -> FlushResult.Unchecked
            else -> notSaved(LibraryFailure.Network)
        }
    }

    /**
     * [FlushResult.NotSaved] for what is pending, or [nothingPending] when nothing is: it never counts zero. After a
     * refusal its reason is that, because the dialog has to say that a change is already gone.
     */
    private fun notSaved(failure: LibraryFailure): FlushResult {
        val reason = if (hasRefusalToSay()) LibraryFailure.ChangeNotSaved else failure
        return flushResultFor(mutablePending.value, reason).takeUnless { it == FlushResult.Saved } ?: nothingPending()
    }

    private fun nothingPending(): FlushResult = if (hasRefusalToSay()) FlushResult.Refused else FlushResult.Saved

    /** A session's end clears the notices, so a sign-out says of a refusal before it does. */
    private fun hasRefusalToSay(): Boolean =
        refusalReadBeforeSignOut.value.let { it != null && it != refusalNoticeId.value }

    /**
     * Opens the account's copy if it is not open, and waits until that has been tried: the pending count of a copy
     * that has not been opened yet is zero, which says nothing. The adoption is queued by this call, behind whatever is
     * already ahead of it, so the barrier after it answers for it and not for an earlier request. For a copy that is
     * open it does nothing, and for one that failed it tries once more. Whether the copy opened is the answer.
     */
    private suspend fun settleStore(
        user: String,
        started: Int,
    ): Boolean {
        requestedUser.compareAndSet(null, user)
        commands.trySend(Command.Adopt(user, started))
        barrier()
        return epoch.value == started && handles.value?.let { it.user == user && it.epoch == started } == true
    }

    /**
     * Sends what is pending, run after run, until nothing is left, a run fails, or the server asks for too long a
     * wait. It starts by waiting for the session to be known and the device's copy to be open, inside the same bound.
     */
    private suspend fun flushUntilDone(
        started: Int,
        deadline: Instant,
    ): FlushResult {
        if (sessions.state.value == AuthState.Unknown) launchGuarded("read the stored session") { restoreSession() }
        val user =
            (sessions.state.first { it != AuthState.Unknown } as? AuthState.SignedIn)?.userId
                ?: return FlushResult.SessionEnded
        if (!settleStore(user, started)) {
            return if (epoch.value != started) FlushResult.SessionEnded else FlushResult.Unchecked
        }
        while (true) {
            if (mutablePending.value == 0) {
                // A run still going may have dropped a change it has not reported, and a write counted the queue.
                controller.stopRun()
                barrier()
                return if (epoch.value != started) FlushResult.SessionEnded else nothingPending()
            }
            val wait = controller.retryAfterRemaining()
            if (wait != null) {
                // A wait the server asked for that does not fit in the time left is not worth waiting for.
                if (wait > deadline - clock.now()) {
                    return notSaved(LibraryFailure.TooManyRequests)
                }
                delay(wait)
            }
            val report = controller.request(RunKind.Flush)
            if (epoch.value != started) return FlushResult.SessionEnded
            barrier()
            // The session may have ended while the actor caught up, and then what the run reported is for nobody.
            if (epoch.value != started) return FlushResult.SessionEnded
            when (val ended = report?.outcome) {
                // No report and the same session: the copy was not there to run, so nothing was checked.
                null -> return FlushResult.Unchecked
                RunOutcome.SessionEnded -> return FlushResult.SessionEnded
                is RunOutcome.Failed -> return notSaved(ended.failure)
                else -> Unit
            }
            if (mutablePending.value == 0) return nothingPending()
            // Changes the server put off wait for their own time, which this sign-out cannot.
            if (report.deferredLeft && !report.moreWork) {
                return notSaved(LibraryFailure.Unavailable)
            }
        }
    }

    override fun forgetPendingOnSessionEnd() {
        forgetOnEnd.value = true
    }

    override fun keepCountingPending() {
        forgetOnEnd.value = false
    }

    override fun acknowledgeLost() {
        mutableLost.value = LostChanges.None
    }

    // Sync triggers

    override fun foreground() {
        visible.value = true
        controller.foregrounded()
        launchGuarded("start again") {
            // A start-up that could not read the stored session, or could not open the database, tries again now.
            if (sessions.state.value == AuthState.Unknown) restoreSession()
            signedInUser()?.let(::requestAdopt)
        }
    }

    override fun background() {
        visible.value = false
        controller.backgrounded()
    }

    override suspend fun refreshNow(): SyncResult {
        val started = epoch.value
        if (signedInUser() == null) return SyncResult.SignedOut
        requestAdopt(signedInUser() ?: return SyncResult.SignedOut)
        barrier()
        controller.retryAfterRemaining()?.let {
            return SyncResult.Failed(controller.lastFailure ?: LibraryFailure.TooManyRequests)
        }
        val report = controller.request(RunKind.User)
        if (epoch.value != started) return SyncResult.SignedOut
        return when (val outcome = report?.outcome) {
            null, RunOutcome.SessionEnded -> SyncResult.SignedOut
            is RunOutcome.Failed -> SyncResult.Failed(outcome.failure)
            // The server was too slow for the run's bound, which is a failure to reach it.
            RunOutcome.TimedOut -> SyncResult.Failed(LibraryFailure.Network)
            RunOutcome.Finished, RunOutcome.Interrupted -> SyncResult.Synced
        }
    }

    // Hints

    override fun remember(
        gameId: Long,
        facts: LibraryGameFacts,
    ) {
        if (signedInUser() == null) return
        rememberAt(epoch.value, gameId, facts)
    }

    /** The account's generation now. A command made in an older one is for an account that has ended. */
    internal val currentEpoch: Int get() = epoch.value

    /** [remember] for the generation [forEpoch], which tests use to deliver a command that arrives late. */
    internal fun rememberAt(
        forEpoch: Int,
        gameId: Long,
        facts: LibraryGameFacts,
    ) {
        commands.trySend(Command.Hint(forEpoch, gameId, facts))
    }

    private companion object {
        const val KNOWN_REFRESH_LIMIT = 200
        const val HINT_LIMIT = 32
        val SUMMARY_DEBOUNCE = 50.milliseconds
        val SUMMARY_MAX_AGE = 30.seconds
    }
}

private fun standingOf(status: LibraryStatus): GameStanding =
    if (status == LibraryStatus.Wishlist) GameStanding.OnWishlist else GameStanding.InCollection(status)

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

private fun LibrarySummary.withListCount(
    listId: String,
    delta: Int,
): LibrarySummary =
    copy(
        lists =
            lists.map {
                if (it.id == listId) {
                    it.copy(gameCount = (it.gameCount + delta).coerceAtLeast(0))
                } else {
                    it
                }
            },
    )

/** What a flush that could not finish answers with [pending] changes left: it never counts zero. */
internal fun flushResultFor(
    pending: Int,
    failure: LibraryFailure,
): FlushResult = if (pending == 0) FlushResult.Saved else FlushResult.NotSaved(pending, failure)
