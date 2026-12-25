// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import dev.vladleesi.braindanceapp.data.library.FlushResult
import dev.vladleesi.braindanceapp.data.library.LibraryOutbox
import dev.vladleesi.braindanceapp.data.library.LostChanges
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration

/**
 * The dialog over every screen: it follows the outbox's lost count, and closing it, by the button or by Back, tells the
 * outbox once, so that the number is gone for good and a later sign-in does not meet it (C2-9).
 */
@OptIn(ExperimentalTestApi::class)
class LostChangesHostTest {
    private class CountedOutbox(
        lostChanges: LostChanges,
    ) : LibraryOutbox {
        constructor(count: Int) : this(LostChanges(count = count))

        val lostCount = MutableStateFlow(lostChanges)
        override val pending: StateFlow<Int> = MutableStateFlow(0)
        override val lost: StateFlow<LostChanges> = lostCount
        var acknowledgements = 0

        override suspend fun flush(timeout: Duration) = FlushResult.Saved

        override fun forgetPendingOnSessionEnd() = Unit

        override fun keepCountingPending() = Unit

        override fun acknowledgeLost() {
            acknowledgements += 1
            lostCount.value = LostChanges.None
        }
    }

    private val dispatcher = NavigationEventDispatcher()
    private val back = DirectNavigationEventInput().also(dispatcher::addInput)

    @AfterTest
    fun tearDown() {
        stopKoin()
    }

    private fun ComposeUiTest.showHostFor(outbox: CountedOutbox) {
        startKoin { modules(module { single<LibraryOutbox> { outbox } }) }
        val owner =
            object : NavigationEventDispatcherOwner {
                override val navigationEventDispatcher = dispatcher
            }
        setContent {
            CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                BraindanceTheme { LostChangesHost() }
            }
        }
    }

    @Test
    fun theDialogShowsTheLostCountAndTheCloseButtonAcknowledgesItForGood() =
        runComposeUiTest {
            val outbox = CountedOutbox(3)
            showHostFor(outbox)
            onNodeWithText("Your session ended, so 3 library changes made on this device weren't saved.")
                .assertIsDisplayed()

            onNodeWithText("Close").performClick()
            waitForIdle()

            assertEquals(1, outbox.acknowledgements)
            assertEquals(0, onAllNodesWithTextCount("Signed out"), "the dialog is gone")
        }

    @Test
    fun anUncountedLossShowsWithoutANumberAndCloseAcknowledgesIt() =
        runComposeUiTest {
            val outbox = CountedOutbox(LostChanges(uncounted = true))
            showHostFor(outbox)

            onNodeWithText("Signed out").assertIsDisplayed()
            onNodeWithText(
                "Your session ended, and library changes made on this device couldn't be checked. " +
                    "Any that hadn't reached your account weren't saved.",
            ).assertIsDisplayed()
            onNodeWithText("Close").performClick()
            waitForIdle()

            assertEquals(1, outbox.acknowledgements)
            assertEquals(0, onAllNodesWithTextCount("Signed out"), "the dialog is gone")
        }

    @Test
    fun backAcknowledgesToo() =
        runComposeUiTest {
            val outbox = CountedOutbox(1)
            showHostFor(outbox)

            back.backCompleted()
            waitForIdle()

            assertEquals(1, outbox.acknowledgements)
        }

    @Test
    fun nothingShowsWhileNothingWasLost() =
        runComposeUiTest {
            val outbox = CountedOutbox(0)
            showHostFor(outbox)

            assertEquals(0, onAllNodesWithTextCount("Signed out"))
            outbox.lostCount.value = LostChanges(count = 2)
            waitForIdle()
            onNodeWithText("Your session ended, so 2 library changes made on this device weren't saved.")
                .assertIsDisplayed()
        }

    private fun ComposeUiTest.onAllNodesWithTextCount(text: String): Int =
        onAllNodes(hasText(text)).fetchSemanticsNodes().size
}
