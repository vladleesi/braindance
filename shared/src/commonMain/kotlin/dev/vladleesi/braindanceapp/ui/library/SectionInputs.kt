// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.vladleesi.braindanceapp.data.library.LibrarySort

/**
 * The text and sort of one part of the Library, kept across recreation. The search is a field state that saves its
 * text. [reset] puts both back, as the end of a session does.
 */
internal class SectionInputs(
    val search: TextFieldState,
    private val sortName: MutableState<String>,
    private val defaultSort: LibrarySort,
) {
    var sort: LibrarySort
        get() = LibrarySort.valueOf(sortName.value)
        set(value) {
            sortName.value = value.name
        }
    val default: LibrarySort get() = defaultSort
}

@Composable
internal fun rememberSectionInputs(defaultSort: LibrarySort): SectionInputs {
    val search = rememberTextFieldState()
    val sortName = rememberSaveable { mutableStateOf(defaultSort.name) }
    return remember(search, sortName, defaultSort) { SectionInputs(search, sortName, defaultSort) }
}
