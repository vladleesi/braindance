// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What is sent is what the review shows, whatever was looked at before: picked games, a file or a pasted list. */
internal class ImportSourceTest : ImportFixture() {
    @Test
    fun picksAreSavedAsPickedAfterAListWasLookedAt() =
        test {
            open()
            pick(1..3)
            take("paste", listOf(row(4), row(5)))
            backToTheStart()

            review(LibraryStatus.Completed)
            assertEquals(listOf(1, 2, 3), state.rows.map { it.game.id })
            press()

            val batch = server.sent.single()
            assertEquals("picks", batch.source)
            assertEquals("fill", batch.mode)
            assertEquals(listOf(1L, 2L, 3L), batch.ids)
            assertEquals(List(3) { "completed" }, batch.statuses)
        }

    @Test
    fun aListAfterAFileSetToReplaceWritesOverNothingWhenTheLibraryCannotBeChecked() =
        test {
            open()
            server.library(ANN)[1] = "completed"
            server.library(ANN)[2] = "wishlist"
            take("file", listOf(row(1).copy(hours = 5.0)))
            import.listSteps.replaceExisting(true)
            backToTheStart()

            server.standingsFail = true
            take("paste", listOf(row(1), row(2)))
            import.change(1, LibraryStatus.Dropped)
            press()

            assertEquals("fill", server.sent.single().mode)
            assertEquals("completed", server.library(ANN)[1])
            assertEquals("wishlist", server.library(ANN)[2])
        }

    @Test
    fun aListAfterAFileSetToReplaceIsNotSetToReplace() =
        test {
            open()
            server.library(ANN)[1] = "completed"
            take("file", listOf(row(1).copy(hours = 5.0)))
            import.listSteps.replaceExisting(true)
            backToTheStart()

            take("paste", listOf(row(1).copy(hours = 1.0), row(2)))
            assertFalse(state.replacing)
            press()

            assertEquals("fill", server.sent.single().mode)
            assertEquals(listOf(2L), server.sent.single().ids)
        }

    /** The review says then that games of the library stay as they are. */
    @Test
    fun aFileSetToReplaceWritesOverNothingOnceItsLibraryCheckFails() =
        test {
            open()
            server.library(ANN)[1] = "completed"
            take("file", listOf(row(1).copy(hours = 5.0), row(2, title = "Twin 2")))
            import.listSteps.leaveRest()
            import.next()
            advanceUntilIdle()
            import.listSteps.replaceExisting(true)
            import.back()

            server.standingsFail = true
            import.next()
            advanceUntilIdle()
            assertFalse(state.replacing)
            press()

            assertEquals("fill", server.sent.single().mode)
            assertEquals("completed", server.library(ANN)[1])
        }

    /** Such a row shows the library's status and offers no other, so nothing shows what was chosen before. */
    @Test
    fun aGameThatEnteredTheLibraryIsWrittenOverWithWhatTheFileSays() =
        test {
            open()
            take("file", listOf(row(1)))
            import.change(1, LibraryStatus.Dropped)
            backToTheStart()

            server.library(ANN)[1] = "playing"
            take("file", listOf(row(1, status = LibraryStatus.Completed).copy(statusFromFile = true)))
            import.listSteps.replaceExisting(true)
            assertEquals(ImportRowKind.Owned, state.rows.single().kind)
            press()

            assertEquals(listOf("completed"), server.sent.single().statuses)
        }

    /** A game on the wishlist may be kept there, and that choice shows on its row. */
    @Test
    fun aWishlistChoiceThatShowsIsSentWhenTheGameIsWrittenOver() =
        test {
            open()
            server.library(ANN)[1] = "wishlist"
            take("file", listOf(row(1, status = LibraryStatus.Completed).copy(statusFromFile = true)))
            import.change(1, LibraryStatus.Wishlist)
            import.listSteps.replaceExisting(true)
            assertEquals(listOf(ImportRowKind.Owned to LibraryStatus.Wishlist), shown())
            press()

            assertEquals("replace", server.sent.single().mode)
            assertEquals(listOf("wishlist"), server.sent.single().statuses)
        }

    /** The page shows the choice beside the games, also while they are looked up again. */
    @Test
    fun aWriteOverChoiceShowsAsItIsWhileTheReviewIsCheckedAgain() =
        test {
            open()
            server.library(ANN)[1] = "completed"
            take("file", listOf(row(1).copy(hours = 5.0)))
            import.listSteps.replaceExisting(true)

            val gate = CompletableDeferred<Unit>()
            server.standingsGate = gate
            import.refresh()
            runCurrent()
            assertTrue(state.checking)
            assertTrue(state.replacing)

            gate.complete(Unit)
            advanceUntilIdle()
            assertTrue(state.replacing)
        }

    @Test
    fun whatWasChosenForTheGamesOfOneSourceIsNotTakenForAnother() =
        test {
            open()
            take("paste", listOf(row(1), row(2)))
            import.change(1, null)
            import.change(2, LibraryStatus.Dropped)
            backToTheStart()

            pick(1..2)
            review(LibraryStatus.Completed)
            assertEquals(List(2) { ImportRowKind.Add to LibraryStatus.Completed }, shown())

            import.change(1, null)
            backToTheStart()
            take("file", listOf(row(1), row(2)))
            assertEquals(List(2) { ImportRowKind.Add to LibraryStatus.Backlog }, shown())
        }

    /**
     * Random orders of the steps, each from its own seed, against a plain account of what the player did: the source
     * of the review, the choices made for its games, and whether its file was set to replace. A failure names its seed
     * and its steps. Several tests share the seeds, as a test in the browser has two seconds.
     */
    private fun walkAll(seeds: IntRange) =
        test {
            open()
            for (seed in seeds) Walk(seed).run { goThrough() }
        }

    @Test
    fun whatIsSentIsWhatTheReviewShowsInAnyOrderOfSteps() = walkAll(1..30)

    @Test
    fun whatIsSentIsWhatTheReviewShowsInAnyOrderOfStepsFromSeed31() = walkAll(31..60)

    @Test
    fun whatIsSentIsWhatTheReviewShowsInAnyOrderOfStepsFromSeed61() = walkAll(61..90)

    @Test
    fun whatIsSentIsWhatTheReviewShowsInAnyOrderOfStepsFromSeed91() = walkAll(91..120)

    private inner class Walk(
        private val seed: Int,
    ) {
        private val random = Random(seed)
        private val steps = mutableListOf<String>()
        private val chosen = HashMap<Int, LibraryStatus?>()
        private var chosenFor = "picks"
        private var listSource = ""
        private var isReplacing = false

        private val named get() = "seed $seed after $steps"

        fun TestScope.goThrough() {
            server.standingsFail = false
            server.library(ANN).clear()
            server.library(ANN)[1] = "completed"
            server.library(ANN)[2] = "wishlist"
            repeat(STEPS) {
                if (state.step == ImportStep.Done) return@repeat
                val before = state.step
                act()
                advanceUntilIdle()
                if (state.step == ImportStep.Review) {
                    if (before != ImportStep.Review) entered(before)
                    checkShown()
                }
            }
            server.standingsFail = false
            import.leave()
            advanceUntilIdle()
        }

        private fun TestScope.act() {
            if (random.nextInt(ELSEWHERE_ONE_IN) == 0) {
                // Another device adds a game to the collection, or takes one out.
                val game = random.nextInt(1, GAMES + 1).toLong()
                if (server.library(ANN).remove(game) == null) server.library(ANN)[game] = "completed"
                steps += "elsewhere $game"
            }
            if (random.nextInt(FAIL_ONE_IN) == 0) {
                server.standingsFail = !server.standingsFail
                steps += if (server.standingsFail) "checks fail" else "checks work"
            }
            when (state.step) {
                ImportStep.Platform ->
                    either(
                        "tile" to { import.choosePlatform(ImportPlatform.PlayStation) },
                        "paste" to { import.listSteps.openSource(ImportStep.Paste) },
                        "file" to { import.listSteps.openSource(ImportStep.File) },
                    )
                ImportStep.Pick ->
                    either(
                        "pick" to { toggle() },
                        "pick" to { toggle() },
                        "next" to { import.next() },
                        "next" to { import.next() },
                        "paste" to { import.listSteps.openSource(ImportStep.Paste) },
                        "file" to { import.listSteps.openSource(ImportStep.File) },
                        "back" to { import.back() },
                    )
                ImportStep.File -> either("rows" to { takeRows("file") }, "back" to { import.back() })
                ImportStep.Paste -> either("rows" to { takeRows("paste") }, "back" to { import.back() })
                ImportStep.Questions -> either("rows" to { takeRows(listSource) }, "back" to { import.back() })
                ImportStep.Where ->
                    either(
                        "answer" to { import.answer(LibraryStatus.entries.random(random)) },
                        "next" to { import.next() },
                        "back" to { import.back() },
                    )
                ImportStep.Match ->
                    either(
                        "leave rest" to { import.listSteps.leaveRest() },
                        "next" to { import.next() },
                        "back" to { import.back() },
                    )
                ImportStep.Review ->
                    either(
                        "change" to { change() },
                        "change" to { change() },
                        "change" to { change() },
                        "put back" to { putBack() },
                        "replace" to { replace(true) },
                        "replace" to { replace(true) },
                        "keep" to { replace(false) },
                        "refresh" to { import.refresh() },
                        "back" to { import.back() },
                        "back" to { import.back() },
                        "import" to { import() },
                    )
                else -> either("back" to { import.back() })
            }
        }

        private fun either(vararg actions: Pair<String, () -> Unit>) {
            val (name, action) = actions.random(random)
            steps += name
            action()
        }

        private fun toggle() {
            val id = random.nextInt(1, GAMES + 1)
            chosen.remove(id)
            import.toggle(id)
        }

        private fun TestScope.takeRows(source: String) {
            val rows =
                (1..GAMES).filter { random.nextBoolean() }.ifEmpty { listOf(random.nextInt(1, GAMES + 1)) }.map {
                    val title = if (random.nextInt(TWIN_ONE_IN) == 0) "Twin $it" else "Game $it"
                    row(it, title, status = LibraryStatus.entries.random(random))
                        .copy(hours = if (random.nextBoolean()) 2.0 else null)
                }
            if (state.step != ImportStep.Questions) {
                import.listSteps.keepText(true)
                import.listSteps.askAboutText()
            }
            startsFrom(source)
            listSource = source
            isReplacing = false
            assertTrue(import.listSteps.useRows(source, rows, isNewInput = false), named)
        }

        private fun change() {
            val game =
                state.rows
                    .randomOrNull(random)
                    ?.game
                    ?.id ?: return
            val status = if (random.nextBoolean()) null else LibraryStatus.entries.random(random)
            chosen[game] = status
            import.change(game, status)
        }

        private fun putBack() {
            val game =
                state.rows
                    .randomOrNull(random)
                    ?.game
                    ?.id ?: return
            chosen.remove(game)
            import.putBack(game)
        }

        private fun replace(isAsked: Boolean) {
            // The page offers the choice on the review of a file only.
            if (chosenFor != "file") return
            isReplacing = isAsked
            import.listSteps.replaceExisting(isAsked)
        }

        /** A review of another source starts without the choices made for this one's games. */
        private fun startsFrom(source: String) {
            if (source != chosenFor) chosen.clear()
            chosenFor = source
        }

        private fun entered(from: ImportStep) {
            if (from == ImportStep.Where) {
                startsFrom("picks")
                isReplacing = false
            } else {
                chosen.keys.retainAll(state.rows.map { it.game.id }.toSet())
            }
        }

        private fun checkShown() {
            val isPicks = chosenFor == "picks"
            if (isPicks) assertEquals(state.picks.map { it.id }, state.rows.map { it.game.id }, named)
            assertEquals(isReplacing && isChecked(), state.replacing, named)
            for (row in state.rows) {
                assertEquals(isPicks, row.imported == null, named)
                val held = state.standings[row.game.id] is GameStanding.InCollection
                val isLeftOut = row.game.id in chosen && chosen[row.game.id] == null
                assertEquals(isLeftOut, row.kind == ImportRowKind.LeftOut, named)
                if (held || isLeftOut) continue
                val own = row.imported?.status ?: state.status
                assertEquals(chosen[row.game.id] ?: own, row.status, named)
            }
        }

        /** Whether the review could say where every one of its games stands. */
        private fun isChecked() = state.rows.all { it.game.id in state.standings }

        private fun TestScope.import() {
            val rows = state.rows
            val isWritingOver = isReplacing && isChecked()
            val expected =
                rows.filter {
                    it.kind == ImportRowKind.Add ||
                        (isWritingOver && it.kind == ImportRowKind.Owned && it.imported?.bringsSomething == true)
                }
            // A run keeps the choice only when it writes over a game. A press that starts none leaves it alone.
            val isAsking = expected.any { it.kind == ImportRowKind.Owned }
            if (!state.checking && expected.isNotEmpty()) isReplacing = isAsking
            val before = server.sent.size
            import.startImport()
            advanceUntilIdle()
            val batches = server.sent.drop(before)
            assertEquals(expected.map { it.game.id.toLong() }, batches.flatMap { it.ids }, named)
            val batch = batches.firstOrNull() ?: return
            assertEquals(chosenFor, batch.source, named)
            assertEquals(if (isAsking) "replace" else "fill", batch.mode, named)
            val statuses =
                expected.map {
                    // A game of the collection takes what the file says, not the status its row shows. It offers no
                    // other, so a choice made before it got there is not sent.
                    val isHeld = state.standings[it.game.id] is GameStanding.InCollection
                    (if (isHeld) it.imported?.status else it.status)?.apiName
                }
            assertEquals(statuses, batch.statuses, named)
        }
    }

    /** Takes [rows] as a file's or a pasted list's, from the platforms or the picker. */
    private fun TestScope.take(
        source: String,
        rows: List<ImportedRow>,
    ) {
        import.listSteps.openSource(if (source == "file") ImportStep.File else ImportStep.Paste)
        import.listSteps.keepText(true)
        import.listSteps.askAboutText()
        import.listSteps.useRows(source, rows, isNewInput = false)
        advanceUntilIdle()
    }

    /** "Back" as often as it takes to get to the picker, or to the platforms when nothing was picked. */
    private fun TestScope.backToTheStart() {
        while (state.step != ImportStep.Pick && state.step != ImportStep.Platform) {
            import.back()
            advanceUntilIdle()
        }
    }

    private fun TestScope.press() {
        import.startImport()
        advanceUntilIdle()
    }

    private fun shown() = state.rows.map { it.kind to it.status }

    private companion object {
        const val STEPS = 40
        const val GAMES = 4
        const val FAIL_ONE_IN = 12
        const val ELSEWHERE_ONE_IN = 15
        const val TWIN_ONE_IN = 5
    }
}
