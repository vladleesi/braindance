// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The hero's platforms: a fact a finger can press anywhere to see them all, with a "+N" pill no wider than it reads.
 */
@OptIn(ExperimentalTestApi::class)
class PlatformFactTest {
    private val names =
        listOf("Xbox Series X|S", "PlayStation 4", "Nintendo Switch 2", "PC", "macOS", "Linux", "PlayStation 5")

    private val button =
        SemanticsMatcher("the platforms button") { node ->
            node.config.getOrNull(SemanticsProperties.Role) != null &&
                node.config.getOrNull(SemanticsActions.OnClick) != null
        }

    private fun actionLabel(node: SemanticsNode): String? = node.config.getOrNull(SemanticsActions.OnClick)?.label

    @Test
    fun theWholeFactIsOneButtonAtLeastAFingerTallThatShowsTheRestAndHidesThemAgain() =
        runComposeUiTest {
            setContent { BraindanceTheme { PlatformFact(names) } }
            val fact = onNode(button)
            val node = fact.fetchSemanticsNode()
            assertEquals("Show 4 more platforms", actionLabel(node))
            val height = with(density) { node.size.height.toDp() }
            assertTrue(height >= 44.dp, "the fact is $height tall, less than a finger's 44 dp")

            fact.performClick()
            waitForIdle()
            assertEquals("Show less", actionLabel(onNode(button).fetchSemanticsNode()))

            onNode(button).performClick()
            waitForIdle()
            assertEquals("Show 4 more platforms", actionLabel(onNode(button).fetchSemanticsNode()))
        }

    @Test
    fun threePlatformsOrFewerAreTextAloneWithNothingToPress() =
        runComposeUiTest {
            setContent { BraindanceTheme { PlatformFact(names.take(3)) } }
            waitForIdle()
            assertEquals(0, onAllNodes(button).fetchSemanticsNodes().size)
        }

    @Test
    fun anotherEditionShowsThePlatformsClosedAgainEvenWithTheSameNames() =
        runComposeUiTest {
            var edition by mutableStateOf(1)
            setContent { BraindanceTheme { PlatformFact(names, resetKey = edition) } }
            waitForIdle()
            onNode(button).performClick()
            waitForIdle()
            assertEquals("Show less", actionLabel(onNode(button).fetchSemanticsNode()))
            edition = 2
            waitForIdle()
            assertEquals("Show 4 more platforms", actionLabel(onNode(button).fetchSemanticsNode()))
        }
}
