// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.games.Platform
import dev.vladleesi.braindanceapp.data.library.FakeLibraryRepository
import dev.vladleesi.braindanceapp.data.library.GameLog
import dev.vladleesi.braindanceapp.data.library.GameRecord
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LogSummary
import dev.vladleesi.braindanceapp.ui.components.LocalModalCover
import dev.vladleesi.braindanceapp.ui.components.ModalCover
import dev.vladleesi.braindanceapp.ui.game.GameDetailsState
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val NOTES = "Notes. Only you can see this"
private const val TYPED = "Typed and not saved"

/**
 * What is typed into the editor lives no longer than the editor's model. The page's saved state never holds it, so a
 * process that was killed cannot put it into another account's log, or another release's.
 */
@OptIn(ExperimentalTestApi::class)
class GameLogTypedTextTest {
    /** One account's page of one game, as a process builds it. */
    private class Page(
        id: Long,
        notes: String,
    ) {
        val logs =
            FakeGameLogs(
                GameLog(version = 4, status = LibraryStatus.Playing, rating = "like", platformId = 6, notes = notes),
            )
        private val repository =
            FakeLibraryRepository().also {
                val standing = GameStanding.InCollection(LibraryStatus.Playing)
                it.setGames(mapOf(id to GameRecord(standing, emptySet(), LogSummary("like", null, 6))))
            }
        private val game =
            MutableStateFlow<LogGame?>(LogGame(id, "Control", "", listOf(Platform(6, "PC")), emptyList(), null, null))
        val model = GameLogViewModel(game, logs, repository) { LocalDate(2026, 12, 30) }
    }

    private fun ComposeUiTest.show(
        death: ProcessDeath,
        page: () -> Page,
    ) {
        setContent {
            val window =
                remember {
                    object : WindowInfo {
                        override val isWindowFocused = true
                        override val containerSize = IntSize(390, 800)
                    }
                }
            CompositionLocalProvider(
                LocalWindowInfo provides window,
                LocalDensity provides Density(1f),
                LocalModalCover provides ModalCover(),
                LocalLogSavedNotice provides LogSavedNotice(),
            ) {
                BraindanceTheme {
                    death.Survives {
                        val model = page().model
                        val controller =
                            remember(model) { GameLogController(model, MutableStateFlow(GameDetailsState.Loading())) }
                        val fallback = remember { FocusRequester() }
                        Column {
                            Box(Modifier.size(1.dp).focusRequester(fallback))
                            GameLogSection(controller, collected = true)
                        }
                        GameLogEditorHost(controller, fallback)
                    }
                }
            }
        }
        waitForIdle()
    }

    /** Everything a saved value holds, as text: the maps and states it is made of say nothing of it themselves. */
    private fun written(value: Any?): String =
        when (value) {
            is Map<*, *> -> value.entries.joinToString { "${written(it.key)}=${written(it.value)}" }
            is Iterable<*> -> value.joinToString { written(it) }
            is Array<*> -> value.joinToString { written(it) }
            is State<*> -> written(value.value)
            else -> value.toString()
        }

    private fun ComposeUiTest.openAndType() {
        openLog()
        onNodeWithContentDescription(NOTES).performScrollTo().performTextInput(TYPED)
        waitForIdle()
    }

    private fun ComposeUiTest.openLog() {
        onNodeWithContentDescription("Liked", substring = true).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.shows(text: String) =
        onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private fun ComposeUiTest.saveAndTell(page: Page): String {
        onNodeWithText("Save").performClick()
        waitForIdle()
        return page.logs.saves
            .map { it.notes }
            .toString()
    }

    @Test
    fun theNextAccountNeverGetsTextTypedBeforeTheProcessWasKilled() =
        runComposeUiTest {
            val death = ProcessDeath()
            val first = Page(7, "")
            val next = Page(7, "Their own")
            var now by mutableStateOf(first)
            show(death) { now }
            openAndType()

            death.happens(this) { now = next }
            waitForIdle()
            openLog()

            assertFalse(shows(TYPED), "the first account's text")
            assertTrue(shows("Their own"), "their own notes")
            assertFalse(TYPED in saveAndTell(next))
        }

    @Test
    fun anotherReleaseNeverGetsTextTypedBeforeTheProcessWasKilled() =
        runComposeUiTest {
            val death = ProcessDeath()
            val first = Page(7, "")
            val other = Page(8, "Other notes")
            var now by mutableStateOf(first)
            show(death) { now }
            openAndType()

            death.happens(this) { now = other }
            waitForIdle()
            openLog()

            assertFalse(shows(TYPED), "the first release's text")
            assertTrue(shows("Other notes"), "its own notes")
        }

    @Test
    fun thePageSavesNoneOfTheNotes() =
        runComposeUiTest {
            val death = ProcessDeath()
            val page = Page(7, "")
            show(death) { page }
            openAndType()

            death.happens(this)

            val saved = written(death.kept)
            assertFalse(TYPED in saved, saved)
        }

    @Test
    fun theTextStaysWhenThePageIsBuiltAgainAroundTheSameModel() =
        runComposeUiTest {
            val death = ProcessDeath()
            val page = Page(7, "")
            show(death) { page }
            openAndType()

            // As on a rotation that builds the screen again: the model lives on, and has what was typed.
            death.happens(this)
            waitForIdle()

            assertTrue(shows(TYPED))
            assertTrue(TYPED in saveAndTell(page))
        }
}
