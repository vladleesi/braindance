// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import Check
import Close
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_dialog_close
import dev.vladleesi.braindanceapp.resources.library_games_count
import dev.vladleesi.braindanceapp.resources.library_search_clear
import dev.vladleesi.braindanceapp.resources.library_search_label
import dev.vladleesi.braindanceapp.resources.library_search_placeholder
import dev.vladleesi.braindanceapp.resources.library_sort_by
import dev.vladleesi.braindanceapp.resources.library_sort_named
import dev.vladleesi.braindanceapp.system.LibraryViewMode
import dev.vladleesi.braindanceapp.ui.common.PagerState
import dev.vladleesi.braindanceapp.ui.components.AppBottomSheet
import dev.vladleesi.braindanceapp.ui.components.ButtonSize
import dev.vladleesi.braindanceapp.ui.components.SearchBar
import dev.vladleesi.braindanceapp.ui.components.SearchFieldIcon
import dev.vladleesi.braindanceapp.ui.components.TonalIconButton
import dev.vladleesi.braindanceapp.ui.components.rememberAppSheetState
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.icons.ChevronDown
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import dev.vladleesi.braindanceapp.utils.textPlaceholder
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal const val SEARCH_MAX_LENGTH = 100
private val SearchHeight = 44.dp
private val SheetHeaderHeight = 52.dp
private val SheetBottomPadding = 32.dp
private val SortOptionHeight = 56.dp
private val SortOptionTextSize = 16.sp
private val SortCheckSize = 20.dp
private val GrabberWidth = 40.dp
private val GrabberHeight = 4.dp
private val SortIconSize = 16.dp

/**
 * The count the toolbar shows: nothing yet while the first page is read, then the games that match, or the games loaded
 * when the total is not known.
 */
internal fun PagerState<*>?.toolbarCount(loading: Boolean): Int? =
    when {
        loading -> null
        this == null -> 0
        total > 0 -> total
        else -> items.size
    }

/** The sorts a section offers, the first being its default. */
internal fun sortOptions(
    wishlist: Boolean,
    onList: Boolean,
): List<LibrarySort> =
    when {
        wishlist -> listOf(LibrarySort.Release, LibrarySort.Name, LibrarySort.Added)
        else -> listOf(LibrarySort.Added, LibrarySort.Name, LibrarySort.Release)
    }.also { check(!(wishlist && onList)) }

/**
 * The line under the tabs: the game count, the sort button and the view choice (which wrap onto two lines at large
 * text), and the search field at a readable width. The search is a plain field that follows [search]. [menuOpen] is
 * owned by the screen, so Back can close it first. While the first page is read [count] is null and a bar stands where
 * the count goes: the controls are as they will be, and work, so nothing moves when the games arrive.
 */
@Composable
@Suppress("LongParameterList")
internal fun LibraryToolbar(
    count: Int?,
    search: TextFieldState,
    sort: LibrarySort,
    options: List<LibrarySort>,
    onList: Boolean,
    onSort: (LibrarySort) -> Unit,
    view: LibraryViewMode,
    onView: (LibraryViewMode) -> Unit,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onSubmitSearch: () -> Unit,
    modifier: Modifier = Modifier,
    onSearchFocusChanged: (Boolean) -> Unit = {},
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.space3)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(Dimens.space2),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (count == null) {
                CountPlaceholder()
            } else {
                Text(
                    text =
                        pluralStringResource(
                            Res.plurals.library_games_count,
                            count,
                            count.withThousandsSeparators(),
                        ),
                    style = productType.label,
                    color = textMuted,
                )
            }
            // The sort and the view stay together at the end, and wrap together under the count at large text.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Dimens.space1, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(Dimens.space2),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                SortControl(sort, options, onList, onSort, menuOpen, onMenuOpenChange)
                LibraryViewToggle(mode = view, onChoose = onView)
            }
        }
        // The field grows with larger text, so its words are never cut off.
        val fieldHeight = SearchHeight * maxOf(1f, LocalDensity.current.fontScale)
        val label = stringResource(Res.string.library_search_label)
        val clear = stringResource(Res.string.library_search_clear)
        SearchBar(
            state = search,
            onSearch = { onSubmitSearch() },
            placeholder = stringResource(Res.string.library_search_placeholder),
            fieldHeight = fieldHeight,
            modifier =
                Modifier
                    .widthIn(max = Dimens.readableTextWidth)
                    .onFocusChanged { onSearchFocusChanged(it.isFocused) }
                    .semantics { contentDescription = label },
            trailingIcon = {
                if (search.text.isNotEmpty()) {
                    SearchFieldIcon(imageVector = Close, label = clear, onClick = { search.clearText() })
                }
            },
        )
    }
}

/** How many digits the sample the count's bar is measured on has: two, the usual width of a count. */
private const val PLACEHOLDER_COUNT = 88

/**
 * A bar where the count will be. It is laid out as the count is, in its style and on a sample of the usual width, so it
 * is as tall as the count at any text size and the toolbar wraps as the loaded one does. It says nothing to a reader.
 */
@Composable
private fun CountPlaceholder() {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text =
            pluralStringResource(
                Res.plurals.library_games_count,
                PLACEHOLDER_COUNT,
                PLACEHOLDER_COUNT.withThousandsSeparators(),
            ),
        style = productType.label,
        modifier = Modifier.textPlaceholder(visible = true) { layout },
        onTextLayout = { layout = it },
    )
}

@Composable
@Suppress("LongParameterList")
private fun SortControl(
    sort: LibrarySort,
    options: List<LibrarySort>,
    onList: Boolean,
    onSort: (LibrarySort) -> Unit,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
) {
    val current = sort.label(onList)
    val named = stringResource(Res.string.library_sort_named, current)
    val opener = remember { FocusRequester() }
    Box {
        val interactionSource = remember { MutableInteractionSource() }
        Row(
            modifier =
                Modifier
                    .focusRequester(opener)
                    .heightIn(min = Dimens.touchMin)
                    .focusRing(interactionSource.isFocusVisible(), CornerShapes.pill)
                    .clip(CornerShapes.pill)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = { onMenuOpenChange(true) },
                    ).pointerHoverIcon(PointerIcon.Hand)
                    .clearAndSetSemantics { contentDescription = named }
                    .padding(horizontal = Dimens.space1),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space1),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The word "Sort" is in the name a screen reader hears, and not on screen: the value says what it is.
            Text(
                text = current,
                style = productType.label.copy(fontWeight = FontWeight.SemiBold),
                color = foreground,
            )
            Icon(
                imageVector = ChevronDown,
                contentDescription = null,
                tint = foreground,
                modifier = Modifier.size(SortIconSize),
            )
        }
        if (menuOpen) {
            SortSheet(
                sort = sort,
                options = options,
                onList = onList,
                onSort = onSort,
                onClose = {
                    onMenuOpenChange(false)
                    opener.requestFocus()
                },
            )
        }
    }
}

/**
 * The design's "Sort by" sheet: a grabber, the title and Close, then the sorts as radios, one to a line with a rule
 * between them, the current one in bold with a check. A choice sorts at once and the sheet slides away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SortSheet(
    sort: LibrarySort,
    options: List<LibrarySort>,
    onList: Boolean,
    onSort: (LibrarySort) -> Unit,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberAppSheetState()
    val title = stringResource(Res.string.library_sort_by)
    val slideAway = { scope.launch { sheetState.hide() }.invokeOnCompletion { onClose() } }
    AppBottomSheet(
        title = title,
        onDismissRequest = onClose,
        sheetState = sheetState,
        dragHandle = { SortGrabber() },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = Dimens.space4, end = Dimens.space4, bottom = SheetBottomPadding),
            verticalArrangement = Arrangement.spacedBy(Dimens.space2),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = SheetHeaderHeight),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = productType.h2Mobile,
                    color = foreground,
                    modifier = Modifier.weight(1f, fill = false).semantics { heading() },
                )
                TonalIconButton(
                    icon = Close,
                    contentDescription = stringResource(Res.string.library_dialog_close),
                    onClick = { slideAway() },
                    shape = CircleShape,
                    size = ButtonSize.Compact,
                    modifier = Modifier.size(Dimens.touchMin),
                )
            }
            Column(Modifier.fillMaxWidth().selectableGroup()) {
                options.forEachIndexed { index, option ->
                    val chosen = option == sort
                    if (index > 0) Box(Modifier.fillMaxWidth().height(Dimens.one).background(line))
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = SortOptionHeight)
                                .selectable(selected = chosen, role = Role.RadioButton) {
                                    if (!chosen) onSort(option)
                                    slideAway()
                                }.pointerHoverIcon(PointerIcon.Hand)
                                .padding(horizontal = Dimens.space1),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = option.label(onList),
                            style =
                                productType.label.copy(
                                    fontSize = SortOptionTextSize,
                                    fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                            color = foreground,
                            modifier = Modifier.weight(1f),
                        )
                        if (chosen) {
                            Icon(
                                imageVector = Check,
                                contentDescription = null,
                                tint = foreground,
                                modifier = Modifier.size(SortCheckSize),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The sort sheet's grabber, 40 by 4 in the line colour, decoration only: the title is the first thing read. */
@Composable
private fun SortGrabber() {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = Dimens.space2, bottom = Dimens.space2)
                .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(GrabberWidth, GrabberHeight).background(line))
    }
}

@Preview
@Composable
internal fun LibraryToolbarDarkPreview() {
    BraindanceTheme {
        Box(Modifier.padding(Dimens.space4)) {
            LibraryToolbar(
                count = 1234,
                search = TextFieldState("zel"),
                sort = LibrarySort.Added,
                options = sortOptions(wishlist = false, onList = false),
                onList = false,
                onSort = {},
                view = LibraryViewMode.Grid,
                onView = {},
                menuOpen = false,
                onMenuOpenChange = {},
                onSubmitSearch = {},
            )
        }
    }
}

@Preview
@Composable
internal fun LibraryToolbarLightPreview() {
    BraindanceTheme(darkTheme = false) {
        Box(Modifier.padding(Dimens.space4)) {
            LibraryToolbar(
                count = 1,
                search = TextFieldState(),
                sort = LibrarySort.Release,
                options = sortOptions(wishlist = true, onList = false),
                onList = false,
                onSort = {},
                view = LibraryViewMode.Grid,
                onView = {},
                menuOpen = false,
                onMenuOpenChange = {},
                onSubmitSearch = {},
            )
        }
    }
}
