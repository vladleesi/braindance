// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import dev.vladleesi.braindanceapp.data.library.LibrarySort

/** The ways a screen drives the view model behind a page, so one binding serves the sections and the list page. */
internal class PageModel(
    val load: () -> Unit,
    val revalidate: () -> Unit,
    val setSort: (LibrarySort) -> Unit,
    val setSearch: (String) -> Unit,
)
