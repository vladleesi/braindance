// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.api.backendJson
import dev.vladleesi.braindanceapp.data.games.GameItem
import dev.vladleesi.braindanceapp.data.library.ImportMatch
import dev.vladleesi.braindanceapp.data.library.ImportMatchRow
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.OwnedCopy
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ImportedRowsTest {
    @Test
    fun theRowsOfOneGameAreJoinedTheSameInAnyOrder() {
        val playing =
            row(1, status = LibraryStatus.Playing, fromFile = true)
                .copy(hours = 10.1, startedOn = "2020-05-01", ownedCopy = copy("subscription", "game_pass"))
        val finished =
            row(2, status = LibraryStatus.Completed, fromFile = true)
                .copy(hours = 0.2, finishedOn = "2021-02-01", ownedCopy = copy("digital", "steam"))
        val assumed =
            row(3, status = LibraryStatus.Playing, fromFile = false)
                .copy(startedOn = "2019-01-01", ownedCopy = copy("digital", "gog"), allAchievements = true)

        for (order in permutations(listOf(playing, finished, assumed))) {
            val game = games(order).single()

            assertEquals(LibraryStatus.Playing, game.status, "$order")
            assertTrue(game.statusFromFile)
            assertEquals(3, game.plays)
            assertEquals(10.3, game.hours)
            assertEquals("2019-01-01", game.startedOn)
            assertEquals("2021-02-01", game.finishedOn)
            assertEquals("digital", game.ownedCopy?.kind)
            assertEquals(
                setOf("steam", "gog"),
                game.ownedCopy
                    ?.places
                    .orEmpty()
                    .toSet(),
            )
            assertTrue(game.allAchievements)
            assertFalse(game.datesDropped)
        }
    }

    @Test
    fun aStatusOfTheFileGoesBeforeAnAnswerAndThenTheFurthestOne() {
        val rank =
            listOf(
                LibraryStatus.Playing,
                LibraryStatus.Completed,
                LibraryStatus.Paused,
                LibraryStatus.Dropped,
                LibraryStatus.Backlog,
                LibraryStatus.Wishlist,
            )
        for ((further, nearer) in rank.zipWithNext()) {
            val rows = listOf(row(1, status = nearer, fromFile = true), row(2, status = further, fromFile = true))
            assertEquals(further, games(rows).single().status)
        }
        val answered = listOf(row(1, status = LibraryStatus.Playing), row(2, status = LibraryStatus.Wishlist, true))
        assertEquals(LibraryStatus.Wishlist, games(answered).single().status)
    }

    @Test
    fun theLastRowWithAScoreOrPlatformGivesItAndHoursStopAtTheMost() {
        val rows =
            listOf(
                row(1).copy(verdict = "love", platformId = 6, hours = 99_999.0),
                row(2).copy(verdict = "mixed", platformId = 48, hours = 99.0),
                row(3).copy(finishedOn = "2020-01-01"),
            )

        val game = games(rows).single()

        assertEquals("mixed", game.verdict)
        assertEquals(48, game.platformId)
        assertEquals(99_999.9, game.hours)
    }

    @Test
    fun datesThatDoNotFitAfterJoiningBothGo() {
        val rows = listOf(row(1).copy(startedOn = "2022-01-01"), row(2).copy(finishedOn = "2021-01-01"))

        val game = games(rows).single()

        assertNull(game.startedOn)
        assertNull(game.finishedOn)
        assertTrue(game.datesDropped)
    }

    @Test
    fun aNoteThatNoLongerFitsIsLeftOutWhole() {
        val rows =
            listOf(
                row(1).copy(notes = "a".repeat(1_000)),
                row(2).copy(notes = "b".repeat(998)),
                row(3).copy(notes = "c"),
                row(4).copy(notes = "d".repeat(998), noteShortened = true),
            )

        val game = games(rows).single()

        // The second note fills the field to its last character, so neither of the two after it fits.
        assertEquals("a".repeat(1_000) + "\n\n" + "b".repeat(998), game.notes)
        assertTrue(game.notesLeftOut)
        assertTrue(game.noteShortened)
    }

    @Test
    fun rowsThatDifferOnlyInTheirNumberCountOnce() {
        val rows = ImportedRows()
        rows.rows = listOf(row(1).copy(hours = 5.0), row(2).copy(hours = 5.0), row(3).copy(hours = 6.0))
        rows.findAll()

        assertEquals(1, rows.repeated)
        assertEquals(11.0, rows.games().single().hours)
        assertEquals(2, rows.games().single().plays)
    }

    @Test
    fun eachTitleIsAskedOnceAndRowsWithAGameNumberGoFirst() {
        val rows = ImportedRows()
        rows.rows =
            listOf(
                row(1, title = "Celeste"),
                row(2, title = "CELESTE"),
                row(3, title = "Hades", gameId = 7),
                row(4, title = null, gameId = 8),
            )

        assertContentEquals(
            listOf(ImportMatchRow(7, "Hades"), ImportMatchRow(8), ImportMatchRow(title = "Celeste")),
            rows.toAsk(),
        )
        assertEquals(0 to 3, rows.progress())
    }

    @Test
    fun aGameNumberThatDidNotSettleIsFollowedByTheTitle() {
        val rows = ImportedRows()
        rows.rows = listOf(row(1, title = "Hades", gameId = 7), row(2, title = null, gameId = 8))

        rows.answered(rows.toAsk(), listOf(match(ImportMatch.NOT_FOUND), match(ImportMatch.NOT_FOUND)))

        assertEquals(listOf(ImportMatchRow(title = "Hades")), rows.toAsk())
        rows.answered(rows.toAsk(), listOf(match(ImportMatch.MATCHED, 9)))
        assertEquals(listOf(9), rows.games().map { it.game.id })
        assertEquals(listOf(2), rows.questions().map { it.row })
    }

    @Test
    fun aTitleThatFindsNothingKeepsTheChoiceTheNumberGave() {
        val rows = ImportedRows()
        rows.rows = listOf(row(1, title = "Hades", gameId = 7))
        rows.answered(rows.toAsk(), listOf(match(ImportMatch.CHOOSE, 7)))

        rows.answered(rows.toAsk(), listOf(match(ImportMatch.NOT_FOUND)))

        assertEquals(
            listOf(7),
            rows
                .questions()
                .single()
                .games
                .map { it.id },
        )
        assertTrue(rows.toAsk().isEmpty())
    }

    @Test
    fun anAnswerThatNamesNoGameIsNoAnswerAndIsAskedAgainOnlyOnRequest() {
        val rows = ImportedRows()
        rows.rows = listOf(row(1, title = "One"), row(2, title = "Two"), row(3, title = "Three"))

        rows.answered(
            rows.toAsk(),
            listOf(match(ImportMatch.MATCHED), match("something_new", 4), match(ImportMatch.UNAVAILABLE)),
        )

        assertEquals(List(3) { ImportMatch.UNAVAILABLE }, rows.questions().map { it.result })
        assertTrue(rows.toAsk().isEmpty())
        rows.askAgain()
        assertEquals(3, rows.toAsk().size)
        assertEquals(3, rows.questions().size)
        assertEquals(0 to 3, rows.progress())
        rows.giveUpAsking()
        assertTrue(rows.toAsk().isEmpty())
    }

    @Test
    fun theTitlesWithTheMostHoursAreAskedOfThePlayerFirst() {
        val rows = ImportedRows()
        rows.rows =
            listOf(
                row(1, title = "Few").copy(hours = 1.0),
                row(2, title = "None"),
                row(3, title = "Many").copy(hours = 40.0),
                row(4, title = "Other none"),
                row(5, title = "few").copy(hours = 2.0),
            )
        rows.findNothing()

        assertEquals(listOf("Many", "Few", "None", "Other none"), rows.questions().map { it.title })
        assertEquals(listOf(1, 2, 1, 1), rows.questions().map { it.rows })
    }

    @Test
    fun aChoiceCountsForEveryRowOfItsTitleAndTheRestCanBeLeftOut() {
        val rows = ImportedRows()
        rows.rows = listOf(row(1, title = "Prey"), row(2, title = "prey"), row(3, title = "Doom"))
        rows.answered(rows.toAsk(), rows.toAsk().map { match(ImportMatch.CHOOSE, 7, 8) })

        rows.choose(1, card(5))
        rows.leaveRest()

        assertEquals(listOf(5), rows.games().map { it.game.id })
        assertEquals(listOf(false, true), rows.questions().map { it.leftOut })
        assertEquals(listOf(5, null), rows.questions().map { it.choice?.id })
    }

    /** What the player left out is what they saw then, so a title asked again is theirs to decide once more. */
    @Test
    fun aTitleLeftOutAndAskedAgainTakesTheNewAnswer() {
        val rows = ImportedRows()
        rows.rows = listOf(row(1, title = "Prey"))
        rows.answered(rows.toAsk(), listOf(match(ImportMatch.UNAVAILABLE)))
        rows.choose(1, null)

        rows.askAgain()
        rows.answered(rows.toAsk(), listOf(match(ImportMatch.MATCHED, 5)))

        assertEquals(listOf(5), rows.games().map { it.game.id })
        assertTrue(rows.questions().isEmpty())
    }

    @Test
    fun aRowLeftOutByItsNumberTakesAGameItsTitleIsFoundByLater() {
        val rows = ImportedRows()
        rows.rows = listOf(row(1, title = "Prey", gameId = 9))
        rows.answered(rows.toAsk(), listOf(match(ImportMatch.CHOOSE, 5, 6)))
        rows.answered(rows.toAsk(), listOf(match(ImportMatch.UNAVAILABLE)))
        rows.choose(1, null)

        rows.askAgain()
        assertContentEquals(listOf(ImportMatchRow(title = "Prey")), rows.toAsk())
        rows.answered(rows.toAsk(), listOf(match(ImportMatch.MATCHED, 7)))

        assertEquals(listOf(7), rows.games().map { it.game.id })
        assertTrue(rows.questions().isEmpty())
    }

    @Test
    fun aGameTakenForAnotherMovesAllItsRows() {
        val rows = ImportedRows()
        rows.rows = listOf(row(1, title = "Prey"), row(2, title = "Prey 2017"))
        rows.answered(rows.toAsk(), listOf(match(ImportMatch.MATCHED, 5), match(ImportMatch.MATCHED, 5)))

        rows.change(5, card(6))

        assertEquals(listOf(6), rows.games().map { it.game.id })
        assertEquals(2, rows.games().single().plays)
    }

    /** Going back to the questions and on again gives other rows, of which much is kept while they stay. */
    @Test
    fun otherRowsReplaceEverythingWorkedOutFromTheOnesBefore() {
        val rows = ImportedRows()
        rows.rows = listOf(row(1, title = "Prey"), row(2, title = "Prey"))
        rows.findNothing()
        assertEquals(1, rows.repeated)
        assertEquals(listOf(1), rows.questions().map { it.row })
        rows.choose(1, card(5))
        assertEquals(1, rows.games().single().plays)

        // Nothing new to ask.
        rows.rows = listOf(row(4, title = "Prey"))
        assertEquals(listOf(4), rows.questions().map { it.row })

        rows.rows = listOf(row(3, title = "Doom"), row(4, title = "Prey"))

        assertContentEquals(listOf(ImportMatchRow(title = "Doom")), rows.toAsk())
        rows.findNothing()
        assertEquals(0, rows.repeated)
        assertEquals(listOf(3, 4), rows.questions().map { it.row })
        rows.choose(3, card(6))
        assertEquals(listOf(6, 5), rows.questions().map { it.choice?.id })
        assertEquals(listOf(6, 5), rows.games().map { it.game.id })
    }

    @Test
    fun aRowThatBreaksARuleOfTheReaderIsRefused() {
        val latest = LocalDate(2026, 12, 31)
        val good =
            row(1).copy(
                verdict = "like",
                hours = 0.1,
                startedOn = "1970-01-01",
                finishedOn = "2026-12-31",
                notes = "a\n\tb",
                ownedCopy = copy("digital", "steam"),
            )
        assertTrue(good.isValid(latest))
        assertTrue(good.copy(title = null, gameId = 1).isValid(latest))

        val broken =
            listOf(
                good.copy(row = 0),
                good.copy(title = null),
                good.copy(title = ""),
                good.copy(title = "a".repeat(201)),
                good.copy(title = "a\nb"),
                good.copy(gameId = 0),
                good.copy(verdict = "great"),
                good.copy(hours = 0.0),
                good.copy(hours = 100_000.0),
                good.copy(notes = ""),
                good.copy(notes = "a".repeat(2_001)),
                good.copy(notes = "a\u0007"),
                good.copy(startedOn = "1969-12-31"),
                good.copy(finishedOn = "2027-01-01"),
                good.copy(startedOn = "2021-01-02", finishedOn = "2021-01-01"),
                good.copy(startedOn = "yesterday"),
                good.copy(ownedCopy = copy("digital", "game_pass")),
                good.copy(ownedCopy = copy("physical", "steam")),
                good.copy(ownedCopy = copy("stolen")),
            )
        assertEquals(emptyList(), broken.filter { it.isValid(latest) })
    }

    private fun row(
        number: Int,
        status: LibraryStatus = LibraryStatus.Backlog,
        fromFile: Boolean = false,
        title: String? = "Hades",
        gameId: Int? = null,
    ) = ImportedRow(number, title, gameId, status, fromFile)

    private fun copy(
        kind: String,
        vararg places: String,
    ) = OwnedCopy(kind, places.toList())

    private fun match(
        result: String,
        vararg ids: Int,
    ) = ImportMatch(result, ids.map { backendGame(it) })

    private fun backendGame(id: Int): GameItem = backendJson.decodeFromString("""{"id":$id,"name":"Game $id"}""")

    private fun card(id: Int) = games(listOf(row(1)), id).single().game

    private fun ImportedRows.findAll(id: Int = 1) {
        answered(toAsk(), toAsk().map { match(ImportMatch.MATCHED, id) })
    }

    private fun ImportedRows.findNothing() {
        answered(toAsk(), toAsk().map { match(ImportMatch.NOT_FOUND) })
    }

    /** The games of [rows], all found to be the game [id]. */
    private fun games(
        rows: List<ImportedRow>,
        id: Int = 1,
    ): List<ImportedGame> = ImportedRows().also { it.rows = rows }.apply { findAll(id) }.games()

    private fun <T> permutations(items: List<T>): List<List<T>> =
        if (items.size <= 1) {
            listOf(items)
        } else {
            items.flatMap { first -> permutations(items - first).map { listOf(first) + it } }
        }
}
