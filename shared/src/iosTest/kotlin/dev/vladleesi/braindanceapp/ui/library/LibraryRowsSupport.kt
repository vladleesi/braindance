// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.repository.LibraryRepository
import dev.vladleesi.braindanceapp.ui.components.library.CARD_SKELETON_BAR_TAG
import dev.vladleesi.braindanceapp.ui.components.library.CARD_SKELETON_TAG
import dev.vladleesi.braindanceapp.ui.components.library.ROW_RULE_TAG
import dev.vladleesi.braindanceapp.ui.components.library.ROW_SKELETON_TAG
import dev.vladleesi.braindanceapp.ui.screens.LibraryParts
import dev.vladleesi.braindanceapp.ui.screens.LibraryScreen
import kotlinx.datetime.TimeZone

/** A phone's width, so a row is as wide as it is on the device the design was drawn for. */
internal val PhoneWidth = 360.dp

/** The room a Library page is shown in, and the text size it is read at. */
internal class PageFrame(
    val width: Dp = PhoneWidth,
    val height: Dp = 800.dp,
    val fontScale: Float = 1f,
    /** The pixels a dp is, or null for the test's own. A fraction such as 3.5 is where a rounding a row shows. */
    val density: Float? = null,
)

internal const val FRAME_TAG = "frame"

/** The parts of a Library over [repository], with every day read in UTC so a test's dates do not move with the host. */
internal fun utcParts(
    repository: LibraryRepository,
    sync: FakeLibrarySync = FakeLibrarySync(),
): LibraryParts = libraryParts(repository, sync, zone = { TimeZone.UTC })

/** Shows [content], the Library page by default, in [frame], and waits for it to settle. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.showPage(
    harness: ScreenHarness,
    frame: PageFrame = PageFrame(),
    content: @Composable () -> Unit,
) {
    with(harness) {
        show {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(frame.density ?: base.density, frame.fontScale)) {
                Box(Modifier.requiredSize(frame.width, frame.height).testTag(FRAME_TAG)) { content() }
            }
        }
    }
    waitForIdle()
}

/** Shows the Library tab with [parts]. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.showLibrary(
    harness: ScreenHarness,
    parts: LibraryParts,
    frame: PageFrame = PageFrame(),
) = showPage(harness, frame) { LibraryScreen(Modifier, parts) }

/** The buzzes a screen asked for, so a test can say a long press made one. */
internal class RecordedHaptics : HapticFeedback {
    val types = mutableListOf<HapticFeedbackType>()

    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        types += hapticFeedbackType
    }
}

/** Shows [content] where a long press is recorded in [haptics]. */
@Composable
internal fun WithHaptics(
    haptics: RecordedHaptics,
    content: @Composable () -> Unit,
) = CompositionLocalProvider(LocalHapticFeedback provides haptics, content = content)

/** The hairlines above rows, placeholders included, and after the last one, top to bottom. A row hides its own. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.rowRules(): List<SemanticsNode> = onAllNodesWithTagOrdered(ROW_RULE_TAG)

/** The placeholder rows on screen, top to bottom. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.skeletonRows(): List<SemanticsNode> = onAllNodesWithTagOrdered(ROW_SKELETON_TAG)

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.onAllNodesWithTagOrdered(tag: String): List<SemanticsNode> =
    onAllNodes(hasTestTag(tag), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .sortedBy { it.boundsInRoot.top }

/** The grid's placeholder cards on screen, top to bottom and left to right. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.skeletonCards(): List<SemanticsNode> =
    onAllNodes(hasTestTag(CARD_SKELETON_TAG), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .sortedWith(compareBy({ it.boundsInRoot.top.toInt() }, { it.boundsInRoot.left }))

/** The bars drawn in the grid's placeholder cards, top to bottom and left to right. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.skeletonBars(): List<SemanticsNode> =
    onAllNodes(hasTestTag(CARD_SKELETON_BAR_TAG), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .sortedWith(compareBy({ it.boundsInRoot.top.toInt() }, { it.boundsInRoot.left }))

/** A node's height in dp, at the density the test runs at. */
internal fun ComposeUiTest.heightOf(node: SemanticsNode): Float = node.size.height / density.density

/** How many lines a text node laid out, and whether it was cut off, from its own layout. */
internal fun SemanticsNodeInteraction.textLayout(): TextLayoutResult {
    val results = mutableListOf<TextLayoutResult>()
    val node = fetchSemanticsNode()
    val read = node.config[SemanticsActions.GetTextLayoutResult].action
    checkNotNull(read) { "no text layout" }(results)
    return results.single()
}

internal fun ComposeUiTest.frameBounds() = onNodeWithTag(FRAME_TAG).fetchSemanticsNode().boundsInRoot
