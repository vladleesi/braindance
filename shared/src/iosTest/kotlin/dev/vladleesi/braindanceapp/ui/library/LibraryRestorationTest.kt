// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.FakeLibraryRepository
import dev.vladleesi.braindanceapp.data.repository.LibraryPage
import dev.vladleesi.braindanceapp.data.repository.LibraryRead
import dev.vladleesi.braindanceapp.data.repository.ListEntry
import dev.vladleesi.braindanceapp.data.repository.ListGamesResult
import dev.vladleesi.braindanceapp.data.repository.ListHeader
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.system.LibraryViewMode
import dev.vladleesi.braindanceapp.ui.screens.LibraryListScreen
import dev.vladleesi.braindanceapp.ui.screens.LibraryScreen
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val LIST_ID = "4b1f3a2e-0c5d-4e6f-8a7b-000000000001"

/**
 * What a page shows after the process was killed and the app came back (R3-3): the scroll position it was left at, and
 * not the top, and not a clamp to the placeholders the page shows while its games are read again.
 */
@OptIn(ExperimentalTestApi::class)
class LibraryRestorationTest {
    private val games = (1L..40L).map { game(it, "Game ${it.toString().padStart(2, '0')}", LibraryStatus.Playing) }

    private fun library(): FakeLibraryRepository =
        fakeLibrary(
            summary(playing = games.size, lists = listOf(list(LIST_ID, "Co-op nights", games.size))),
            games,
        ).also { fake ->
            fake.listPage = {
                val header = ListHeader(LIST_ID, "Co-op nights", null, games.size)
                val listed = games.map { ListEntry(it.gameId, it.standing, it.facts, it.addedAt, it.readSequence) }
                LibraryRead.Value(ListGamesResult(header, LibraryPage(listed, games.size, null)))
            }
        }

    /** What is on screen first, with its top, as the person sees it. */
    private fun ComposeUiTest.firstGame(): Pair<String, Float> {
        val sliver = 40 * density.density
        val node =
            onAllNodes(hasClickAction() and hasContentDescription("Game ", substring = true))
                .fetchSemanticsNodes()
                .filter { it.boundsInRoot.height >= sliver }
                .minWith(compareBy({ it.boundsInRoot.top.toInt() }, { it.boundsInRoot.left }))
        return node.config[SemanticsProperties.ContentDescription].single().take("Game 00".length) to
            node.boundsInRoot.top / density.density
    }

    private fun ComposeUiTest.scrollDown(times: Int) {
        repeat(times) { onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() } }
        waitForIdle()
    }

    /**
     * Shows [content] in a frame, scrolls it [scrollTimes] swipes, holds the next read, kills and restores, and checks
     * the same first game is at the same place once the games are back, also when the activity is made again
     * [recreations] times while the page waits.
     */
    private fun ComposeUiTest.restoreAfterAKill(
        mode: LibraryViewMode,
        scrollTimes: Int,
        library: FakeLibraryRepository = library(),
        recreations: Int = 0,
        content: @Composable (GatedLibrary) -> Unit,
    ) {
        val gated = GatedLibrary(library)
        gated.firstPage.complete(Unit)
        val harness = ScreenHarness(view = mode)
        val kill = ProcessDeath()
        setContent {
            kill.Survives {
                harness.Around {
                    Box(Modifier.requiredSize(PhoneWidth, 640.dp)) { content(gated) }
                }
            }
        }
        waitForIdle()
        scrollDown(scrollTimes)
        val before = firstGame()
        assertTrue(before.first != "Game 01", "the page has scrolled: ${before.first}")
        // The read after the restoration is held, so the page is seen waiting for its games.
        gated.firstPage = CompletableDeferred()
        kill.happens(this)
        waitForIdle()
        // The activity is made again while the page waits, as a dark mode or a font size change does.
        repeat(recreations) {
            kill.happens(this)
            waitForIdle()
        }
        gated.firstPage.complete(Unit)
        waitForIdle()
        val after = firstGame()
        assertEquals(before.first, after.first, "the same first game after the kill: $before then $after ")
        assertEquals(before.second, after.second, 1f, "at the same offset: $before then $after")
    }

    @Test
    fun theLibraryAsAListComesBackAtTheSamePlaceAfterTheProcessIsKilled() =
        runComposeUiTest {
            restoreAfterAKill(LibraryViewMode.List, scrollTimes = 5) { LibraryScreen(Modifier, utcParts(it)) }
        }

    @Test
    fun theLibraryAsAGridComesBackAtTheSamePlaceAfterTheProcessIsKilled() =
        runComposeUiTest {
            restoreAfterAKill(LibraryViewMode.Grid, scrollTimes = 4) { LibraryScreen(Modifier, utcParts(it)) }
        }

    @Test
    fun aListPageAsAListComesBackAtTheSamePlaceAfterTheProcessIsKilled() =
        runComposeUiTest {
            restoreAfterAKill(LibraryViewMode.List, scrollTimes = 5) {
                LibraryListScreen(LibraryListRoute(LIST_ID), Modifier, utcParts(it))
            }
        }

    @Test
    fun aListPageAsAGridComesBackAtTheSamePlaceAfterTheProcessIsKilled() =
        runComposeUiTest {
            restoreAfterAKill(LibraryViewMode.Grid, scrollTimes = 4) {
                LibraryListScreen(LibraryListRoute(LIST_ID), Modifier, utcParts(it))
            }
        }

    @Test
    fun theLibraryAsAListKeepsItsPlaceWhenTheActivityIsMadeAgainWhileItWaits() =
        runComposeUiTest {
            restoreAfterAKill(LibraryViewMode.List, scrollTimes = 5, recreations = 2) {
                LibraryScreen(Modifier, utcParts(it))
            }
        }

    @Test
    fun theLibraryAsAGridKeepsItsPlaceWhenTheActivityIsMadeAgainWhileItWaits() =
        runComposeUiTest {
            restoreAfterAKill(LibraryViewMode.Grid, scrollTimes = 4, recreations = 1) {
                LibraryScreen(Modifier, utcParts(it))
            }
        }

    @Test
    fun aListPageKeepsItsPlaceWhenTheActivityIsMadeAgainWhileItWaits() =
        runComposeUiTest {
            restoreAfterAKill(LibraryViewMode.List, scrollTimes = 5, recreations = 1) {
                LibraryListScreen(LibraryListRoute(LIST_ID), Modifier, utcParts(it))
            }
        }

    @Test
    fun aRecreationAfterTheRestoreDoesNotScrollThePersonBackToWhereTheyWere() =
        runComposeUiTest {
            val gated = GatedLibrary(library())
            gated.firstPage.complete(Unit)
            val harness = ScreenHarness(view = LibraryViewMode.List)
            val kill = ProcessDeath()
            setContent {
                kill.Survives {
                    harness.Around {
                        Box(
                            Modifier.requiredSize(PhoneWidth, 640.dp),
                        ) { LibraryScreen(Modifier, utcParts(gated)) }
                    }
                }
            }
            waitForIdle()
            scrollDown(5)
            gated.firstPage = CompletableDeferred()
            kill.happens(this)
            waitForIdle()
            gated.firstPage.complete(Unit)
            waitForIdle()
            // The person scrolls on after the restore, a little further down.
            scrollDown(1)
            val scrolledOn = firstGame()
            kill.happens(this)
            waitForIdle()
            val after = firstGame()
            assertEquals(
                scrolledOn.first,
                after.first,
                "where they scrolled to, not where the restore put them: $scrolledOn then $after",
            )
        }
}

/**
 * A process that is killed and brought back: what the page saved is kept, and everything else is built again. The
 * multiplatform `StateRestorationTester` is not implemented on iOS, so this does what it does on Android: the content
 * leaves the composition, and comes back under a registry that holds what `rememberSaveable` saved. The content stays
 * at the same place in the composition, so the keys `rememberSaveable` saves under are the same ones.
 */
private class ProcessDeath {
    private var registry by mutableStateOf(SaveableStateRegistry(restoredValues = null, canBeSaved = { true }))
    private var alive by mutableStateOf(true)

    @Composable
    fun Survives(content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalSaveableStateRegistry provides registry) { if (alive) content() }
    }

    fun happens(test: ComposeUiTest) {
        var saved: Map<String, List<Any?>>? = null
        test.runOnIdle {
            saved = registry.performSave()
            alive = false
        }
        test.waitForIdle()
        test.runOnIdle {
            registry = SaveableStateRegistry(restoredValues = saved, canBeSaved = { true })
            alive = true
        }
    }
}
