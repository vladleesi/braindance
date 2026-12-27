// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.search

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * Discover's game search: the search [textField] and its typed [text]. It is held above the screens, so the search
 * outlives Discover's screen, and the text survives recreation.
 */
@Stable
class SearchQueryState(
    initialText: String = "",
) {
    /** The search field's text and selection, which Discover's field edits. */
    val textField = TextFieldState(initialText)

    /** The typed text. Setting it replaces the text and puts the cursor at its end. */
    var text: String
        get() = textField.text.toString()
        set(value) {
            textField.setTextAndPlaceCursorAtEnd(value)
        }

    companion object {
        val Saver: Saver<SearchQueryState, String> = Saver(save = { it.text }, restore = { SearchQueryState(it) })
    }
}

/**
 * The search the navigation scaffold holds for Discover. Null outside the scaffold, as in previews and tests, where
 * [rememberSearchQuery] gives Discover a search of its own.
 */
val LocalSearchQuery = compositionLocalOf<SearchQueryState?> { null }

/** The scaffold's shared search, or one remembered here when no scaffold provides it. */
@Composable
fun rememberSearchQuery(): SearchQueryState =
    LocalSearchQuery.current ?: rememberSaveable(saver = SearchQueryState.Saver) { SearchQueryState() }
