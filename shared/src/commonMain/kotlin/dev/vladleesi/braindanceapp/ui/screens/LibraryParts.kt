// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import androidx.compose.runtime.Composable
import dev.vladleesi.braindanceapp.data.repository.LibraryRepository
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.persistence.library.LibrarySync
import dev.vladleesi.braindanceapp.ui.viewmodels.CollectionPickerViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryListViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * What the Library screens are made of: the view model of a part, the one of a list, the picker's, the repository the
 * toasts and the picker's failures read, and the sync that pull to refresh runs. The app's graph gives them, and a test
 * gives its own, so a screen can be shown without Koin.
 */
internal class LibraryParts(
    val section: @Composable (LibrarySection) -> LibraryViewModel,
    val list: @Composable (listId: String) -> LibraryListViewModel,
    val picker: @Composable () -> CollectionPickerViewModel,
    val repository: LibraryRepository,
    val sync: LibrarySync,
)

/** The parts from the app's graph. Each view model is the navigation entry's, and one per part and list. */
@Composable
internal fun koinLibraryParts(): LibraryParts =
    LibraryParts(
        section = { section ->
            koinViewModel<LibraryViewModel>(key = "library-${section.name}", parameters = { parametersOf(section) })
        },
        list = { listId ->
            koinViewModel<LibraryListViewModel>(key = "library-list-$listId", parameters = { parametersOf(listId) })
        },
        picker = { koinViewModel<CollectionPickerViewModel>(key = "library-picker") },
        repository = koinInject<LibraryRepository>(),
        sync = koinInject<LibrarySync>(),
    )
