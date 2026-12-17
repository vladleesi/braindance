// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import dev.vladleesi.braindanceapp.data.repository.LibrarySort

/** The ways a screen drives the view model behind a page, so one binding serves the sections and the list page. */
internal class PageModel(
    val load: () -> Unit,
    val revalidate: () -> Unit,
    val setSort: (LibrarySort) -> Unit,
    val setSearch: (String) -> Unit,
)
