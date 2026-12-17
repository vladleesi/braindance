// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryException
import dev.vladleesi.braindanceapp.data.library.LibraryProblem
import dev.vladleesi.braindanceapp.data.library.LibraryRemote
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.Revalidated
import dev.vladleesi.braindanceapp.data.library.SyncChange
import dev.vladleesi.braindanceapp.data.repository.LibraryFailure
import dev.vladleesi.braindanceapp.logger.BLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/** What started a run, which decides what it does and what it may skip. */
internal enum class RunKind {
    /** Nothing asked for it: a trigger of the app, which respects backoff. */
    Auto,

    /** The player asked, such as a pull to refresh: it skips backoff but never an active `Retry-After`. */
    User,

    /** The player is signing out: send what is pending and nothing else, because the copy is deleted next. */
    Flush,
}

/** How a run ended. */
internal sealed interface RunOutcome {
    /** Everything the run set out to do is done, or what remains waits for a later run. */
    data object Finished : RunOutcome

    /** The run could not finish. [failure] says why for the player, [retryAfter] is what the server asked for. */
    data class Failed(
        val failure: LibraryFailure,
        val retryAfter: Duration?,
        /** The server's answer broke its contract, so reads of what it could not give are unreadable. */
        val unreadable: Boolean = false,
    ) : RunOutcome

    /** The server refused the session. */
    data object SessionEnded : RunOutcome

    /** The run was told its account is no longer the current one, or was cancelled so that another could take over. */
    data object Interrupted : RunOutcome

    /**
     * The run hit its time bound. The server is too slow or the connection is, so it counts as a failure to reach the
     * server for backoff, and not as a run that merely stopped.
     */
    data object TimedOut : RunOutcome
}

/** What a run did, for the repository to show and for the next run to be scheduled. */
@Suppress("LongParameterList")
internal class RunReport(
    /** The account's generation the run started under. A report from an older one is for nobody now. */
    val epoch: Int,
    val outcome: RunOutcome,
    /** The notice of the last change the server rejected, if any. */
    val rejection: LibraryFailure?,
    val serverChanged: Boolean,
    val touchedGames: Set<Long>,
    val listGone: Boolean,
    /** Whether work remains that the run's bounds left for a follow-up. */
    val moreWork: Boolean,
    /** When the earliest change that waits for its own backoff becomes due, in epoch milliseconds, or null. */
    val nextAttemptAt: Long?,
    val requests: Int,
    /** How many answers said too little about a change: no result, no state where one is due, or an unknown outcome. */
    val unmatched: Int = 0,
) {
    /** Whether changes remain that wait for their own backoff. */
    val deferredLeft: Boolean get() = nextAttemptAt != null
}

private const val BYTES_PER_KIBIBYTE = 1024

// Below the contract's 256 KiB request limit.
private const val MAX_BODY_KIBIBYTES = 240

/** The bounds of one run. Tests lower them to reach a bound with little data. */
internal data class RunLimits(
    val maxPushes: Int = 4,
    val maxChanges: Int = 100,
    val maxBodyBytes: Int = MAX_BODY_KIBIBYTES * BYTES_PER_KIBIBYTE,
    val maxPages: Int = 40,
    val pageSize: Int = 500,
    val wallTime: Duration = 60.seconds,
)

/** The account changed while a run was in flight: nothing it fetched may reach the database. */
internal class StaleRunException : Exception("The account changed during the run")

/**
 * One sync run: push what the player changed, pull what changed on the server, and refresh the account's limits when
 * they are due. Each step commits in one transaction that cancellation cannot split. A run never writes for an account
 * that is no longer the current one ([epoch]).
 */
@Suppress("TooManyFunctions", "LongParameterList")
internal class SyncEngine(
    private val store: LibraryStore,
    private val reads: LibraryReads,
    private val remote: LibraryRemote,
    private val clock: Clock,
    /** The account's generation in this process: it grows whenever a session ends. */
    private val epoch: () -> Int,
    /** Ends the session on this device when the server refuses it after a refresh. */
    private val endSession: suspend () -> Unit,
    private val limits: RunLimits = RunLimits(),
    /**
     * Told what a run committed when it was cancelled before it could report: a flush took it over, or the session
     * ended. It does not suspend, so that the cancelled run is never held up by the answer.
     */
    private val onCancelled: (RunReport) -> Unit = {},
) {
    /** How many changes the next request may carry. A rejected batch halves it, a good one doubles it back. */
    private var batchLimit = limits.maxChanges
    private val json = Json { explicitNulls = false }

    suspend fun run(
        kind: RunKind,
        startedEpoch: Int,
    ): RunReport {
        val context = RunContext(startedEpoch)
        val outcome =
            try {
                withTimeoutOrNull(limits.wallTime) { execute(kind, context) } ?: RunOutcome.TimedOut
            } catch (error: StaleRunException) {
                RunOutcome.Interrupted
            } catch (error: CancellationException) {
                // A flush took the run over, or the session ended. The steps the run committed before it stopped are
                // done for good, so what the player must hear of them cannot go with the report that never comes.
                if (context.hasEffects) onCancelled(context.report(RunOutcome.Interrupted, nextAttemptAt = null))
                throw error
            } catch (
                @Suppress("TooGenericExceptionCaught") error: Exception,
            ) {
                // A database that cannot store or read, such as one on a full disk. Only the class is logged: a
                // message can carry what was being stored.
                BLogger.warning(message = "A library run failed: ${error::class.simpleName}")
                RunOutcome.Failed(LibraryFailure.Other, retryAfter = null)
            }
        // A takeover must not cut this short read off: the run is done, and a cancelled read would drop its report.
        return context.report(outcome, withContext(NonCancellable) { nextAttemptAt() })
    }

    private suspend fun nextAttemptAt(): Long? =
        try {
            store.nextDueAt()?.takeIf { it > clock.now().toEpochMilliseconds() }
        } catch (error: CancellationException) {
            throw error
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            null
        }

    private class RunContext(
        val epoch: Int,
    ) {
        var rejection: LibraryFailure? = null
        var serverChanged = false
        var listGone = false
        var moreWork = false
        var capsStale = false

        /** The server refused the whole request of a push, so what was pushed stays and the run ends as failed. */
        var refusal: LibraryProblem? = null
        var requests = 0
        var unmatched = 0
        val touched = HashSet<Long>()

        /** Whether a committed step left something the player must be told or the memory must show. */
        val hasEffects: Boolean get() = rejection != null || serverChanged || listGone

        fun report(
            outcome: RunOutcome,
            nextAttemptAt: Long?,
        ) = RunReport(
            epoch = epoch,
            outcome = outcome,
            rejection = rejection,
            serverChanged = serverChanged,
            touchedGames = touched,
            listGone = listGone,
            moreWork = moreWork,
            nextAttemptAt = nextAttemptAt,
            requests = requests,
            unmatched = unmatched,
        )
    }

    private suspend fun execute(
        kind: RunKind,
        context: RunContext,
    ): RunOutcome {
        try {
            store.syncState() ?: return RunOutcome.Interrupted
            if (kind != RunKind.Auto) store.makeAllDue()
            if (kind != RunKind.Flush) refreshFacts()
            push(context)
            val refused =
                if (context.refusal !=
                    null
                ) {
                    RunOutcome.Failed(LibraryFailure.Other, retryAfter = null)
                } else {
                    null
                }
            if (kind == RunKind.Flush) return refused ?: RunOutcome.Finished
            // A request the server refuses says nothing about what it holds, so the pull goes on.
            pull(context)
            if (!context.moreWork) refreshLimits(kind, context)
            return refused ?: RunOutcome.Finished
        } catch (error: LibraryException) {
            return failed(error.problem)
        } catch (error: FeedContractException) {
            BLogger.warning(message = "The library feed broke its contract")
            return RunOutcome.Failed(LibraryFailure.Other, retryAfter = null, unreadable = true)
        }
    }

    /** Facts change on the server without a feed entry, so a full resync every week keeps them fresh. */
    private suspend fun refreshFacts() {
        val sync = store.syncState() ?: return
        val last = sync.lastFullSyncAt ?: return
        if (!sync.resyncing && clock.now().toEpochMilliseconds() - last > FACTS_MAX_AGE.inWholeMilliseconds) {
            store.startResync()
        }
    }

    private suspend fun failed(problem: LibraryProblem): RunOutcome =
        when (problem) {
            LibraryProblem.SessionEnded -> {
                // The manager's own sign-out must finish even though it cancels this run.
                withContext(NonCancellable) { endSession() }
                RunOutcome.SessionEnded
            }
            LibraryProblem.Network -> RunOutcome.Failed(LibraryFailure.Network, null)
            is LibraryProblem.RateLimited ->
                RunOutcome.Failed(LibraryFailure.TooManyRequests, problem.retryAfterSeconds?.seconds)
            is LibraryProblem.Unavailable ->
                if (problem.code == null && problem.retryAfterSeconds == null) {
                    // An answer lost on the way looks like an outage: nothing is known, so resending is safe.
                    RunOutcome.Failed(LibraryFailure.Network, null)
                } else {
                    RunOutcome.Failed(LibraryFailure.Unavailable, problem.retryAfterSeconds?.seconds)
                }
            is LibraryProblem.Unknown ->
                RunOutcome.Failed(
                    if (problem.status >=
                        SERVER_ERROR
                    ) {
                        LibraryFailure.Unavailable
                    } else {
                        LibraryFailure.Other
                    },
                    null,
                )
            else -> RunOutcome.Failed(LibraryFailure.Other, null)
        }

    // Push

    private suspend fun push(context: RunContext) {
        repeat(limits.maxPushes) {
            var bytes = 0
            val batch =
                store.nextBatch(batchLimit) { chosen, row ->
                    val size = json.encodeToString(SyncChange.serializer(), row.toChange()).encodeToByteArray().size
                    val fits = chosen.isEmpty() || bytes + size <= limits.maxBodyBytes
                    if (fits) bytes += size
                    fits
                }
            if (batch.isEmpty()) return
            context.requests += 1
            val response =
                try {
                    remote.sync(batch.map { it.toChange(known = batch.isKnown(it)) })
                } catch (error: LibraryException) {
                    // The changes stay marked as sent: the server may have applied them before the answer was lost.
                    when (val problem = error.problem) {
                        is LibraryProblem.Invalid ->
                            when (refusalOf(problem, batch.size)) {
                                PushRefusal.Halve -> batchLimit = maxOf(1, batch.size / 2)
                                PushRefusal.Isolate -> isolate(batch.single(), problem, context)
                                PushRefusal.Discard -> discard(batch.single(), context)
                                PushRefusal.Keep -> return refuse(problem, context)
                            }
                        else -> if (isClientRefusal(problem)) return refuse(problem, context) else throw error
                    }
                    return@repeat
                }
            val effects = commit(context) { store.applyResults(batch, response) }
            context.serverChanged = context.serverChanged || effects.serverChanged
            context.touched += effects.touchedGames
            effects.failure?.let { context.rejection = it }
            context.capsStale = context.capsStale || effects.capsStale
            context.unmatched += effects.unmatched
            batchLimit = minOf(limits.maxChanges, batchLimit * 2)
        }
        // The pushes of this run are used up: a follow-up run sends the rest.
        if (store.nextDueAt()?.let { it <= clock.now().toEpochMilliseconds() } == true) context.moreWork = true
    }

    private enum class PushRefusal {
        /** Send fewer changes in the request. */
        Halve,

        /** The one change in the request is refused whatever it is sent with: wait for its own backoff. */
        Isolate,

        /** The one change in the request is refused for what is in it: drop it. */
        Discard,

        /** The server cannot take the request at all: keep every change and fail the run. */
        Keep,
    }

    /**
     * What a whole-request 400, 413 or 415 of `POST /sync` means, by its status and code. A request too large, or a
     * batch that is not a batch, is halved and never dropped. A code that names a change is a change the server
     * refuses for what is in it, found by halving down to it. Every other answer, including a 400 without a code or
     * with `bad_request`, and a 415, says the request as such is wrong, and no change is to blame.
     */
    private fun refusalOf(
        problem: LibraryProblem.Invalid,
        changes: Int,
    ): PushRefusal =
        when {
            problem.status == STATUS_TOO_LARGE || problem.isRequestCode() ->
                if (changes > 1) PushRefusal.Halve else PushRefusal.Isolate
            problem.status == STATUS_BAD_REQUEST && problem.isChangeCode() ->
                if (changes > 1) PushRefusal.Halve else PushRefusal.Discard
            else -> PushRefusal.Keep
        }

    private fun LibraryProblem.Invalid.isRequestCode() = status == STATUS_BAD_REQUEST && code == INVALID_REQUEST

    private fun LibraryProblem.Invalid.isChangeCode() =
        code == UNKNOWN_FIELD ||
            (code?.startsWith("invalid_") == true && code != INVALID_REQUEST && code != INVALID_CURSOR)

    /**
     * A 4xx other than the session ending and rate limits: the request was refused, and nothing more. A 410
     * `cursor_expired` is one too, though the server never sends it to a push: it is read as any other refusal and not
     * as the feed's own answer, which would throw and skip the pull.
     */
    private fun isClientRefusal(problem: LibraryProblem): Boolean =
        when (problem) {
            is LibraryProblem.NotFound,
            is LibraryProblem.Conflict,
            is LibraryProblem.PreconditionFailed,
            LibraryProblem.CursorExpired,
            -> true
            is LibraryProblem.Unknown -> problem.status in STATUS_CLIENT_ERRORS
            else -> false
        }

    /** Stops pushing for this run. The changes stay, the pull goes on, and the run ends as failed. */
    private fun refuse(
        problem: LibraryProblem,
        context: RunContext,
    ) {
        logRefusal(problem)
        context.refusal = problem
    }

    /** Only the status and the backend's code are logged: they come from its fixed list, never from a person's data. */
    private fun logRefusal(problem: LibraryProblem) {
        val (status, code) =
            when (problem) {
                is LibraryProblem.Invalid -> problem.status to problem.code
                is LibraryProblem.Unknown -> problem.status to problem.code
                is LibraryProblem.NotFound -> STATUS_NOT_FOUND to problem.code
                is LibraryProblem.Conflict -> STATUS_CONFLICT to problem.code
                else -> null to null
            }
        val named = code?.takeIf { CODE_FORMAT.matches(it) }
        BLogger.warning(message = "A library push was refused: status $status, code $named")
    }

    /** One change the server refuses alone: it waits for its own backoff, and the others go on. */
    private suspend fun isolate(
        row: PendingRow,
        problem: LibraryProblem.Invalid,
        context: RunContext,
    ) {
        logRefusal(problem)
        commit(context) { store.isolate(row) }
        batchLimit = limits.maxChanges
    }

    /** The server refused a single change as invalid for what is in it: it is dropped, back to the server's state. */
    private suspend fun discard(
        row: PendingRow,
        context: RunContext,
    ) {
        BLogger.warning(message = "A library change was refused as invalid and dropped")
        val failure = commit(context) { store.discard(row) }
        context.rejection = failure ?: context.rejection
        context.serverChanged = true
        batchLimit = limits.maxChanges
    }

    /** [known] is sent as `true` and otherwise left out: the server reads a missing `known` as false. */
    private fun PendingRow.toChange(known: Boolean = false): SyncChange =
        SyncChange(
            kind = kind,
            igdbGameId = if (kind == KIND_LIST) null else gameId,
            id = if (kind == KIND_LIST) entityKey else null,
            listId = if (kind == KIND_LIST_ITEM) listId else null,
            modifiedAt = formatTime(modifiedAt),
            fields = if (removed) null else parseObject(fields).takeIf { it.isNotEmpty() },
            removed = if (removed) true else null,
            known = if (known) true else null,
        )

    // Pull

    private suspend fun pull(context: RunContext) {
        var restarted = false
        var pages = 0
        while (pages < limits.maxPages) {
            val cursor = store.syncState()?.cursor
            context.requests += 1
            val changes =
                try {
                    remote.changes(cursor, limits.pageSize)
                } catch (error: LibraryException) {
                    val problem = error.problem
                    val expired =
                        problem == LibraryProblem.CursorExpired ||
                            (problem is LibraryProblem.Invalid && problem.code == INVALID_CURSOR)
                    if (!expired || restarted) throw error
                    restarted = true
                    store.startResync()
                    continue
                }
            val effects = commit(context) { store.applyPage(changes) }
            pages += 1
            context.serverChanged = context.serverChanged || effects.changed
            context.touched += effects.touchedGames
            context.listGone = context.listGone || effects.listGone
            if (!changes.hasMore) return
        }
        context.moreWork = true
    }

    // Limits

    private suspend fun refreshLimits(
        kind: RunKind,
        context: RunContext,
    ) {
        val sync = store.syncState() ?: return
        val now = clock.now().toEpochMilliseconds()
        val due =
            sync.capsGames == null ||
                !sync.firstSyncDone ||
                context.capsStale ||
                kind == RunKind.User ||
                sync.capsAt == null ||
                now - sync.capsAt > LIMITS_MAX_AGE.inWholeMilliseconds
        if (!due) return
        context.requests += 1
        when (val answer = remote.overview(sync.capsEtag)) {
            is Revalidated.NotModified -> commit(context) { store.overviewNotModified(answer.etag) }
            is Revalidated.Fresh -> {
                commit(context) { store.applyOverview(answer.value, answer.etag) }
                when (checkDrift(answer.value, now, context)) {
                    Drift.None -> Unit
                    Drift.Resyncing -> context.moreWork = true
                    // Not chased now, so the next answer must carry a body to be compared again.
                    Drift.Held -> store.forgetOverviewEtag()
                }
            }
        }
        commit(context) { store.completeFirstSync() }
    }

    /**
     * The server's counts against this device's, once nothing is waiting. A mismatch starts one resync a day. Says what
     * it did.
     */
    private suspend fun checkDrift(
        overview: dev.vladleesi.braindanceapp.data.library.LibraryOverview,
        now: Long,
        context: RunContext,
    ): Drift {
        val sync = store.syncState() ?: return Drift.None
        if (sync.resyncing || store.pendingCount() > 0) return Drift.None
        val local = reads.summary() ?: return Drift.None
        val server = overview.collection
        val mismatches =
            buildList {
                val remoteCounts =
                    mapOf(
                        LibraryStatus.Playing to server.playing,
                        LibraryStatus.Completed to server.completed,
                        LibraryStatus.Backlog to server.backlog,
                        LibraryStatus.Paused to server.paused,
                        LibraryStatus.Dropped to server.dropped,
                    )
                if (remoteCounts.any { (status, count) -> local.counts[status] != count } ||
                    local.collectionTotal != server.total
                ) {
                    add("collection")
                }
                if (local.wishlistCount != overview.wishlist) add("wishlist")
                val remoteLists = overview.lists.filterNot { it.deleted }.associate { it.id to it.gameCount }
                if (remoteLists != local.lists.associate { it.id to it.gameCount }) add("lists")
            }
        if (mismatches.isEmpty()) return Drift.None
        val last = sync.driftResyncAt
        if (last != null && now - last < DRIFT_RESYNC_SPACING.inWholeMilliseconds) return Drift.Held
        BLogger.warning(message = "The library differs from the server in: ${mismatches.joinToString()}")
        // One step, so that cancelling the run cannot start a resync without noting the day, or the reverse.
        commit(context) { store.startDriftResync(now) }
        return Drift.Resyncing
    }

    private enum class Drift { None, Resyncing, Held }

    /**
     * Commits one step so that cancelling the run cannot cut it in half, after checking that the account is still the
     * one the run started for. A step that fails before it commits leaves the database as it was.
     */
    private suspend fun <T> commit(
        context: RunContext,
        step: suspend () -> T,
    ): T =
        withContext(NonCancellable) {
            if (epoch() != context.epoch) throw StaleRunException()
            step()
        }

    companion object {
        const val INVALID_CURSOR = "invalid_cursor"
        private const val INVALID_REQUEST = "invalid_request"
        private const val UNKNOWN_FIELD = "unknown_field"
        private const val STATUS_BAD_REQUEST = 400
        private const val STATUS_NOT_FOUND = 404
        private const val STATUS_CONFLICT = 409
        private const val STATUS_TOO_LARGE = 413
        private val STATUS_CLIENT_ERRORS = 400..499
        private val CODE_FORMAT = Regex("[a-z_]{1,40}")
        private const val SERVER_ERROR = 500
        val FACTS_MAX_AGE = 7.days
        val LIMITS_MAX_AGE = 1.hours
        val DRIFT_RESYNC_SPACING = 24.hours
    }
}
