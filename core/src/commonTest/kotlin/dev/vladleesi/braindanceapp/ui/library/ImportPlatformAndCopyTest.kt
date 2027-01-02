// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.OwnedCopy
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** The platform and copy the player may give all picked games, or all titles of a list, at once. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ImportPlatformAndCopyTest : ImportFixture() {
    private val bought = OwnedCopy("digital", listOf("playstation"))
    private val sentBoth = """167 {"kind":"digital","places":["playstation"]}"""

    /** What each sent row says about the platform and the copy. */
    private fun sentCopies(): List<String> =
        server.sent.flatMap { batch ->
            batch.rows.map { row -> "${row["platform_id"]?.jsonPrimitive?.content} ${row["owned_copy"]}" }
        }

    private fun TestScope.importWithBoth(
        ids: IntRange = 1..2,
        status: LibraryStatus = LibraryStatus.Backlog,
    ) {
        pick(ids)
        review(status)
        import.setPlatformAndCopy(167, bought)
        import.startImport()
        advanceUntilIdle()
    }

    @Test
    fun nothingGivenSendsNeither() =
        test {
            open()
            pickAndImport(1..2)
            advanceUntilIdle()

            assertEquals(listOf("null null", "null null"), sentCopies())
            val names =
                server.sent
                    .single()
                    .rows
                    .flatMap { it.keys }
                    .toSet()
            assertEquals(setOf("igdb_game_id", "status"), names)
        }

    @Test
    fun everyRowTakesBothAlsoAfterTheDayLimitAndSaveTheRest() =
        test {
            open()
            val dailyLimit = Batch.Refuse(HttpStatusCode.TooManyRequests, "import_daily_limit", "80000")
            server.batches += listOf(Batch.Save, dailyLimit)
            importWithBoth(1..150)
            assertEquals(ImportStep.Stopped, state.step)
            import.saveRest()
            advanceUntilIdle()

            assertEquals(ImportStep.Done, state.step)
            assertEquals(150, state.imported)
            assertEquals(setOf(sentBoth), sentCopies().toSet())
        }

    @Test
    fun aCopyWithoutAStoreSendsItsKindAlone() =
        test {
            open()
            pick(1..1)
            review()
            import.setPlatformAndCopy(null, OwnedCopy("physical", emptyList()))
            import.startImport()
            advanceUntilIdle()

            assertEquals(listOf("""null {"kind":"physical","places":[]}"""), sentCopies())
        }

    @Test
    fun anAnswerOfWishlistSendsNeither() =
        test {
            open()
            importWithBoth(status = LibraryStatus.Wishlist)

            assertEquals(listOf("null null", "null null"), sentCopies())
        }

    @Test
    fun oneGameChangedToWishlistKeepsBoth() =
        test {
            open()
            pick(1..2)
            review()
            import.setPlatformAndCopy(167, bought)
            import.change(2, LibraryStatus.Wishlist)
            import.startImport()
            advanceUntilIdle()

            assertEquals(listOf("backlog", "wishlist"), server.sent.single().statuses)
            assertEquals(listOf(sentBoth, sentBoth), sentCopies())
        }

    @Test
    fun aGameMovedOffTheWishlistIsSentWithBoth() =
        test {
            server.library(ANN)[1L] = "wishlist"
            open()
            importWithBoth(1..1)

            assertEquals(listOf(1L), server.sent.single().fromWishlist)
            assertEquals(listOf(sentBoth), sentCopies())
        }

    @Test
    fun theSameAccountAfterAnEndedSessionKeepsThem() =
        test {
            open()
            pick(1..1)
            review()
            import.setPlatformAndCopy(167, bought)
            sessionEndsByItself()
            signIn(ANN)
            import.startImport()
            advanceUntilIdle()

            assertEquals(listOf(sentBoth), sentCopies())
        }

    @Test
    fun aListNeverWritesOverAGameOfTheCollectionAfterAFileWasSetTo() =
        test {
            server.library(ANN)[1L] = "playing"
            open()
            import.listSteps.openSource(ImportStep.File)
            import.listSteps.keepText(true)
            import.listSteps.askAboutText()
            import.listSteps.useRows("file", listOf(row(1).copy(hours = 3.0), row(2)), isNewInput = false)
            advanceUntilIdle()
            import.listSteps.replaceExisting(true)
            while (state.step != ImportStep.Platform) import.back()

            // A list's rows carry the platform and copy the page gave them.
            paste(listOf(row(1), row(2)).map { it.copy(platformId = 167, ownedCopy = bought) })
            import.startImport()
            advanceUntilIdle()

            val batch = server.sent.single()
            assertEquals(listOf(2L), batch.ids)
            assertEquals("fill", batch.mode)
            assertEquals(false, state.replacing)
        }

    @Test
    fun leavingTheImportAndAnotherAccountForgetThem() =
        test {
            open()
            pick(1..1)
            import.setPlatformAndCopy(167, bought)
            import.leave()
            advanceUntilIdle()
            pickAndImport(1..1)
            advanceUntilIdle()
            assertEquals(listOf("null null"), sentCopies())

            import.leave()
            advanceUntilIdle()
            pick(2..2)
            import.setPlatformAndCopy(167, bought)
            signIn(BOB)
            server.sent.clear()
            pickAndImport(2..2)
            advanceUntilIdle()
            assertEquals(listOf("null null"), sentCopies())
        }
}
