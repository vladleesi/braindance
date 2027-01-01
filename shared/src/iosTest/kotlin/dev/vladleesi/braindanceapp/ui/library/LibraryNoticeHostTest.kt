// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.AccessibilityManager
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.lifecycle.Lifecycle
import dev.vladleesi.braindanceapp.data.library.FakeLibraryRepository
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** When the toast shows and for how long (C3-11, T1 to T12), on a clock the test drives. */
@OptIn(ExperimentalTestApi::class)
class LibraryNoticeHostTest {
    private val fake = FakeLibraryRepository()
    private val harness = ScreenHarness()
    private val viewed = mutableListOf<String>()
    private val logSaved = LogSavedNotice()

    private fun ComposeUiTest.host(manager: AccessibilityManager? = null) {
        mainClock.autoAdvance = false
        with(harness) {
            show {
                CompositionLocalProvider(LocalAccessibilityManager provides manager) {
                    LibraryNoticeHost(repository = fake, onViewList = { viewed += it }, saved = logSaved)
                }
            }
        }
        mainClock.advanceTimeBy(10)
    }

    private fun ComposeUiTest.shown(text: String) = onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun dismissals() = fake.calls.filter { it.startsWith("dismiss") }

    private val addedToPlaying = LibraryNoticeContent.AddedToStatus(LibraryStatus.Playing)
    private val failed = LibraryNoticeContent.Failed(LibraryFailure.Network)

    @Test
    fun aNoticeWithAnActionShowsAfterTheSettleAndLastsSixSeconds() =
        runComposeUiTest {
            host()
            fake.postNotice(addedToPlaying, undo = {})
            mainClock.advanceTimeBy(340)
            assertTrue(!shown("Added to Playing"), "not before 350 ms")
            mainClock.advanceTimeBy(20)
            assertTrue(shown("Added to Playing"), "at 350 ms")
            mainClock.advanceTimeBy(5900)
            assertEquals(emptyList(), dismissals(), "not yet")
            mainClock.advanceTimeBy(150)
            assertEquals(1, dismissals().size, "dismissed once at 6 s")
        }

    @Test
    fun aSavedLogIsSaidForFourSecondsOnceTheScreenIsFree() =
        runComposeUiTest {
            host()
            val cover = harness.cover.cover()
            logSaved.post()
            mainClock.advanceTimeBy(20_000)
            assertTrue(!shown("Saved"), "held while the editor covers the page")

            harness.cover.uncover(cover)
            mainClock.advanceTimeBy(500)
            assertTrue(shown("Saved"))
            mainClock.advanceTimeBy(3700)
            assertTrue(shown("Saved"))
            mainClock.advanceTimeBy(500)
            assertTrue(!shown("Saved"))
            assertTrue(!logSaved.isWaiting)
        }

    @Test
    fun aNoticeOfTheLibraryTakesThePlaceOfSavedForGood() =
        runComposeUiTest {
            host()
            logSaved.post()
            mainClock.advanceTimeBy(500)
            fake.postNotice(failed)
            mainClock.advanceTimeBy(500)
            assertTrue(!shown("Saved"))
            assertTrue(shown("Couldn't save. Check your connection and try again."))

            mainClock.advanceTimeBy(10_000)
            assertTrue(!shown("Saved"), "not said again after the notice")
        }

    @Test
    fun aNoticeWithoutAnActionLastsFourSecondsAndIsHeldWhileCovered() =
        runComposeUiTest {
            host()
            val cover = harness.cover.cover()
            fake.postNotice(failed)
            mainClock.advanceTimeBy(20_000)
            assertTrue(!shown("Couldn't save. Check your connection and try again."), "held under a dialog")
            assertEquals(emptyList(), dismissals())

            harness.cover.uncover(cover)
            mainClock.advanceTimeBy(300)
            assertTrue(!shown("Couldn't save. Check your connection and try again."), "the settle applies after")
            mainClock.advanceTimeBy(100)
            assertTrue(shown("Couldn't save. Check your connection and try again."))
            mainClock.advanceTimeBy(3800)
            assertEquals(emptyList(), dismissals())
            mainClock.advanceTimeBy(300)
            assertEquals(1, dismissals().size)
        }

    @Test
    fun aCoverThatArrivesWhileShowingHidesItAtOnceAndTheFullTimeStartsAgain() =
        runComposeUiTest {
            host()
            fake.postNotice(failed)
            mainClock.advanceTimeBy(2400)
            assertTrue(shown("Couldn't save. Check your connection and try again."))

            val cover = harness.cover.cover()
            mainClock.advanceTimeBy(200)
            assertTrue(!shown("Couldn't save. Check your connection and try again."), "gone while covered")
            mainClock.advanceTimeBy(10_000)
            assertEquals(emptyList(), dismissals())

            harness.cover.uncover(cover)
            mainClock.advanceTimeBy(500)
            assertTrue(shown("Couldn't save. Check your connection and try again."))
            mainClock.advanceTimeBy(3700)
            assertEquals(emptyList(), dismissals(), "four full seconds from the new start")
        }

    @Test
    fun aPausedAppHoldsTheNoticeAndResumingShowsItInFull() =
        runComposeUiTest {
            host()
            harness.lifecycle.currentState = Lifecycle.State.STARTED
            fake.postNotice(failed)
            mainClock.advanceTimeBy(10_000)
            assertEquals(emptyList(), dismissals())

            harness.lifecycle.currentState = Lifecycle.State.RESUMED
            mainClock.advanceTimeBy(500)
            assertTrue(shown("Couldn't save. Check your connection and try again."))
        }

    @Test
    fun aNewerNoticeReplacesTheShownOneAtOnceWithItsFullTimeAndTheOlderIsNeverDismissed() =
        runComposeUiTest {
            host()
            fake.postNotice(failed)
            mainClock.advanceTimeBy(1400)
            val first = fake.notice.value!!.id
            fake.postNotice(addedToPlaying, undo = {})
            mainClock.advanceTimeBy(100)
            assertTrue(shown("Added to Playing"), "no settle for the replacement")
            mainClock.advanceTimeBy(5800)
            assertEquals(emptyList(), dismissals())
            mainClock.advanceTimeBy(300)
            assertEquals(listOf("dismiss ${first + 1}"), dismissals())
        }

    @Test
    fun aNullNoticeHidesWithoutACall() =
        runComposeUiTest {
            host()
            fake.postNotice(failed)
            mainClock.advanceTimeBy(1000)
            fake.clearNotice()
            mainClock.advanceTimeBy(500)
            assertTrue(!shown("Couldn't save. Check your connection and try again."))
            assertEquals(emptyList(), dismissals())
        }

    @Test
    fun whenTheNoticeCanNoLongerBeUndoneTheUndoGoesAndTheClockKeepsRunning() =
        runComposeUiTest {
            host()
            fake.postNotice(addedToPlaying, undo = {})
            mainClock.advanceTimeBy(3350)
            assertTrue(shown("Undo"))
            fake.forgetUndo()
            mainClock.advanceTimeBy(100)
            assertTrue(!shown("Undo"))
            mainClock.advanceTimeBy(2900)
            assertEquals(1, dismissals().size, "the deadline did not move")
        }

    @Test
    fun undoCallsUndoOnceAndDoesNotDismiss() =
        runComposeUiTest {
            host()
            var undone = 0
            fake.postNotice(addedToPlaying, undo = { undone += 1 })
            val id = fake.notice.value!!.id
            mainClock.advanceTimeBy(400)
            onNodeWithText("Undo").performClick()
            mainClock.advanceTimeBy(500)
            assertEquals(1, undone)
            assertEquals(listOf("undo $id"), fake.calls.filter { it.startsWith("undo") })
            assertEquals(emptyList(), dismissals())
        }

    @Test
    fun viewListDismissesAndOpensTheList() =
        runComposeUiTest {
            host()
            fake.postNotice(LibraryNoticeContent.AddedToList("list-1", "Co-op"))
            mainClock.advanceTimeBy(400)
            onNodeWithText("View list").performClick()
            mainClock.advanceTimeBy(100)
            assertEquals(listOf("list-1"), viewed)
            assertEquals(1, dismissals().size)
        }

    @Test
    fun aFocusedActionKeepsTheNoticeFromEnding() =
        runComposeUiTest {
            host()
            fake.postNotice(addedToPlaying, undo = {})
            mainClock.advanceTimeBy(400)
            onNodeWithText("Undo").performSemanticsAction(SemanticsActions.RequestFocus)
            mainClock.advanceTimeBy(20_000)
            assertEquals(emptyList(), dismissals())
        }

    @Test
    fun theSystemsWishForMoreTimeToActStretchesTheNotice() =
        runComposeUiTest {
            val manager =
                object : AccessibilityManager {
                    override fun calculateRecommendedTimeoutMillis(
                        originalTimeoutMillis: Long,
                        containsIcons: Boolean,
                        containsText: Boolean,
                        containsControls: Boolean,
                    ) = originalTimeoutMillis * 3
                }
            host(manager)
            fake.postNotice(addedToPlaying, undo = {})
            // Three times the 6 s.
            mainClock.advanceTimeBy(350 + 17_900)
            assertEquals(emptyList(), dismissals())
            mainClock.advanceTimeBy(200)
            assertEquals(1, dismissals().size)
        }

    @Test
    fun aPlainNoticeAfterAFocusedActionWasReplacedStillEnds() =
        runComposeUiTest {
            host()
            fake.postNotice(addedToPlaying, undo = {})
            mainClock.advanceTimeBy(400)
            onNodeWithText("Undo").performSemanticsAction(SemanticsActions.RequestFocus)
            mainClock.advanceTimeBy(1000)

            fake.postNotice(failed)
            val plain = fake.notice.value!!.id
            mainClock.advanceTimeBy(500)
            assertTrue(shown("Couldn't save. Check your connection and try again."), "the plain notice shows")
            mainClock.advanceTimeBy(10_000)

            assertTrue("dismiss $plain" in fake.calls, "the plain notice ended: ${fake.calls}")
        }

    @Test
    fun theOpenPickerHoldsTheNoticeToo() =
        runComposeUiTest {
            mainClock.autoAdvance = false
            var target by mutableStateOf<PickerTarget?>(null)
            with(harness) {
                show {
                    LibraryNoticeHost(repository = fake, onViewList = {})
                    CollectionPicker(target, CollectionPickerViewModel(fake), fake) { target = null }
                }
            }
            mainClock.advanceTimeBy(10)
            target = PickerTarget(7, "Zelda", null, false, GameStanding.NotInLibrary, null)
            mainClock.advanceTimeBy(500)
            fake.postNotice(failed)
            mainClock.advanceTimeBy(20_000)
            // The failure is the picker's own line while it is open; the toast is held and never started.
            assertEquals(emptyList(), dismissals(), "held under the sheet")

            target = null
            mainClock.advanceTimeBy(1000)
            assertTrue(shown("Couldn't save. Check your connection and try again."), "shown once the sheet is gone")
        }
}
