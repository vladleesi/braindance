// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryLimits
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/**
 * What the device does with every kind of answer to every kind of change, for the answer to the newest intent (U) and
 * for an intent that was merged after the request went out (N, and Nr when that intent removes the thing). Each case
 * is named by its cell in the decision table of the sync (T2). It sets up the two sides, makes the change, lets the
 * server answer as the cell says, and checks what the player sees (E), what the device holds of the server (S), the
 * change that waits (P as revision, mark, attempts), the notice, and how many answers said too little (u).
 *
 * The answers are the server's own where the fake can compute them, and otherwise the fake's contract-break helpers:
 * `A0` and `I0` are answers without state. The real server gives `I0` for a removal of what it has no row for, for a
 * set or a game added to a list that a pruned deletion beats (the change said `known`), and never `A0`, so that
 * nothing is applied.
 */
class SyncDecisionTableTest {
    private enum class Answer { Honest, IgnoredWithState, IgnoredNoState, AppliedNoState, Missing, Unknown, Deferred }

    private class Cell(
        val name: String,
        val kind: Kind,
        val answer: Answer,
        val error: String? = null,
        /** Null: the answer is for the newest change. */
        val newer: Newer? = null,
        val expected: String,
        /** The device's shadow says the server holds the game on the list, as when another device removed it since. */
        val staleShadow: Boolean = false,
    )

    private enum class Newer { Edit, Removal }

    private enum class Kind { Set, Remove, ListCreate, ListDelete, ItemAdd, ItemRemove }

    private val listId = LIST_A

    private suspend fun Harness.prepare(kind: Kind) {
        when (kind) {
            Kind.Remove -> backend.serverSetStatus(5, "playing")
            Kind.ListDelete -> backend.serverCreateList(listId, "Old")
            Kind.ItemAdd -> backend.serverCreateList(listId, "L")
            Kind.ItemRemove -> {
                backend.serverCreateList(listId, "L")
                backend.serverAddToList(listId, 5)
            }
            Kind.Set, Kind.ListCreate -> Unit
        }
        backend.limits = LibraryLimits(games = 5000, lists = 50, gamesPerList = 1000, listGamesTotal = 5000)
        signInAndSync()
        repository.readGame(5)
    }

    private fun Harness.change(kind: Kind) {
        when (kind) {
            Kind.Set -> repository.setStatus(5, LibraryStatus.Playing)
            Kind.Remove -> repository.removeFromCollection(5)
            Kind.ListCreate -> repository.createList("New", null)
            Kind.ListDelete -> repository.deleteList(listId)
            Kind.ItemAdd -> repository.setOnList(listId, 5, true)
            Kind.ItemRemove -> repository.setOnList(listId, 5, false)
        }
    }

    private fun Harness.newer(
        kind: Kind,
        newer: Newer,
        createdList: String?,
    ) {
        when (kind) {
            Kind.Set, Kind.Remove -> repository.setStatus(5, LibraryStatus.Completed)
            Kind.ListCreate ->
                if (newer == Newer.Removal) {
                    repository.deleteList(checkNotNull(createdList))
                } else {
                    repository.editList(checkNotNull(createdList), "Renamed", null)
                }
            Kind.ItemAdd -> repository.setOnList(listId, 5, false)
            Kind.ItemRemove -> repository.setOnList(listId, 5, true)
            Kind.ListDelete -> error("Nothing can merge after a list delete")
        }
    }

    private fun Harness.answerFor(
        answer: Answer,
        error: String?,
    ) {
        val first = { backend.count("POST sync") == 1 }
        when {
            error != null -> backend.outcome = { if (first()) "rejected" to error else null }
            answer == Answer.Deferred -> backend.outcome = { if (first()) "deferred" to null else null }
            answer == Answer.Honest -> Unit
            else -> {
                val breakage =
                    when (answer) {
                        Answer.IgnoredWithState -> Breakage(Breakage.Kind.IgnoredWithState, apply = true)
                        Answer.IgnoredNoState -> Breakage(Breakage.Kind.IgnoredWithoutState, apply = false)
                        Answer.AppliedNoState -> Breakage(Breakage.Kind.AppliedWithoutState, apply = false)
                        Answer.Missing -> Breakage(Breakage.Kind.MissingResult, apply = false)
                        else -> Breakage(Breakage.Kind.UnknownOutcome, apply = false)
                    }
                backend.breakage = { if (first()) breakage else null }
            }
        }
    }

    private suspend fun Harness.view(
        kind: Kind,
        key: String,
    ): String {
        val unmatched = reports.sumOf { it.second.unmatched }
        val notice = failure()?.let { it::class.simpleName } ?: "none"

        fun pendingText(row: PendingRow?) =
            row?.let { "r${it.revision}/m${it.sentRevision ?: "-"}/a${it.attempts}" } ?: "none"
        return when (kind) {
            Kind.Set, Kind.Remove -> {
                val row = entry(5)
                "E=${row?.status ?: "absent"} S=${row?.serverStatus ?: "absent"} " +
                    "P=${pendingText(pendingFor(KIND_ENTRY, "5"))} N=$notice u=$unmatched"
            }
            Kind.ListCreate, Kind.ListDelete -> {
                val row = list(key)
                val shown = row?.let { if (it.present) it.name else "hidden:${it.name}" } ?: "none"
                "E=$shown S=${row?.serverName ?: "none"} " +
                    "P=${pendingText(pendingFor(KIND_LIST, key))} N=$notice u=$unmatched"
            }
            Kind.ItemAdd, Kind.ItemRemove -> {
                val row = item(listId, 5)
                val shown = row?.let { if (it.present) "present" else "absent" } ?: "none"
                val shadow = row?.let { if (it.serverPresent) "present" else "absent" } ?: "none"
                "E=$shown S=$shadow P=${pendingText(pendingFor(KIND_LIST_ITEM, "$listId/5"))} N=$notice u=$unmatched"
            }
        }
    }

    private fun run(cell: Cell) =
        harnessTest { harness ->
            harness.prepare(cell.kind)
            harness.answerFor(cell.answer, cell.error)
            val release = harness.hold("POST sync", 1)
            val second =
                CompletableDeferred<Unit>().also { held ->
                    val before = harness.backend.gate
                    harness.backend.gate = { route, index ->
                        before(route, index)
                        if (route == "POST sync" && index == 2) held.await()
                    }
                }
            harness.change(cell.kind)
            harness.settle()
            if (cell.staleShadow) {
                harness.inspect { db, _, _ ->
                    val row = checkNotNull(db.listItems().get(listId, 5))
                    db.listItems().upsert(row.copy(serverPresent = true, serverAddedAt = row.addedAt))
                }
            }
            val created =
                harness.repository.memory.value.summary
                    ?.lists
                    ?.lastOrNull()
                    ?.id
            val key = if (cell.kind == Kind.ListCreate) checkNotNull(created) else listId
            harness.passUntilPosts(1)
            cell.newer?.let { harness.newer(cell.kind, it, created) }
            harness.settle()
            release.complete(Unit)
            harness.pass(4.seconds)
            assertEquals(cell.expected, harness.view(cell.kind, key), cell.name)
            second.complete(Unit)
        }

    private fun cell(
        name: String,
        kind: Kind,
        answer: Answer,
        expected: String,
        error: String? = null,
        newer: Newer? = null,
        staleShadow: Boolean = false,
    ) = Cell(name, kind, answer, error, newer, expected, staleShadow)

    private fun cases(): List<Cell> =
        buildList {
            addAll(entrySetCases())
            addAll(entrySetRefusals())
            addAll(entryRemovalCases())
            addAll(listCreateCases())
            addAll(listCreateRefusals())
            addAll(listDeleteCases())
            addAll(itemAddCases())
            addAll(itemAddRefusals())
            addAll(itemRemoveCases())
        }

    private fun entrySetCases(): List<Cell> =
        listOf(
            // ES, an entry set
            cell("ES A+ U", Kind.Set, Answer.Honest, "E=playing S=playing P=none N=none u=0"),
            cell("ES A+ N", Kind.Set, Answer.Honest, "E=completed S=playing P=r2/m2/a0 N=none u=0", newer = Newer.Edit),
            cell("ES I+ U", Kind.Set, Answer.IgnoredWithState, "E=playing S=playing P=none N=none u=0"),
            cell(
                "ES I+ N",
                Kind.Set,
                Answer.IgnoredWithState,
                "E=completed S=playing P=r2/m2/a0 N=none u=0",
                newer = Newer.Edit,
            ),
            cell("ES A0 U", Kind.Set, Answer.AppliedNoState, "E=playing S=absent P=r1/m1/a1 N=none u=1"),
            cell(
                "ES A0 N",
                Kind.Set,
                Answer.AppliedNoState,
                "E=completed S=absent P=r2/m1/a1 N=none u=1",
                newer = Newer.Edit,
            ),
            // `ignored` with no entry for a set is the server judging a change that said `known` against a deletion it
            // no longer keeps: the game is absent on the server, as for a removal answered the same way.
            cell("ES I0 U", Kind.Set, Answer.IgnoredNoState, "E=absent S=absent P=none N=none u=0"),
            cell(
                "ES I0 N",
                Kind.Set,
                Answer.IgnoredNoState,
                "E=completed S=absent P=r2/m2/a0 N=none u=0",
                newer = Newer.Edit,
            ),
        )

    private fun entrySetRefusals(): List<Cell> =
        listOf(
            cell(
                "ES R:library_full U",
                Kind.Set,
                Answer.Honest,
                "E=absent S=absent P=none N=LibraryFull u=0",
                "library_full",
            ),
            cell(
                "ES R:library_full N",
                Kind.Set,
                Answer.Honest,
                "E=completed S=absent P=r2/m2/a0 N=none u=0",
                "library_full",
                Newer.Edit,
            ),
            cell(
                "ES R:game_not_found U",
                Kind.Set,
                Answer.Honest,
                "E=absent S=absent P=none N=GameNotAddable u=0",
                "game_not_found",
            ),
            cell(
                "ES R:game_not_found N",
                Kind.Set,
                Answer.Honest,
                "E=completed S=absent P=r2/m2/a0 N=none u=0",
                "game_not_found",
                Newer.Edit,
            ),
            cell(
                "ES R:status_required U",
                Kind.Set,
                Answer.Honest,
                "E=absent S=absent P=none N=ChangeNotSaved u=0",
                "status_required",
            ),
            cell(
                "ES R:status_required N",
                Kind.Set,
                Answer.Honest,
                "E=completed S=absent P=r2/m2/a0 N=none u=0",
                "status_required",
                Newer.Edit,
            ),
            cell(
                "ES R:invalid_dates U",
                Kind.Set,
                Answer.Honest,
                "E=absent S=absent P=none N=ChangeNotSaved u=0",
                "invalid_dates",
            ),
            cell(
                "ES R:invalid_dates N",
                Kind.Set,
                Answer.Honest,
                "E=completed S=absent P=r2/m2/a0 N=none u=0",
                "invalid_dates",
                Newer.Edit,
            ),
            cell("ES D U", Kind.Set, Answer.Deferred, "E=playing S=absent P=r1/m-/a1 N=none u=0"),
            cell("ES D N", Kind.Set, Answer.Deferred, "E=completed S=absent P=r2/m-/a1 N=none u=0", newer = Newer.Edit),
            cell("ES X U", Kind.Set, Answer.Missing, "E=playing S=absent P=r1/m1/a1 N=none u=1"),
            cell("ES unknown outcome U", Kind.Set, Answer.Unknown, "E=playing S=absent P=r1/m1/a1 N=none u=1"),
        )

    private fun entryRemovalCases(): List<Cell> =
        listOf(
            // ER, an entry removal
            cell("ER A+ U", Kind.Remove, Answer.Honest, "E=absent S=absent P=none N=none u=0"),
            cell(
                "ER A+ N",
                Kind.Remove,
                Answer.Honest,
                "E=completed S=absent P=r2/m2/a0 N=none u=0",
                newer = Newer.Edit,
            ),
            cell("ER I+ U", Kind.Remove, Answer.IgnoredWithState, "E=absent S=absent P=none N=none u=0"),
            cell(
                "ER I+ N",
                Kind.Remove,
                Answer.IgnoredWithState,
                "E=completed S=absent P=r2/m2/a0 N=none u=0",
                newer = Newer.Edit,
            ),
            cell("ER I0 U", Kind.Remove, Answer.IgnoredNoState, "E=absent S=absent P=none N=none u=0"),
            cell(
                "ER I0 N",
                Kind.Remove,
                Answer.IgnoredNoState,
                "E=completed S=absent P=r2/m2/a0 N=none u=0",
                newer = Newer.Edit,
            ),
            cell("ER A0 U", Kind.Remove, Answer.AppliedNoState, "E=absent S=playing P=r1/m1/a1 N=none u=1"),
            cell("ER D U", Kind.Remove, Answer.Deferred, "E=absent S=playing P=r1/m-/a1 N=none u=0"),
            cell("ER X U", Kind.Remove, Answer.Missing, "E=absent S=playing P=r1/m1/a1 N=none u=1"),
        )

    private fun listCreateCases(): List<Cell> =
        listOf(
            // LC, a list create
            cell("LC A+ U", Kind.ListCreate, Answer.Honest, "E=New S=New P=none N=none u=0"),
            cell(
                "LC A+ N",
                Kind.ListCreate,
                Answer.Honest,
                "E=Renamed S=New P=r2/m2/a0 N=none u=0",
                newer = Newer.Edit,
            ),
            cell(
                "LC A+ Nr",
                Kind.ListCreate,
                Answer.Honest,
                "E=hidden:New S=New P=r2/m2/a0 N=none u=0",
                newer = Newer.Removal,
            ),
            cell("LC I+ U", Kind.ListCreate, Answer.IgnoredWithState, "E=New S=New P=none N=none u=0"),
            cell(
                "LC I+ N",
                Kind.ListCreate,
                Answer.IgnoredWithState,
                "E=Renamed S=New P=r2/m2/a0 N=none u=0",
                newer = Newer.Edit,
            ),
            cell("LC A0 U", Kind.ListCreate, Answer.AppliedNoState, "E=New S=none P=r1/m1/a1 N=none u=1"),
            cell(
                "LC A0 N",
                Kind.ListCreate,
                Answer.AppliedNoState,
                "E=Renamed S=none P=r2/m1/a1 N=none u=1",
                newer = Newer.Edit,
            ),
            cell("LC I0 U", Kind.ListCreate, Answer.IgnoredNoState, "E=New S=none P=r1/m1/a1 N=none u=1"),
            cell(
                "LC I0 N",
                Kind.ListCreate,
                Answer.IgnoredNoState,
                "E=Renamed S=none P=r2/m1/a1 N=none u=1",
                newer = Newer.Edit,
            ),
        )

    private fun listCreateRefusals(): List<Cell> =
        listOf(
            cell(
                "LC R:list_deleted U",
                Kind.ListCreate,
                Answer.Honest,
                "E=none S=none P=none N=ListGone u=0",
                "list_deleted",
            ),
            cell(
                "LC R:list_deleted N",
                Kind.ListCreate,
                Answer.Honest,
                "E=none S=none P=none N=ListGone u=0",
                "list_deleted",
                Newer.Edit,
            ),
            cell(
                "LC R:list_deleted Nr",
                Kind.ListCreate,
                Answer.Honest,
                "E=none S=none P=none N=none u=0",
                "list_deleted",
                Newer.Removal,
            ),
            cell(
                "LC R:list_limit_reached U",
                Kind.ListCreate,
                Answer.Honest,
                "E=none S=none P=none N=ListLimit u=0",
                "list_limit_reached",
            ),
            cell(
                "LC R:list_limit_reached N",
                Kind.ListCreate,
                Answer.Honest,
                "E=none S=none P=none N=ListLimit u=0",
                "list_limit_reached",
                Newer.Edit,
            ),
            cell(
                "LC R:list_limit_reached Nr",
                Kind.ListCreate,
                Answer.Honest,
                "E=none S=none P=none N=none u=0",
                "list_limit_reached",
                Newer.Removal,
            ),
            cell(
                "LC R:invalid_name U",
                Kind.ListCreate,
                Answer.Honest,
                "E=none S=none P=none N=ChangeNotSaved u=0",
                "invalid_name",
            ),
            cell(
                "LC R:invalid_name N",
                Kind.ListCreate,
                Answer.Honest,
                "E=Renamed S=none P=r2/m2/a0 N=none u=0",
                "invalid_name",
                Newer.Edit,
            ),
            cell(
                "LC R:invalid_name Nr",
                Kind.ListCreate,
                Answer.Honest,
                "E=hidden:New S=none P=r2/m2/a0 N=none u=0",
                "invalid_name",
                Newer.Removal,
            ),
            cell("LC X U", Kind.ListCreate, Answer.Missing, "E=New S=none P=r1/m1/a1 N=none u=1"),
        )

    private fun listDeleteCases(): List<Cell> =
        listOf(
            // LD, a list delete: only the newest intent, because nothing can merge after it
            cell("LD A+ U", Kind.ListDelete, Answer.Honest, "E=none S=none P=none N=none u=0"),
            cell("LD I+ U", Kind.ListDelete, Answer.IgnoredWithState, "E=none S=none P=none N=none u=0"),
            cell("LD I0 U", Kind.ListDelete, Answer.IgnoredNoState, "E=none S=none P=none N=none u=0"),
            cell("LD A0 U", Kind.ListDelete, Answer.AppliedNoState, "E=none S=none P=none N=none u=0"),
            cell("LD X U", Kind.ListDelete, Answer.Missing, "E=hidden:Old S=Old P=r1/m1/a1 N=none u=1"),
        )

    private fun itemAddCases(): List<Cell> =
        listOf(
            // IA, a game added to a list
            cell("IA A+ U", Kind.ItemAdd, Answer.Honest, "E=present S=present P=none N=none u=0"),
            cell(
                "IA A+ N",
                Kind.ItemAdd,
                Answer.Honest,
                "E=absent S=present P=r2/m2/a0 N=none u=0",
                newer = Newer.Edit,
            ),
            cell("IA I+ U", Kind.ItemAdd, Answer.IgnoredWithState, "E=present S=present P=none N=none u=0"),
            cell(
                "IA I+ N",
                Kind.ItemAdd,
                Answer.IgnoredWithState,
                "E=absent S=present P=r2/m2/a0 N=none u=0",
                newer = Newer.Edit,
            ),
            cell("IA I0 U", Kind.ItemAdd, Answer.IgnoredNoState, "E=none S=none P=none N=none u=0"),
            cell("IA I0 N", Kind.ItemAdd, Answer.IgnoredNoState, "E=none S=none P=none N=none u=0", newer = Newer.Edit),
            // The shadow still says the game is on the list, so the answer must set it absent before the removal that
            // was merged is compared with it, or the removal is sent and its own `ignored` puts the game back.
            cell(
                "IA I0 N stale present shadow",
                Kind.ItemAdd,
                Answer.IgnoredNoState,
                "E=none S=none P=none N=none u=0",
                newer = Newer.Edit,
                staleShadow = true,
            ),
            cell("IA A0 U", Kind.ItemAdd, Answer.AppliedNoState, "E=present S=absent P=r1/m1/a1 N=none u=1"),
            cell(
                "IA A0 N",
                Kind.ItemAdd,
                Answer.AppliedNoState,
                "E=absent S=absent P=r2/m1/a1 N=none u=1",
                newer = Newer.Edit,
            ),
        )

    private fun itemAddRefusals(): List<Cell> =
        listOf(
            cell(
                "IA R:game_not_found U",
                Kind.ItemAdd,
                Answer.Honest,
                "E=none S=none P=none N=GameNotAddable u=0",
                "game_not_found",
            ),
            cell(
                "IA R:game_not_found N",
                Kind.ItemAdd,
                Answer.Honest,
                "E=none S=none P=none N=none u=0",
                "game_not_found",
                Newer.Edit,
            ),
            cell(
                "IA R:list_not_found U",
                Kind.ItemAdd,
                Answer.Honest,
                "E=none S=none P=none N=ListGone u=0",
                "list_not_found",
            ),
            cell(
                "IA R:list_not_found N",
                Kind.ItemAdd,
                Answer.Honest,
                "E=none S=none P=none N=ListGone u=0",
                "list_not_found",
                Newer.Edit,
            ),
            cell("IA R:list_full U", Kind.ItemAdd, Answer.Honest, "E=none S=none P=none N=ListFull u=0", "list_full"),
            cell(
                "IA R:list_full N",
                Kind.ItemAdd,
                Answer.Honest,
                "E=none S=none P=none N=none u=0",
                "list_full",
                Newer.Edit,
            ),
            cell(
                "IA R:list_items_full U",
                Kind.ItemAdd,
                Answer.Honest,
                "E=none S=none P=none N=ListItemsFull u=0",
                "list_items_full",
            ),
            cell(
                "IA R:list_items_full N",
                Kind.ItemAdd,
                Answer.Honest,
                "E=none S=none P=none N=none u=0",
                "list_items_full",
                Newer.Edit,
            ),
            cell("IA D U", Kind.ItemAdd, Answer.Deferred, "E=present S=absent P=r1/m-/a1 N=none u=0"),
            cell(
                "IA D N",
                Kind.ItemAdd,
                Answer.Deferred,
                "E=absent S=absent P=r2/m-/a1 N=none u=0",
                newer = Newer.Edit,
            ),
            cell("IA X U", Kind.ItemAdd, Answer.Missing, "E=present S=absent P=r1/m1/a1 N=none u=1"),
        )

    private fun itemRemoveCases(): List<Cell> =
        listOf(
            // IR, a game taken off a list
            cell("IR A+ U", Kind.ItemRemove, Answer.Honest, "E=none S=none P=none N=none u=0"),
            cell(
                "IR A+ N",
                Kind.ItemRemove,
                Answer.Honest,
                "E=present S=absent P=r2/m2/a0 N=none u=0",
                newer = Newer.Edit,
            ),
            cell("IR I0 U", Kind.ItemRemove, Answer.IgnoredNoState, "E=present S=present P=none N=none u=0"),
            cell(
                "IR I0 N",
                Kind.ItemRemove,
                Answer.IgnoredNoState,
                "E=present S=present P=none N=none u=0",
                newer = Newer.Edit,
            ),
            cell("IR A0 U", Kind.ItemRemove, Answer.AppliedNoState, "E=absent S=present P=r1/m1/a1 N=none u=1"),
            cell(
                "IR A0 N",
                Kind.ItemRemove,
                Answer.AppliedNoState,
                "E=present S=present P=r2/m1/a1 N=none u=1",
                newer = Newer.Edit,
            ),
            cell(
                "IR R:list_not_found U",
                Kind.ItemRemove,
                Answer.Honest,
                "E=none S=none P=none N=ListGone u=0",
                "list_not_found",
            ),
            cell(
                "IR R:list_not_found N",
                Kind.ItemRemove,
                Answer.Honest,
                "E=none S=none P=none N=ListGone u=0",
                "list_not_found",
                Newer.Edit,
            ),
            cell("IR D U", Kind.ItemRemove, Answer.Deferred, "E=absent S=present P=r1/m-/a1 N=none u=0"),
            cell("IR X U", Kind.ItemRemove, Answer.Missing, "E=absent S=present P=r1/m1/a1 N=none u=1"),
        )

    @Test
    fun everyCellOfTheTableEndsAsItsRowSays() {
        val failures = mutableListOf<String>()
        cases().forEach { cell ->
            try {
                run(cell)
            } catch (error: AssertionError) {
                failures += "${cell.name}: ${error.message}"
            }
        }
        assertEquals(emptyList(), failures)
    }
}
