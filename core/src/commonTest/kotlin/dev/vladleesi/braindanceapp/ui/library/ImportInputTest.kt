// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the player chose by hand is about the list or file it was chosen for. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ImportInputTest : ImportFixture() {
    /** From the review of a list without a question, back to the platforms, and on with the [rows] of a file. */
    private fun TestScope.takeAFileInstead(rows: List<ImportedRow>) {
        repeat(3) { import.back() }
        assertEquals(ImportStep.Platform, state.step)
        import.listSteps.openSource(ImportStep.File)
        import.listSteps.askAboutText()
        import.listSteps.useRows("file", rows, isNewInput = true)
        advanceUntilIdle()
    }

    @Test
    fun aGameChangedInTheReviewOfAListIsNotChangedInAFile() =
        test {
            open()
            paste(listOf(row(1)))
            import.search.onSearch("from 2 to 2")
            advanceUntilIdle()
            import.listSteps.changeGame(1, 2)
            advanceUntilIdle()
            assertEquals(listOf(2), state.rows.map { it.game.id })

            takeAFileInstead(listOf(row(1).copy(notes = "About the first"), row(2).copy(notes = "About the second")))

            assertEquals(listOf(1, 2), state.rows.map { it.game.id })
            assertEquals(listOf("About the first", "About the second"), state.rows.map { it.imported?.notes })
        }

    @Test
    fun anotherFileTakesNoGameChosenOrLeftOutByHandForTheOneBefore() =
        test {
            open()
            val asked = listOf(row(1, title = "Twin 1"), row(2, title = "Twin 2"), row(3))
            paste(asked)
            import.listSteps.choose(1, 1001)
            import.listSteps.choose(2, null)
            import.next()
            advanceUntilIdle()
            import.change(3, null)
            val lookups = server.lookups.size
            import.back()
            import.back()

            // The same input, edited: what was chosen stays, and so does what was left out.
            import.listSteps.useRows("paste", asked + row(4), isNewInput = false)
            advanceUntilIdle()
            assertEquals(listOf(1001, null), state.questions.map { it.choice?.id })
            assertEquals(listOf(false, true), state.questions.map { it.leftOut })
            import.next()
            advanceUntilIdle()
            assertEquals(
                listOf(ImportRowKind.Add, ImportRowKind.LeftOut),
                state.rows
                    .take(2)
                    .map { it.kind }
                    .sorted(),
            )
            import.back()
            import.back()

            import.listSteps.useRows("paste", asked, isNewInput = true)
            advanceUntilIdle()

            assertEquals(ImportStep.Match, state.step)
            assertEquals(listOf(null, null), state.questions.map { it.choice?.id })
            assertEquals(listOf(false, false), state.questions.map { it.leftOut })
            import.next()
            advanceUntilIdle()
            assertEquals(listOf(ImportRowKind.Add), state.rows.map { it.kind }, "the row left out in the review")
            assertEquals(lookups + 1, server.lookups.size, "only the new row of the edit was looked up")
        }
}
