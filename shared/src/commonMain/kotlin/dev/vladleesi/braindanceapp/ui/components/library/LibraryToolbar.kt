// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.library

import Close
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.repository.LibrarySort
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_games_count
import dev.vladleesi.braindanceapp.resources.library_search_clear
import dev.vladleesi.braindanceapp.resources.library_search_label
import dev.vladleesi.braindanceapp.resources.library_search_placeholder
import dev.vladleesi.braindanceapp.resources.library_sort_label
import dev.vladleesi.braindanceapp.resources.library_sort_named
import dev.vladleesi.braindanceapp.ui.components.SearchBar
import dev.vladleesi.braindanceapp.ui.components.SearchFieldIcon
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.icons.ChevronDown
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal const val SEARCH_MAX_LENGTH = 100
private val SearchHeight = 44.dp
private val RadioSize = 18.dp
private val RadioDotSize = 8.dp
private val SortIconSize = 16.dp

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
 * The line under the tabs: the game count and the sort button (which wrap onto two lines at large text), and the
 * search field at a readable width. The search is a plain field that follows [search]. [menuOpen] is owned by the
 * screen, so Back can close it first.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
@Suppress("LongParameterList")
internal fun LibraryToolbar(
    count: Int,
    search: TextFieldState,
    sort: LibrarySort,
    options: List<LibrarySort>,
    onList: Boolean,
    onSort: (LibrarySort) -> Unit,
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
            Text(
                text =
                    pluralStringResource(Res.plurals.library_games_count, count, count.withThousandsSeparators()),
                style = productType.label,
                color = textMuted,
            )
            SortControl(sort, options, onList, onSort, menuOpen, onMenuOpenChange)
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
    Box {
        val interactionSource = remember { MutableInteractionSource() }
        Row(
            modifier =
                Modifier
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
                    .padding(horizontal = Dimens.space2),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space1),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = stringResource(Res.string.library_sort_label), style = productType.label, color = textMuted)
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
        DropdownMenu(expanded = menuOpen, onDismissRequest = { onMenuOpenChange(false) }) {
            for (option in options) {
                val chosen = option == sort
                DropdownMenuItem(
                    onClick = {
                        onSort(option)
                        onMenuOpenChange(false)
                    },
                    modifier =
                        Modifier.semantics(mergeDescendants = true) {
                            role = Role.RadioButton
                            selected = chosen
                        },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioDot(chosen)
                        Text(
                            text = option.label(onList),
                            style = productType.label,
                            color = foreground,
                            modifier = Modifier.padding(start = Dimens.space3),
                        )
                    }
                }
            }
        }
    }
}

/** A ring with a dot inside when [chosen], for a choice of one that colour alone must not carry. */
@Composable
internal fun RadioDot(
    chosen: Boolean,
    modifier: Modifier = Modifier,
    color: Color = foreground,
) {
    Box(
        modifier = modifier.size(RadioSize).clip(CircleShape).border(Dimens.focusStroke, color, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (chosen) Box(Modifier.size(RadioDotSize).clip(CircleShape).border(RadioDotSize, color, CircleShape))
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
                menuOpen = false,
                onMenuOpenChange = {},
                onSubmitSearch = {},
            )
        }
    }
}
