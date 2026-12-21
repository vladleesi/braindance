// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.library

import Check
import Heart
import Plus
import androidx.compose.animation.core.snap
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryCaps
import dev.vladleesi.braindanceapp.data.repository.LibraryFailure
import dev.vladleesi.braindanceapp.data.repository.LibraryNotice
import dev.vladleesi.braindanceapp.data.repository.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.repository.LibraryRepository
import dev.vladleesi.braindanceapp.data.repository.ListSummary
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_failed
import dev.vladleesi.braindanceapp.resources.library_games_count
import dev.vladleesi.braindanceapp.resources.library_lists_cap
import dev.vladleesi.braindanceapp.resources.library_picker_any_number
import dev.vladleesi.braindanceapp.resources.library_picker_close
import dev.vladleesi.braindanceapp.resources.library_picker_create
import dev.vladleesi.braindanceapp.resources.library_picker_done
import dev.vladleesi.braindanceapp.resources.library_picker_header
import dev.vladleesi.braindanceapp.resources.library_picker_hint_backlog
import dev.vladleesi.braindanceapp.resources.library_picker_hint_completed
import dev.vladleesi.braindanceapp.resources.library_picker_hint_dropped
import dev.vladleesi.braindanceapp.resources.library_picker_hint_paused
import dev.vladleesi.braindanceapp.resources.library_picker_hint_playing
import dev.vladleesi.braindanceapp.resources.library_picker_label_add
import dev.vladleesi.braindanceapp.resources.library_picker_label_in
import dev.vladleesi.braindanceapp.resources.library_picker_list_name
import dev.vladleesi.braindanceapp.resources.library_picker_lists
import dev.vladleesi.braindanceapp.resources.library_picker_loading
import dev.vladleesi.braindanceapp.resources.library_picker_new_list
import dev.vladleesi.braindanceapp.resources.library_picker_option
import dev.vladleesi.braindanceapp.resources.library_picker_pick_one
import dev.vladleesi.braindanceapp.resources.library_picker_remove_collection
import dev.vladleesi.braindanceapp.resources.library_picker_remove_from_list
import dev.vladleesi.braindanceapp.resources.library_picker_remove_wishlist
import dev.vladleesi.braindanceapp.resources.library_picker_saved
import dev.vladleesi.braindanceapp.resources.library_picker_status
import dev.vladleesi.braindanceapp.resources.library_picker_title
import dev.vladleesi.braindanceapp.resources.library_picker_title_unavailable
import dev.vladleesi.braindanceapp.resources.library_picker_wishlist_note
import dev.vladleesi.braindanceapp.resources.library_try_again
import dev.vladleesi.braindanceapp.system.prefersReducedMotion
import dev.vladleesi.braindanceapp.ui.components.ModalCoverEffect
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.danger
import dev.vladleesi.braindanceapp.ui.style.divider
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.icons.MinusCircle
import dev.vladleesi.braindanceapp.ui.style.inverse
import dev.vladleesi.braindanceapp.ui.style.inverseText
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.shimmer
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.ui.viewmodels.CollectionPickerViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.ListFormProblem
import dev.vladleesi.braindanceapp.ui.viewmodels.PickerList
import dev.vladleesi.braindanceapp.ui.viewmodels.PickerState
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.material3.MaterialTheme as Material3Theme

private val PickerStatuses =
    listOf(
        LibraryStatus.Playing,
        LibraryStatus.Completed,
        LibraryStatus.Backlog,
        LibraryStatus.Paused,
        LibraryStatus.Dropped,
    )
private val RowHeight = 48.dp
private val CoverWidth = 40.dp
private val CoverHeight = 53.dp

/** The column of a row's mark: a status's round mark, and the icons and list boxes centred in the same width. */
private val MarkSize = 28.dp
private val MarkStroke = 1.5.dp
private val MarkIconSize = 14.dp
private val RowIconSize = 16.dp
private val BoxSize = 18.dp
private val BoxShape = RoundedCornerShape(5.dp)

/** How far a row's text sits in from its tinted edge, which the headings, the dividers and the footer line up with. */
private val RowInset = Dimens.space3
private val HandleWidth = 36.dp
private val HandleHeight = 4.dp

/**
 * Opens the picker for [target] over the screen as a bottom sheet, while [target] is not null. The host owns the
 * view model's life around the sheet: it opens it for the game, closes it with the sheet, closes the sheet when the
 * account that opened it ends, shows a failure that arrives while it is open inside it, and gives focus back.
 */
@Composable
internal fun CollectionPicker(
    target: PickerTarget?,
    viewModel: CollectionPickerViewModel,
    repository: LibraryRepository,
    onClose: () -> Unit,
) {
    if (target == null) return
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notice by repository.notice.collectAsStateWithLifecycle()
    // A failure that was already there when the picker opened is the toast's, not the picker's.
    val noticeAtOpen = remember(target) { repository.notice.value?.id }
    var failureId by remember(target) { mutableStateOf<Int?>(null) }
    var seenOpen by remember(target) { mutableStateOf(false) }
    LaunchedEffect(target) { viewModel.open(target.gameId, target.expected) }
    LaunchedEffect(notice) {
        val current = notice
        failureId =
            if (current != null && current.id != noticeAtOpen && current.content is LibraryNoticeContent.Failed) {
                current.id
            } else {
                null
            }
    }
    val close: () -> Unit = {
        failureId?.let { id -> if (repository.notice.value?.id == id) repository.dismiss(id) }
        viewModel.close()
        onClose()
        target.opener?.requestFocus()
    }
    val shown = state.takeIf { it.gameIdOrNull() == target.gameId } ?: target.firstState()
    LaunchedEffect(state) {
        if (state !is PickerState.Closed) {
            seenOpen = true
        } else if (seenOpen) {
            // The account that opened it ended: the sheet closes, and never opens for the next one.
            onClose()
        }
    }
    val inline = notice?.takeIf { it.id == failureId }
    CollectionPickerSheet(
        target = target,
        state = shown,
        failure = inline,
        actions =
            PickerActions(
                onPickStatus = viewModel::pickStatus,
                onToggleList = viewModel::toggleList,
                onCreateList = viewModel::createList,
                onRemoveFromCollection = viewModel::removeFromCollection,
                onRemoveFromWishlist = viewModel::removeFromWishlist,
                onRemoveFromList = viewModel::removeFromList,
                onRetry = viewModel::retry,
                onDone = close,
                onClose = close,
            ),
    )
}

/**
 * What the sheet shows in its first frame, before the view model has taken the game: ready, as the view model will
 * be, when the opener knew where the game stands, with the lists still to come. Without that, it waits.
 */
private fun PickerTarget.firstState(): PickerState =
    expected?.let { standing ->
        PickerState.Open(
            gameId = gameId,
            standing = standing,
            lists = emptyList(),
            listsKnown = false,
            listsFailed = false,
            canCreateList = false,
            caps = null,
        )
    } ?: PickerState.Loading(gameId)

private fun PickerState.gameIdOrNull(): Long? =
    when (this) {
        PickerState.Closed -> null
        is PickerState.Loading -> gameId
        is PickerState.Failed -> gameId
        is PickerState.Open -> gameId
    }

/** The sheet around [CollectionPickerContent]: its look, its motion, its name for screen readers, and its cover. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CollectionPickerSheet(
    target: PickerTarget,
    state: PickerState,
    failure: LibraryNotice?,
    actions: PickerActions,
) {
    ModalCoverEffect()
    val indication = LocalIndication.current
    val selection = LocalTextSelectionColors.current
    val scope = rememberCoroutineScope()
    val sheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    val title =
        target.title?.let { stringResource(Res.string.library_picker_title, it) }
            ?: stringResource(Res.string.library_picker_title_unavailable)
    val sheet: @Composable () -> Unit = {
        ModalBottomSheet(
            onDismissRequest = actions.onClose,
            sheetState = sheetState,
            // M3 names the sheet "Bottom Sheet" on its own surface, so the pane title goes on the same node.
            modifier = Modifier.semantics { paneTitle = title },
            shape = CornerShapes.sheetTop,
            containerColor = surface,
            contentColor = foreground,
            dragHandle = { DragHandle() },
        ) {
            // M3's theme replaces the app's indication and selection colours, so they come back inside.
            CompositionLocalProvider(LocalIndication provides indication, LocalTextSelectionColors provides selection) {
                CollectionPickerContent(
                    target = target,
                    state = state,
                    failure = failure,
                    actions =
                        PickerActions(
                            onPickStatus = actions.onPickStatus,
                            onToggleList = actions.onToggleList,
                            onCreateList = actions.onCreateList,
                            onRemoveFromCollection = actions.onRemoveFromCollection,
                            onRemoveFromWishlist = actions.onRemoveFromWishlist,
                            // It saves at once, and the sheet closes as Done closes it, while the toast offers Undo.
                            onRemoveFromList = { listId ->
                                actions.onRemoveFromList(listId)
                                scope.launch { sheetState.hide() }.invokeOnCompletion { actions.onDone() }
                            },
                            onRetry = actions.onRetry,
                            onDone = { scope.launch { sheetState.hide() }.invokeOnCompletion { actions.onDone() } },
                            onClose = actions.onClose,
                        ),
                )
            }
        }
    }
    if (prefersReducedMotion()) {
        Material3Theme(motionScheme = SnapMotionScheme, content = sheet)
    } else {
        sheet()
    }
}

/** A motion scheme whose every spec jumps to the end, so the sheet does not slide for a person who asked for less. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private object SnapMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec() = snap<T>()

    override fun <T> fastSpatialSpec() = snap<T>()

    override fun <T> slowSpatialSpec() = snap<T>()

    override fun <T> defaultEffectsSpec() = snap<T>()

    override fun <T> fastEffectsSpec() = snap<T>()

    override fun <T> slowEffectsSpec() = snap<T>()
}

/** The grabber, decoration only: the sheet's heading is the first thing a screen reader reaches. */
@Composable
private fun DragHandle() {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.space3).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(HandleWidth, HandleHeight).clip(CornerShapes.pill).background(textMuted))
    }
}

/**
 * What the sheet holds. [state] is for [target]'s game: Loading shows the shape of the footer the opener expects
 * with the statuses and Remove disabled, Failed offers to try again or close, Open is the picker itself. [failure] is a
 * write that failed while it is open.
 */
@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod")
internal fun CollectionPickerContent(
    target: PickerTarget,
    state: PickerState,
    failure: LibraryNotice?,
    actions: PickerActions,
    modifier: Modifier = Modifier,
) {
    val open = state as? PickerState.Open
    val standing = open?.standing ?: target.expected
    val enabled = open != null
    val newListFocus = remember { FocusRequester() }
    val rowFocus = remember { mutableMapOf<String, FocusRequester>() }
    var creating by remember { mutableStateOf(false) }
    var focusAfterCreate by remember { mutableStateOf(false) }
    val listCount = open?.lists?.size ?: 0
    LaunchedEffect(listCount, focusAfterCreate) {
        if (!focusAfterCreate) return@LaunchedEffect
        focusAfterCreate = false
        val room = open?.canCreateList == true
        if (room) {
            newListFocus.requestFocus()
        } else {
            open?.lists?.lastOrNull()?.let {
                rowFocus[it.list.id]?.requestFocus()
            }
        }
    }
    LazyColumn(
        modifier = modifier.fillMaxWidth().navigationBarsPadding(),
        contentPadding =
            PaddingValues(
                horizontal = Dimens.space2,
                vertical = Dimens.space2,
            ),
        verticalArrangement = Arrangement.spacedBy(Dimens.space3),
    ) {
        item(key = "header") {
            PickerHeader(
                target = target,
                inCollection = standing is GameStanding.InCollection,
                modifier = Modifier.padding(horizontal = RowInset),
            )
        }
        if (state is PickerState.Failed) {
            item(key = "failed") { FailedBlock(actions, Modifier.padding(horizontal = RowInset)) }
            return@LazyColumn
        }
        failure?.let { notice ->
            item(key = "failure") {
                Box(Modifier.padding(horizontal = RowInset)) {
                    LibraryProblemText(text = (notice.content as LibraryNoticeContent.Failed).failure.pickerText())
                }
            }
        }
        target.fromList?.let { list ->
            // Ready before the lists are read, and gone once they say the game is no longer on this one.
            val off = open?.listsKnown == true && open.lists.none { it.list.id == list.id && it.ticked }
            if (!off) {
                item(key = "remove-from-list") {
                    ActionRow(
                        icon = MinusCircle,
                        text = stringResource(Res.string.library_picker_remove_from_list, list.name),
                        enabled = enabled,
                    ) { actions.onRemoveFromList(list.id) }
                }
                item(key = "divider0") { Divider() }
            }
        }
        if (standing == GameStanding.OnWishlist) {
            item(key = "note") { WishlistNote() }
        }
        item(key = "status") { SectionTitle(Res.string.library_picker_status, Res.string.library_picker_pick_one) }
        item(key = "statuses") {
            val selected = (standing as? GameStanding.InCollection)?.status
            Column(modifier = Modifier.selectableGroup()) {
                for (status in PickerStatuses) {
                    StatusRow(status, selected == status, enabled) { actions.onPickStatus(status) }
                }
            }
        }
        item(key = "divider1") { Divider() }
        item(key = "lists") { SectionTitle(Res.string.library_picker_lists, Res.string.library_picker_any_number) }
        // The list names are on hand once the overview is read, and their ticks once the game is: until then each
        // keeps its row, so nothing moves when the ticks arrive.
        val caps = open?.caps
        if (open?.listsFailed == true) {
            // Only the lists failed: the statuses above still work, and Done below still closes.
            item(key = "lists-failed") {
                FailedBlock(actions, Modifier.padding(horizontal = RowInset), withClose = false)
            }
        } else if (open == null || caps == null) {
            item(key = "list-skeleton") { ListSkeleton() }
        } else {
            item(key = "list-rows") {
                Column {
                    for (row in open.lists) {
                        ListRow(row, open.listsKnown, rowFocus.getOrPut(row.list.id) { FocusRequester() }) {
                            actions.onToggleList(row.list.id)
                        }
                    }
                }
            }
            item(key = "new-list") {
                NewListRow(
                    canCreate = open.canCreateList,
                    cap = caps.lists,
                    creating = creating,
                    newListFocus = newListFocus,
                    onStart = { creating = true },
                    onCreate = { name ->
                        val problem = actions.onCreateList(name)
                        if (problem == null) {
                            creating = false
                            focusAfterCreate = true
                        }
                        problem
                    },
                )
            }
        }
        item(key = "divider2") { Divider() }
        item(key = "footer") { Footer(standing, enabled, actions) }
    }
}

@Composable
private fun PickerHeader(
    target: PickerTarget,
    inCollection: Boolean,
    modifier: Modifier = Modifier,
) {
    val label =
        stringResource(if (inCollection) Res.string.library_picker_label_in else Res.string.library_picker_label_add)
    val name = target.title ?: stringResource(Res.string.library_picker_title_unavailable)
    val named = stringResource(Res.string.library_picker_header, label, name)
    Row(
        modifier =
            modifier.fillMaxWidth().clearAndSetSemantics {
                heading()
                contentDescription = named
            },
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!target.adult && !target.coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = target.coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(CoverWidth, CoverHeight).clip(CornerShapes.thumbnail).background(control),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = productType.caption, color = textMuted)
            Text(
                text = name,
                style = productType.bodyMobile.copy(fontWeight = FontWeight.Bold),
                color = foreground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FailedBlock(
    actions: PickerActions,
    modifier: Modifier = Modifier,
    withClose: Boolean = true,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space3)) {
        Text(text = stringResource(Res.string.library_failed), style = productType.body, color = foreground)
        TonalButton(onClick = actions.onRetry, modifier = Modifier.fillMaxWidth()) {
            Text(text = stringResource(Res.string.library_try_again), style = productType.label)
        }
        if (withClose) {
            TonalButton(onClick = actions.onClose, modifier = Modifier.fillMaxWidth()) {
                Text(text = stringResource(Res.string.library_picker_close), style = productType.label)
            }
        }
    }
}

@Composable
private fun SectionTitle(
    title: org.jetbrains.compose.resources.StringResource,
    caption: org.jetbrains.compose.resources.StringResource,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = RowInset),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = stringResource(title), style = productType.meta, color = textMuted)
        Text(text = stringResource(caption), style = productType.caption, color = textMuted)
    }
}

@Composable
private fun Divider() {
    Box(
        Modifier
            .padding(horizontal = RowInset)
            .fillMaxWidth()
            .height(Dimens.one)
            .background(divider),
    )
}

/** The wishlist's note: a tinted box with the heart, which says a status moves the game to the collection. */
@Composable
private fun WishlistNote() {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(CornerShapes.row)
                .background(control)
                .padding(horizontal = RowInset, vertical = Dimens.space3),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Heart, contentDescription = null, tint = textMuted, modifier = Modifier.size(RowIconSize))
        Text(
            text = stringResource(Res.string.library_picker_wishlist_note),
            style = productType.label,
            color = textMuted,
        )
    }
}

/** A row that does one thing at once, its icon in the marks' column: taking the game off the list it was shown on. */
@Composable
private fun ActionRow(
    icon: ImageVector,
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = RowHeight)
                .clip(CornerShapes.row)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = RowInset),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(MarkSize), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = textMuted, modifier = Modifier.size(RowIconSize))
        }
        Text(text = text, style = productType.label, color = if (enabled) foreground else textMuted)
    }
}

/**
 * A status's round mark, its icon inside. An open line around a muted icon, or filled with the inverse colour when
 * it is the game's status.
 */
@Composable
private fun StatusMark(
    status: LibraryStatus,
    chosen: Boolean,
) {
    Box(
        modifier =
            Modifier
                .size(MarkSize)
                .clip(CircleShape)
                .background(if (chosen) inverse else Color.Transparent)
                .border(MarkStroke, if (chosen) inverse else line, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            status.icon(),
            contentDescription = null,
            tint = if (chosen) inverseText else textMuted,
            modifier = Modifier.size(MarkIconSize),
        )
    }
}

@Composable
private fun StatusRow(
    status: LibraryStatus,
    chosen: Boolean,
    enabled: Boolean,
    onPick: () -> Unit,
) {
    val label = status.label()
    val hint = stringResource(status.hint())
    val named = stringResource(Res.string.library_picker_option, label, hint)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = RowHeight)
                .clip(CornerShapes.row)
                .background(if (chosen) control else Color.Transparent)
                .selectable(selected = chosen, enabled = enabled, role = Role.RadioButton) { if (!chosen) onPick() }
                .clearAndSetSemantics { contentDescription = named }
                .padding(horizontal = RowInset),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusMark(status, chosen)
        Text(
            text = label,
            style = productType.label.copy(fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium),
            color = foreground,
        )
        Text(
            text = hint,
            style = productType.caption,
            color = textMuted,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun LibraryStatus.hint() =
    when (this) {
        LibraryStatus.Playing -> Res.string.library_picker_hint_playing
        LibraryStatus.Completed -> Res.string.library_picker_hint_completed
        LibraryStatus.Backlog -> Res.string.library_picker_hint_backlog
        LibraryStatus.Paused -> Res.string.library_picker_hint_paused
        LibraryStatus.Dropped -> Res.string.library_picker_hint_dropped
        LibraryStatus.Wishlist -> Res.string.library_picker_hint_dropped
    }

@Composable
private fun ListRow(
    row: PickerList,
    known: Boolean,
    focus: FocusRequester,
    onToggle: () -> Unit,
) {
    val ticked = known && row.ticked
    val games =
        pluralStringResource(
            Res.plurals.library_games_count,
            row.list.gameCount,
            row.list.gameCount.withThousandsSeparators(),
        )
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = RowHeight)
                .clip(CornerShapes.row)
                .focusRequester(focus)
                .toggleable(value = ticked, enabled = known, role = Role.Checkbox) { onToggle() }
                .clearAndSetSemantics { contentDescription = "${row.list.name}, $games" }
                .padding(horizontal = RowInset),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Centred in the marks' column, so the boxes line up with the status marks above them.
        Box(Modifier.size(MarkSize), contentAlignment = Alignment.Center) {
            Box(
                modifier =
                    Modifier
                        .size(BoxSize)
                        .clip(BoxShape)
                        .background(if (ticked) inverse else Color.Transparent)
                        .border(Dimens.focusStroke, if (ticked) inverse else line, BoxShape),
                contentAlignment = Alignment.Center,
            ) {
                if (ticked) {
                    Icon(Check, contentDescription = null, tint = inverseText, modifier = Modifier.size(MarkIconSize))
                }
            }
        }
        Text(
            text = row.list.name,
            style = productType.label,
            color = foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(text = games, style = productType.caption, color = textMuted)
    }
}

@Composable
private fun ListSkeleton() {
    val loading = stringResource(Res.string.library_picker_loading)
    Column(
        modifier = Modifier.padding(horizontal = RowInset).semantics { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(Dimens.space3),
    ) {
        repeat(2) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(RowHeight - Dimens.space3)
                    .clip(CornerShapes.row)
                    .background(shimmer),
            )
        }
    }
}

@Composable
@Suppress("LongParameterList")
private fun NewListRow(
    canCreate: Boolean,
    cap: Int,
    creating: Boolean,
    newListFocus: FocusRequester,
    onStart: () -> Unit,
    onCreate: (String) -> ListFormProblem?,
) {
    if (!canCreate) {
        Text(
            text = stringResource(Res.string.library_lists_cap, cap.withThousandsSeparators()),
            style = productType.label,
            color = textMuted,
            modifier = Modifier.padding(horizontal = RowInset),
        )
        return
    }
    if (!creating) {
        val interaction = remember { MutableInteractionSource() }
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = RowHeight)
                    .clip(CornerShapes.row)
                    .focusRequester(newListFocus)
                    .clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                    ) {
                        onStart()
                    }.padding(horizontal = RowInset),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(MarkSize), contentAlignment = Alignment.Center) {
                Icon(Plus, contentDescription = null, tint = textMuted, modifier = Modifier.size(RowIconSize))
            }
            Text(
                text = stringResource(Res.string.library_picker_new_list),
                style = productType.label,
                color = textMuted,
            )
        }
        return
    }
    val name = rememberTextFieldState()
    var problem by remember { mutableStateOf<ListFormProblem?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val submit = { problem = onCreate(name.text.toString()) }
    Column(
        modifier = Modifier.padding(horizontal = RowInset),
        verticalArrangement = Arrangement.spacedBy(Dimens.space2),
    ) {
        LibraryTextField(
            state = name,
            label = stringResource(Res.string.library_picker_list_name),
            maxLength = LibraryRules.MAX_NAME_LENGTH,
            invalid = problem != null,
            imeAction = ImeAction.Done,
            focusRequester = focus,
            onDone = submit,
        )
        TonalButton(onClick = submit, modifier = Modifier.fillMaxWidth()) {
            Text(text = stringResource(Res.string.library_picker_create), style = productType.label)
        }
        problem?.let { LibraryProblemText(it.text()) }
    }
}

@Composable
private fun Footer(
    standing: GameStanding?,
    enabled: Boolean,
    actions: PickerActions,
) {
    Column(
        modifier = Modifier.padding(horizontal = RowInset),
        verticalArrangement = Arrangement.spacedBy(Dimens.space2),
    ) {
        when (standing) {
            is GameStanding.InCollection ->
                RemoveButton(Res.string.library_picker_remove_collection, enabled, actions.onRemoveFromCollection)
            GameStanding.OnWishlist ->
                RemoveButton(Res.string.library_picker_remove_wishlist, enabled, actions.onRemoveFromWishlist)
            else ->
                Text(
                    text = stringResource(Res.string.library_picker_saved),
                    style = productType.caption,
                    color = textMuted,
                )
        }
        TonalButton(onClick = actions.onDone, modifier = Modifier.fillMaxWidth().heightIn(min = RowHeight)) {
            Text(text = stringResource(Res.string.library_picker_done), style = productType.label)
        }
    }
}

@Composable
private fun RemoveButton(
    text: StringResource,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.touchMin)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = stringResource(text),
            style = productType.label,
            color = if (enabled) danger else textMuted,
        )
    }
}

@Composable
private fun LibraryFailure.pickerText(): String = LibraryNoticeContent.Failed(this).text()

private val PreviewTarget =
    PickerTarget(
        gameId = PREVIEW_GAME_ID,
        title = "Hades II",
        coverUrl = null,
        adult = false,
        expected = GameStanding.InCollection(LibraryStatus.Playing),
        opener = null,
    )

private const val PREVIEW_GAME_ID = 7L
private const val PREVIEW_GAMES_CAP = 5_000
private const val PREVIEW_LISTS_CAP = 50
private const val PREVIEW_PER_LIST_CAP = 500
private const val PREVIEW_COOP_GAMES = 12
private const val PREVIEW_SHORT_GAMES = 4
private val PreviewCaps =
    LibraryCaps(
        games = PREVIEW_GAMES_CAP,
        lists = PREVIEW_LISTS_CAP,
        gamesPerList = PREVIEW_PER_LIST_CAP,
        listGamesTotal = PREVIEW_GAMES_CAP,
    )

private val PreviewOpen =
    PickerState.Open(
        gameId = PREVIEW_GAME_ID,
        standing = GameStanding.InCollection(LibraryStatus.Playing),
        lists =
            listOf(
                PickerList(ListSummary("a", "Co-op nights", null, PREVIEW_COOP_GAMES, emptyList()), ticked = true),
                PickerList(ListSummary("b", "Short games", null, PREVIEW_SHORT_GAMES, emptyList()), ticked = false),
            ),
        listsKnown = true,
        listsFailed = false,
        canCreateList = true,
        caps = PreviewCaps,
    )

private val NoPickerActions =
    PickerActions(
        onPickStatus = {},
        onToggleList = {},
        onCreateList = { null },
        onRemoveFromCollection = {},
        onRemoveFromWishlist = {},
        onRemoveFromList = {},
        onRetry = {},
        onDone = {},
        onClose = {},
    )

private val PreviewSheetHeight = 640.dp

@Composable
private fun PickerPreviewFrame(
    darkTheme: Boolean,
    state: PickerState,
) {
    BraindanceTheme(darkTheme = darkTheme) {
        Box(Modifier.background(surface)) {
            CollectionPickerContent(
                target = PreviewTarget,
                state = state,
                failure = null,
                actions = NoPickerActions,
                modifier = Modifier.height(PreviewSheetHeight),
            )
        }
    }
}

@Preview
@Composable
internal fun CollectionPickerContentPreview() = PickerPreviewFrame(darkTheme = true, state = PreviewOpen)

@Preview
@Composable
internal fun CollectionPickerContentLightPreview() = PickerPreviewFrame(darkTheme = false, state = PreviewOpen)

@Preview
@Composable
internal fun CollectionPickerLoadingPreview() =
    PickerPreviewFrame(darkTheme = true, state = PickerState.Loading(PREVIEW_GAME_ID))

@Preview
@Composable
internal fun CollectionPickerFailedPreview() =
    PickerPreviewFrame(darkTheme = false, state = PickerState.Failed(PREVIEW_GAME_ID))
