// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.logger.BLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.Volatile
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Decides when runs happen, one at a time. Triggers that arrive during a run merge into a single follow-up run.
 * Automatic runs wait out the backoff after a failure and keep at least [MIN_SPACING] between them, so they stay
 * inside the server's burst allowance. A run the player asked for skips backoff, but never a wait the server asked for.
 * Timers run only while the app is in the foreground.
 */
@Suppress("LongParameterList")
internal class SyncController(
    private val scope: CoroutineScope,
    private val clock: Clock,
    private val random: Random,
    /** Runs one run for the current account, or returns null when no account is adopted. */
    private val execute: suspend (RunKind) -> RunReport?,
    /** Called with each report before the people waiting for it are released. */
    private val onReport: suspend (RunKind, RunReport) -> Unit,
    private val pendingCount: () -> Int,
    /** The account's generation now. A report from a run of an older one is not this account's and changes nothing. */
    private val epoch: () -> Int = { 0 },
) {
    /**
     * What is wanted. [writeAt] is the debounced time of the last local write, [autoAt] any other automatic trigger.
     */
    private data class Plan(
        val writeAt: Instant? = null,
        val autoAt: Instant? = null,
        val user: Boolean = false,
        val flush: Boolean = false,
        /**
         * Grows when the network came back, so that the loop, which wakes only when the plan changes, looks at its
         * wait again even if the time of the next run did not move: it computed that wait with a backoff that no
         * longer holds.
         */
        val nudge: Int = 0,
    ) {
        val isEmpty get() = writeAt == null && autoAt == null && !user && !flush
    }

    private data class Timing(
        val failures: Int = 0,
        val backoffUntil: Instant? = null,
        val retryAfterUntil: Instant? = null,
        val lastStart: Instant? = null,
        val lastFailure: LibraryFailure? = null,
        val lastForeground: Instant? = null,
        /**
         * Set by a failure to reach the server, and cleared when the network's return shortens the wait, when a run
         * ends well, and when the session ends. It lets the network trigger a retry once per failure, so that a
         * network that flaps cannot start more than one early run for each.
         */
        val reconnectArmed: Boolean = false,
    )

    private class Waiter(
        val kind: RunKind,
        val result: CompletableDeferred<RunReport?>,
    )

    private val plan = MutableStateFlow(Plan())
    private val timing = MutableStateFlow(Timing())
    private val foreground = MutableStateFlow(true)

    /**
     * The default network as the platform last said, and since when it has been usable. They outlive a session, because
     * they describe the device and not the account.
     */
    private val network = MutableStateFlow<NetworkState?>(null)

    @Volatile private var upSince: Instant? = null
    private val waiters = MutableStateFlow<List<Waiter>>(emptyList())
    private val mutableStatus = MutableStateFlow<SyncStatus>(SyncStatus.Idle)

    // The loop, a flush, and a session end each touch these from their own thread.
    @Volatile private var running: Job? = null

    @Volatile private var runningKind: RunKind? = null

    /** Set when a flush cancelled the run in flight, so that the run is put back and not reported as done. */
    @Volatile private var takenOver = false

    /** Counts the resets, so that a run cancelled for a flush is not put back after the session it ran for ended. */
    @Volatile private var resets = 0

    val status: StateFlow<SyncStatus> get() = mutableStatus

    /** The wait the server asked for, if it is still running. */
    fun retryAfterRemaining(): Duration? =
        timing.value.retryAfterUntil
            ?.let { it - clock.now() }
            ?.takeIf { it > Duration.ZERO }

    val lastFailure: LibraryFailure? get() = timing.value.lastFailure

    /** How many runs in a row have failed. */
    fun failureCount(): Int = timing.value.failures

    /** Whether automatic runs are being held back by a failure's backoff. */
    fun backoffActive(): Boolean = timing.value.backoffUntil?.let { it > clock.now() } == true

    fun start() {
        scope.launch { loop() }
    }

    /** An account was adopted: run at once. [retryAt] is a wait the server asked for before the app was closed. */
    fun adopted(retryAt: Instant?) {
        timing.value = Timing(retryAfterUntil = retryAt?.takeIf { it > clock.now() })
        mutableStatus.value = SyncStatus.Idle
        plan.update { it.copy(autoAt = clock.now()) }
    }

    fun afterWrite() {
        val due = clock.now() + WRITE_DEBOUNCE
        plan.update { it.copy(writeAt = due) }
    }

    fun foregrounded() {
        foreground.value = true
        val now = clock.now()
        val last = timing.value.lastForeground
        if (last != null && now - last < FOREGROUND_THROTTLE) return
        timing.update { it.copy(lastForeground = now) }
        plan.update { it.copy(autoAt = it.autoAt ?: now) }
    }

    fun backgrounded() {
        foreground.value = false
    }

    /**
     * The platform's word on the default network. It never gates a run. When the network is usable and the last run
     * failed to reach the server, the wait for the backoff is cut to a retry in one to three seconds, once per failure,
     * and the run still keeps [MIN_SPACING] and a wait the server asked for. A network that came back while a run was
     * still failing is acted on when that run's failure is handled, because a run in flight cannot be moved.
     */
    fun networkChanged(state: NetworkState) {
        val now = clock.now()
        val before = network.value
        network.value = state
        if (!state.usable) return
        if (before?.usable != true || before.identity != state.identity) upSince = now
        val current = timing.value
        if (current.reconnectArmed && current.lastFailure == LibraryFailure.Network && running?.isActive != true) {
            retryNow(now)
        }
    }

    /**
     * Cuts the wait of a failure that did not reach the server to a retry soon. The failures keep counting, so a retry
     * that fails again waits longer, and a wait the server asked for stays. The plan changes, because the loop looks at
     * its wait again only when the plan does.
     */
    private fun retryNow(now: Instant) {
        val soon =
            now + random.nextLong(RECONNECT_MIN.inWholeMilliseconds, RECONNECT_MAX.inWholeMilliseconds + 1).milliseconds
        timing.update { it.copy(backoffUntil = null, reconnectArmed = false) }
        plan.update { it.copy(autoAt = listOfNotNull(it.autoAt, soon).min(), nudge = it.nudge + 1) }
    }

    /** Asks for a run of [kind] and waits for the run that satisfies it. Null: the session ended or none is adopted. */
    suspend fun request(kind: RunKind): RunReport? {
        val waiter = Waiter(kind, CompletableDeferred())
        waiters.update { it + waiter }
        val now = clock.now()
        plan.update {
            when (kind) {
                RunKind.Auto -> it.copy(autoAt = it.autoAt ?: now)
                RunKind.User -> it.copy(user = true)
                RunKind.Flush -> it.copy(flush = true)
            }
        }
        if (kind == RunKind.Flush) takeOver()
        return waiter.result.await()
    }

    /**
     * A flush has a few seconds, so it does not wait behind a run that may take a minute. The run in flight is
     * cancelled, which lets it finish the step it is committing, and [runOnce] puts back what it set out to do. A run
     * whose job has ended is left alone: it has its report, which [runOnce] is about to read.
     *
     * Residuals, judged too unlikely to be worth a lock: the epoch check before [handle] and [handle] itself are not
     * one step, so an account switch between them can still let the old account's report move the new one's timing.
     */
    private fun takeOver(): Job? {
        val job = running ?: return null
        if (runningKind == RunKind.Flush || !job.isActive) return null
        takenOver = true
        job.cancel()
        return job
    }

    /** Stops the run in flight as a flush does, and returns once it has handed over what it committed. */
    suspend fun stopRun() {
        takeOver()?.join()
    }

    /** The session ended: forget the plan and release everybody waiting. Does not suspend. */
    fun reset() {
        resets += 1
        plan.value = Plan()
        timing.value = Timing()
        mutableStatus.value = SyncStatus.Idle
        waiters.getAndClear().forEach { it.result.complete(null) }
        running?.cancel()
    }

    /** The run in flight, cancelled, so the caller can wait until it has finished its last commit. */
    fun cancelRun(): Job? = running?.also { it.cancel() }

    private suspend fun loop() {
        while (true) {
            val wanted = plan.filterNotNull().first { !it.isEmpty }
            val delayFor = waitFor(wanted)
            if (delayFor == null) {
                // The app is in the background: nothing runs until it comes back or something changes.
                combine(plan, foreground) { p, f -> p to f }.first { (p, f) -> p != wanted || f }
                continue
            }
            if (delayFor > Duration.ZERO) {
                val changed =
                    withTimeoutOrNull(delayFor) {
                        combine(plan, foreground) { p, f -> p to f }.first { (p, f) ->
                            p !=
                                wanted ||
                                !f
                        }
                    }
                if (changed != null) continue
            }
            try {
                runOnce()
            } catch (error: CancellationException) {
                throw error
            } catch (
                @Suppress("TooGenericExceptionCaught") error: Exception,
            ) {
                // The loop outlives any one run. Only the class is logged.
                BLogger.warning(message = "A library sync step failed: ${error::class.simpleName}")
            }
        }
    }

    /** How long until the wanted run may start, or null while it may not because the app is in the background. */
    private fun waitFor(wanted: Plan): Duration? {
        val now = clock.now()
        val state = timing.value
        if (wanted.flush) return Duration.ZERO
        if (wanted.user) return maxOf(Duration.ZERO, (state.retryAfterUntil ?: now) - now)
        if (!foreground.value) return null
        val due = listOfNotNull(wanted.writeAt, wanted.autoAt).min()
        val earliest =
            listOfNotNull(due, state.lastStart?.plus(MIN_SPACING), state.backoffUntil, state.retryAfterUntil).max()
        return maxOf(Duration.ZERO, earliest - now)
    }

    private suspend fun runOnce() {
        val wanted = plan.value
        val kind =
            when {
                wanted.flush -> RunKind.Flush
                wanted.user -> RunKind.User
                else -> RunKind.Auto
            }
        plan.update {
            when (kind) {
                RunKind.Flush -> it.copy(flush = false)
                RunKind.User -> it.copy(user = false, writeAt = null, autoAt = null)
                RunKind.Auto -> it.copy(writeAt = null, autoAt = null)
            }
        }
        val mine = waiters.takeWhere { it.kind == kind || (kind == RunKind.User && it.kind == RunKind.Auto) }
        timing.update { it.copy(lastStart = clock.now()) }
        mutableStatus.value = SyncStatus.Syncing
        val resetsBefore = resets
        var report: RunReport? = null
        var putBack = false
        try {
            takenOver = false
            val job = scope.launch { report = execute(kind) }
            running = job
            runningKind = kind
            job.join()
            val finished = report
            // A run a flush cancelled before it reported waits for the next run, with whoever waited for it. A run
            // that reported keeps its report, and so does one whose session ended.
            val cancelledForFlush = takenOver && finished == null && kind != RunKind.Flush
            if (cancelledForFlush && resets == resetsBefore) {
                putBack = true
                restore(wanted, kind, mine)
            } else if (finished != null) {
                if (finished.epoch == epoch()) handle(kind, finished) else mutableStatus.value = SyncStatus.Idle
                onReport(kind, finished)
            } else {
                mutableStatus.value = SyncStatus.Idle
            }
        } finally {
            running = null
            runningKind = null
            takenOver = false
            if (!putBack) mine.forEach { it.result.complete(report) }
        }
    }

    /** Puts back the plan and the waiters of a run a flush cancelled, so that the next run does what it set out to. */
    private fun restore(
        wanted: Plan,
        kind: RunKind,
        mine: List<Waiter>,
    ) {
        plan.update {
            it.copy(
                writeAt = it.writeAt ?: wanted.writeAt,
                autoAt = it.autoAt ?: wanted.autoAt ?: clock.now(),
                user = it.user || (kind == RunKind.User && wanted.user),
            )
        }
        waiters.update { mine + it }
        mutableStatus.value = SyncStatus.Idle
    }

    private fun handle(
        kind: RunKind,
        report: RunReport,
    ) {
        val now = clock.now()
        // A run that hit its time bound counts as a failure to reach the server, so that backoff grows.
        val outcome =
            if (report.outcome == RunOutcome.TimedOut) {
                RunOutcome.Failed(LibraryFailure.Network, null)
            } else {
                report.outcome
            }
        when (outcome) {
            RunOutcome.Finished, RunOutcome.Interrupted -> {
                timing.update {
                    it.copy(
                        failures = 0,
                        backoffUntil = null,
                        retryAfterUntil = null,
                        lastFailure = null,
                        reconnectArmed = false,
                    )
                }
                mutableStatus.value = SyncStatus.Idle
                // A run that stopped at its time bound has more to do, and the spacing keeps the follow-up apart.
                if (report.moreWork || outcome == RunOutcome.Interrupted) {
                    plan.update { it.copy(autoAt = it.autoAt ?: now) }
                }
                // A change that was put off tries again when its own backoff ends.
                report.nextAttemptAt?.let { at ->
                    val retry = Instant.fromEpochMilliseconds(at)
                    plan.update { it.copy(autoAt = it.autoAt ?: retry) }
                }
            }
            is RunOutcome.Failed -> {
                val failures = timing.value.failures + 1
                val backoff = SyncBackoff.delay(failures, random)
                val wait = maxOf(outcome.retryAfter ?: Duration.ZERO, backoff)
                timing.update {
                    it.copy(
                        failures = failures,
                        backoffUntil = now + wait,
                        retryAfterUntil = outcome.retryAfter?.let { after -> now + after },
                        lastFailure = outcome.failure,
                        // A server that answered badly keeps its backoff, so only an unreached one is armed. A server
                        // failure after an unreached one leaves it as it was: the last failure decides at the trigger.
                        reconnectArmed = if (outcome.failure == LibraryFailure.Network) true else it.reconnectArmed,
                    )
                }
                mutableStatus.value =
                    if (outcome.failure == LibraryFailure.Network) {
                        SyncStatus.Offline(pendingCount())
                    } else {
                        SyncStatus.Failed(outcome.failure, pendingCount())
                    }
                // Retry while the app is open. A player-made run does not schedule more of itself.
                if (kind != RunKind.Flush) plan.update { it.copy(autoAt = now + wait) }
                // The network came back while this run was failing: it is the retry's cue, and it cannot come again.
                val returned = network.value?.usable == true && upSince?.let { it > startedAt(now) } == true
                if (outcome.failure == LibraryFailure.Network && returned) retryNow(now)
            }
            RunOutcome.SessionEnded -> mutableStatus.value = SyncStatus.Idle
            RunOutcome.TimedOut -> error("A time bound is handled as a failure above")
        }
    }

    private fun MutableStateFlow<List<Waiter>>.getAndClear(): List<Waiter> {
        var taken = emptyList<Waiter>()
        update { current ->
            taken = current
            emptyList()
        }
        return taken
    }

    private fun MutableStateFlow<List<Waiter>>.takeWhere(predicate: (Waiter) -> Boolean): List<Waiter> {
        var taken = emptyList<Waiter>()
        update { current ->
            taken = current.filter(predicate)
            current - taken.toSet()
        }
        return taken
    }

    /** When the run that is being handled started: the network that returned after that returned during the run. */
    private fun startedAt(fallback: Instant): Instant = timing.value.lastStart ?: fallback

    companion object {
        val RECONNECT_MIN = 1.seconds
        val RECONNECT_MAX = 3.seconds
        val WRITE_DEBOUNCE = 2.seconds
        val MIN_SPACING = 6.seconds
        val FOREGROUND_THROTTLE = 60.seconds
    }
}
