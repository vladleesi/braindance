// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.repository.LibrarySort
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.ui.screens.LibraryListScreen
import dev.vladleesi.braindanceapp.ui.screens.LibraryScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val LIST_ID = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"

/** What one account typed, picked or drafted never shows for the next (C3-15, pitfall 11), and recreation keeps it. */
@OptIn(ExperimentalTestApi::class)
class LibraryAccountChangeTest {
    private fun androidx.compose.ui.test.ComposeUiTest.has(text: String) =
        onAllNodes(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun androidx.compose.ui.test.ComposeUiTest.hasDescription(text: String) =
        onAllNodes(
            hasContentDescription(text, substring = true),
            useUnmergedTree = true,
        ).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun signingOutClearsTheSearchSortDialogAndPickerAndTheNextAccountStartsClean() =
        runComposeUiTest {
            val fake =
                fakeLibrary(
                    summary(playing = 1, lists = listOf(list(LIST_ID, "Ann's secret list"))),
                    listOf(game(1, "Ann Game")),
                )
            val harness = ScreenHarness()
            with(harness) { show { LibraryScreen(Modifier, libraryParts(fake)) } }
            waitForIdle()
            onNode(hasContentDescription("Search this page")).performTextInput("ann")
            onNodeWithContentDescription("Sort by, Recently added").performClick()
            waitForIdle()
            onNodeWithText("Name").performClick()
            onNodeWithContentDescription("New list").performClick()
            waitForIdle()
            val fields = onAllNodes(hasSetTextAction())
            fields[fields.fetchSemanticsNodes().size - 2].performTextInput("Ann draft")
            waitForIdle()
            assertTrue(has("Ann draft"))

            fake.endSession(AuthState.SignedOut)
            waitForIdle()

            onNodeWithText("Sign in to start your library").assertExists()
            assertTrue(
                !has("Ann draft") && !has("Ann Game") && !has("Ann's secret"),
                "nothing of the first account shows",
            )
            assertTrue(!has("New list"), "the dialog is gone")

            fake.signIn("bob", summary(playing = 1))
            waitForIdle()
            assertTrue(!has("ann") && !has("Ann Game"), "nothing of A for B: ")
            assertTrue(hasDescription("Sort by, Recently added"), "the sort starts over")
            val request = fake.shelfRequests.last()
            assertNull(request.query)
            assertEquals(LibrarySort.Added, request.sort)
        }

    @Test
    fun aListOfAnotherAccountShowsTheGuestThenNotFound() =
        runComposeUiTest {
            val fake = fakeLibrary(summary(lists = listOf(list(LIST_ID, "Ann's secret list"))), emptyList())
            val harness = ScreenHarness().also { it.navigator.navigate(LibraryListRoute(LIST_ID)) }
            with(harness) { show { LibraryListScreen(LibraryListRoute(LIST_ID), Modifier, libraryParts(fake)) } }
            waitForIdle()
            assertTrue(has("Ann's secret list"))

            fake.endSession(AuthState.SignedOut)
            waitForIdle()
            onNodeWithText("Sign in to start your library").assertExists()
            assertTrue(!has("Ann's secret list"))

            fake.signIn("bob")
            waitForIdle()
            assertTrue(has("List not found"))
            assertTrue(!has("Ann's secret list"))
        }

    @Test
    fun theTextAndTheOpenDialogComeBackAfterRecreation() =
        runComposeUiTest {
            val registry = SaveableStateRegistry(restoredValues = null) { true }
            val fake = fakeLibrary(summary(playing = 1), listOf(game(1, "Zelda")))
            setLibraryWith(registry, fake)
            onNode(hasContentDescription("Search this page")).performTextInput("zel")
            onNodeWithContentDescription("New list").performClick()
            waitForIdle()
            val fields = onAllNodes(hasSetTextAction())
            fields[fields.fetchSemanticsNodes().size - 2].performTextInput("Co-op nights")
            waitForIdle()

            val saved = registry.performSave()
            val restored = mutableStateOf(SaveableStateRegistry(restoredValues = saved) { true })
            // A new composition, as after a process death: the saved values are all it has.
            setLibraryWith(restored.value, fakeLibrary(summary(playing = 1), listOf(game(1, "Zelda"))))
            assertTrue(has("Co-op nights"), "the dialog and its draft")
            assertTrue(has("zel"), "the search text")
        }

    private fun androidx.compose.ui.test.ComposeUiTest.setLibraryWith(
        registry: SaveableStateRegistry,
        fake: dev.vladleesi.braindanceapp.data.repository.FakeLibraryRepository,
    ) {
        with(ScreenHarness()) {
            show {
                CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                    LibraryScreen(Modifier, libraryParts(fake))
                }
            }
        }
        waitForIdle()
    }

    @Test
    fun theListPagesEditDialogAndSearchComeBackAfterRecreation() =
        runComposeUiTest {
            val registry = SaveableStateRegistry(restoredValues = null) { true }
            setListWith(registry, listFake())
            onNode(hasContentDescription("Search this page")).performTextInput("zel")
            onNodeWithContentDescription("Edit list").performClick()
            waitForIdle()
            assertTrue(has("Save"))

            val saved = registry.performSave()
            setListWith(SaveableStateRegistry(restoredValues = saved) { true }, listFake())

            assertTrue(has("Save"), "the dialog")
            assertTrue(has("zel"), "the search text")
        }

    private fun listFake() =
        fakeLibrary(summary(playing = 1, lists = listOf(list(LIST_ID, "Co-op nights", 1))), emptyList())

    private fun androidx.compose.ui.test.ComposeUiTest.setListWith(
        registry: SaveableStateRegistry,
        fake: dev.vladleesi.braindanceapp.data.repository.FakeLibraryRepository,
    ) {
        val harness = ScreenHarness().also { it.navigator.navigate(LibraryListRoute(LIST_ID)) }
        with(harness) {
            show {
                CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                    LibraryListScreen(LibraryListRoute(LIST_ID), Modifier, libraryParts(fake))
                }
            }
        }
        waitForIdle()
    }
}
