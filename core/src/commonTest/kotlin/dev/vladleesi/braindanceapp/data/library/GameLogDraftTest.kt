// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val TODAY = LocalDate(2026, 12, 30)

private val SAVED =
    GameLog(
        version = 4,
        status = LibraryStatus.Playing,
        rating = "like",
        hours = 12.0,
        platformId = 6,
        startedOn = "2026-10-01",
        notes = "Act two",
        copy = OwnedCopy("digital", listOf("steam")),
        editionId = 11,
        allAchievements = true,
    )

/** What the request says, as the server reads it: a field left out is not there. */
private fun GameLogDraft.sent(): JsonObject? =
    change()?.let { Json.encodeToJsonElement(LibraryEntryChange.serializer(), it).jsonObject }

private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

class GameLogDraftTest {
    private val draft = GameLogDraft(SAVED)

    @Test
    fun anUntouchedLogSendsNothing() {
        assertFalse(draft.isChanged)
        assertNull(draft.change())
        assertEquals("12", draft.hoursText)
    }

    @Test
    fun onlyTheTouchedFieldsAreSent() {
        val edited = draft.edit { copy(rating = "love", status = LibraryStatus.Completed) }

        assertTrue(edited.isChanged)
        assertEquals(json("""{"status":"completed","rating":"love"}"""), edited.sent())
    }

    @Test
    fun aClearedFieldIsSentAsNull() {
        val cleared =
            draft.edit {
                copy(
                    rating = null,
                    platformId = null,
                    notes = "",
                    copy = null,
                    editionId = null,
                    allAchievements = false,
                )
            }

        assertEquals(
            json(
                """{"rating":null,"platform_id":null,"notes":null,"owned_copy":null,"edition_id":null,""" +
                    """"all_achievements":null}""",
            ),
            cleared.withHours("").sent()?.let { JsonObject(it - "hours") },
        )
        assertEquals(json("""{"hours":null}"""), draft.withHours("  ").sent())
    }

    @Test
    fun theOtherFieldsGoAsTheServerNamesThem() {
        val edited =
            GameLogDraft(GameLog(version = 1)).edit {
                copy(
                    platformId = 167,
                    copy = OwnedCopy("physical", emptyList()),
                    editionId = 12,
                    allAchievements = true,
                )
            }

        assertEquals(
            json(
                """{"platform_id":167,"owned_copy":{"kind":"physical","places":[]},"edition_id":12,""" +
                    """"all_achievements":true}""",
            ),
            edited.sent(),
        )
    }

    @Test
    fun aChangeOfEitherDateSendsBoth() {
        assertEquals(
            json("""{"started_on":"2026-10-02","finished_on":null}"""),
            draft.edit { copy(startedOn = "2026-10-02") }.sent(),
        )
        assertEquals(
            json("""{"started_on":"2026-10-01","finished_on":"2026-10-03"}"""),
            draft.edit { copy(finishedOn = "2026-10-03") }.sent(),
        )
    }

    @Test
    fun hoursTakeACommaOrAPointAndOneDecimal() {
        for ((typed, sent) in listOf("42,5" to "42.5", "42.5" to "42.5", " 7 " to "7.0", "99999.9" to "99999.9")) {
            val edited = draft.withHours(typed)

            assertNull(edited.problem(TODAY), typed)
            assertEquals(
                sent.toDouble(),
                edited
                    .change()
                    ?.hours
                    .toString()
                    .toDouble(),
                typed,
            )
        }
    }

    @Test
    fun otherTextIsNotANumberOfHoursAndIsKeptAsTyped() {
        for (typed in listOf("100000", "1.25", "-1", "abc", "1,2,3", "1e3", ".")) {
            val edited = draft.withHours(typed)

            assertEquals(LogProblem.Hours, edited.problem(TODAY), typed)
            assertEquals(typed, edited.hoursText)
            assertTrue(edited.isChanged, typed)
        }
    }

    @Test
    fun theSameHoursWrittenAnotherWayAreNoChange() {
        assertFalse(draft.withHours("12,0").isChanged)
        assertEquals("42.5", GameLogDraft.hoursText(42.5))
        assertEquals("", GameLogDraft.hoursText(null))
    }

    @Test
    fun aDateProblemSpeaksOnlyOfDatesThePlayerTouched() {
        val ahead = GameLogDraft(SAVED.copy(startedOn = "2026-12-31"))

        assertNull(ahead.edit { copy(rating = "love") }.problem(TODAY))
        // Both dates are sent once either is touched, so both are judged.
        assertEquals(LogProblem.StartOutOfRange, ahead.edit { copy(finishedOn = "2026-12-30") }.problem(TODAY))
    }

    @Test
    fun onANewVersionTheTouchedFieldsStayAndTheOthersFollowTheServer() {
        val mine = draft.edit { copy(rating = "love", startedOn = "2026-10-02") }.withHours("20")
        val theirs =
            SAVED.copy(version = 9, rating = "mixed", notes = "Act three", finishedOn = "2026-12-01", hours = 15.0)

        val rebased = mine.rebased(theirs)

        assertEquals(theirs, rebased.saved)
        assertEquals("love", rebased.edited.rating)
        assertEquals("Act three", rebased.edited.notes)
        assertEquals("20", rebased.hoursText)
        assertEquals("2026-10-02", rebased.edited.startedOn)
        assertNull(rebased.edited.finishedOn, "the two dates stay together")
        assertEquals("15", draft.edit { copy(rating = "love") }.rebased(theirs).hoursText)
    }

    @Test
    fun aLogWithEveryTouchedFieldAlreadyHoldsTheChange() {
        val mine = draft.edit { copy(rating = "love", notes = "  ") }

        assertTrue(mine.matches(SAVED.copy(version = 5, rating = "love", notes = "", hours = 1.0)))
        assertFalse(mine.matches(SAVED.copy(version = 5, rating = "love")))
    }

    @Test
    fun blankNotesAreNoNotesWhereverTwoLogsAreCompared() {
        val typed = draft.copy(saved = SAVED.copy(notes = ""), edited = SAVED.copy(notes = " \n "))
        val theirs = typed.saved.copy(version = 5, notes = "theirs")

        assertFalse(typed.isChanged)
        assertFalse(typed.replacesUnseen(theirs))
        assertEquals("theirs", typed.rebased(theirs).edited.notes)
        assertNull(typed.rebased(theirs).change())
    }
}
