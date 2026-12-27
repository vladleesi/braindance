// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import Check
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryNotice
import dev.vladleesi.braindanceapp.data.library.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_notice_undo
import dev.vladleesi.braindanceapp.resources.library_notice_view_list
import dev.vladleesi.braindanceapp.system.prefersReducedMotion
import dev.vladleesi.braindanceapp.ui.components.LocalModalCover
import dev.vladleesi.braindanceapp.ui.components.LocalOverlayHost
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.icons.AlertCircle
import dev.vladleesi.braindanceapp.ui.style.inverse
import dev.vladleesi.braindanceapp.ui.style.inverseText
import dev.vladleesi.braindanceapp.ui.style.productType
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** How long a toast with an action stays, before the system's own wish for more time. */
internal val ACTION_NOTICE = 6.seconds

/** How long a toast without an action stays. */
internal val PLAIN_NOTICE = 4.seconds

/** The wait before a toast shows, so a screen that is still moving in has settled (route changes take 300 ms). */
internal val NOTICE_SETTLE = 350.milliseconds

/** Names the toast, for the test that it is a pill. */
internal const val NOTICE_TAG = "library-notice"
private val TICK = 100.milliseconds
private const val FADE_MILLIS = 120
private val IconSize = 20.dp
private const val MAX_LINES = 3

/** What a notice offers beside its words. */
private sealed interface NoticeAction {
    data object Undo : NoticeAction

    data class ViewList(
        val listId: String,
    ) : NoticeAction
}

private fun LibraryNotice.action(): NoticeAction? {
    val shown = content
    return when {
        canUndo -> NoticeAction.Undo
        shown is LibraryNoticeContent.AddedToList -> NoticeAction.ViewList(shown.listId)
        else -> null
    }
}

/**
 * Shows the library's latest notice as a toast: an inverse pill with the words and its action, 6 seconds with an action
 * and 4 without (longer when the system asks for more time to act). It is held, with its timer not started, while
 * anything covers the screen (the picker, a dialog, a media viewer) or the app is not resumed, and shows 350 ms after
 * it is free: the same notice, in full. A newer notice replaces the shown one at once. The timer stops while the action
 * has focus or is pressed. When it ends, the notice is dismissed. [onViewList] opens a list.
 */
@Composable
internal fun LibraryNoticeHost(
    repository: LibraryRepository,
    onViewList: (listId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val notice by repository.notice.collectAsStateWithLifecycle()
    val covered = LocalModalCover.current?.isCovered == true || LocalOverlayHost.current?.content != null
    val resumed =
        LocalLifecycleOwner.current.lifecycle
            .currentStateAsState()
            .value
            .isAtLeast(Lifecycle.State.RESUMED)
    val hold = covered || !resumed
    var shownId by remember { mutableStateOf<Int?>(null) }
    var actionHeld by remember { mutableStateOf(false) }
    val accessibility = LocalAccessibilityManager.current
    val paused by rememberUpdatedState(actionHeld)
    LaunchedEffect(notice?.id, hold) {
        val current = notice
        if (current == null || hold) {
            shownId = null
            return@LaunchedEffect
        }
        // A toast already on screen is replaced at once: only a first one waits for the screen to settle.
        if (shownId == null) delay(NOTICE_SETTLE)
        shownId = current.id
        val base = if (current.action() != null) ACTION_NOTICE else PLAIN_NOTICE
        var remaining =
            accessibility
                ?.calculateRecommendedTimeoutMillis(
                    originalTimeoutMillis = base.inWholeMilliseconds,
                    containsIcons = true,
                    containsText = true,
                    containsControls = current.action() != null,
                )?.milliseconds ?: base
        while (remaining > Duration.ZERO) {
            delay(TICK)
            if (!paused) remaining -= TICK
        }
        repository.dismiss(current.id)
    }
    val showing = notice?.takeIf { it.id == shownId }
    var last by remember { mutableStateOf<LibraryNotice?>(null) }
    if (showing != null) last = showing
    val still = prefersReducedMotion()
    AnimatedVisibility(
        visible = showing != null,
        modifier = modifier,
        enter = if (still) EnterTransition.None else fadeIn(tween(FADE_MILLIS)),
        exit = if (still) ExitTransition.None else fadeOut(tween(FADE_MILLIS)),
    ) {
        (showing ?: last)?.let { shown ->
            NoticePill(
                notice = shown,
                onUndo = { repository.undo(shown.id) },
                onViewList = { listId ->
                    repository.dismiss(shown.id)
                    onViewList(listId)
                },
                onActionHeld = { actionHeld = it },
            )
        }
    }
}

@Composable
private fun NoticePill(
    notice: LibraryNotice,
    onUndo: () -> Unit,
    onViewList: (String) -> Unit,
    onActionHeld: (Boolean) -> Unit,
) {
    val failed = notice.content is LibraryNoticeContent.Failed
    val action = notice.action()
    Row(
        modifier =
            Modifier
                .widthIn(max = Dimens.authFormWidth)
                .background(inverse, CornerShapes.pill)
                .testTag(NOTICE_TAG)
                .padding(start = Dimens.space5, end = Dimens.space2),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (failed) AlertCircle else Check,
            contentDescription = null,
            tint = inverseText,
            modifier = Modifier.size(IconSize),
        )
        Text(
            text = notice.content.text(),
            style = productType.label,
            color = inverseText,
            maxLines = MAX_LINES,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .weight(1f, fill = false)
                    .padding(vertical = Dimens.space3)
                    .semantics { liveRegion = LiveRegionMode.Polite },
        )
        when (action) {
            NoticeAction.Undo ->
                NoticeButton(stringResource(Res.string.library_notice_undo), onUndo, onActionHeld)
            is NoticeAction.ViewList ->
                NoticeButton(
                    stringResource(Res.string.library_notice_view_list),
                    { onViewList(action.listId) },
                    onActionHeld,
                )
            null -> Unit
        }
    }
}

@Composable
private fun NoticeButton(
    label: String,
    onClick: () -> Unit,
    onHeld: (Boolean) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    LaunchedEffect(pressed, focused) { onHeld(pressed || focused) }
    // A button that leaves, such as when a newer notice replaces its toast, no longer holds the timer.
    DisposableEffect(Unit) { onDispose { onHeld(false) } }
    Row(
        modifier =
            Modifier
                .heightIn(min = Dimens.touchMin)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ).padding(horizontal = Dimens.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = productType.label.copy(fontWeight = FontWeight.SemiBold),
            color = inverseText,
            maxLines = 1,
        )
    }
}

@Composable
private fun NoticePreviewFrame(
    darkTheme: Boolean,
    notice: LibraryNotice,
) {
    BraindanceTheme(darkTheme = darkTheme) {
        Box(Modifier.padding(Dimens.space4)) {
            NoticePill(notice = notice, onUndo = {}, onViewList = {}, onActionHeld = {})
        }
    }
}

@Preview
@Composable
internal fun LibraryNoticeWithActionPreview() =
    NoticePreviewFrame(
        darkTheme = true,
        notice = LibraryNotice(1, LibraryNoticeContent.AddedToStatus(LibraryStatus.Playing), canUndo = true),
    )

@Preview
@Composable
internal fun LibraryNoticePlainLightPreview() =
    NoticePreviewFrame(
        darkTheme = false,
        notice = LibraryNotice(2, LibraryNoticeContent.Failed(LibraryFailure.Network), canUndo = false),
    )
