// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import androidx.compose.runtime.Composable
import dev.vladleesi.braindanceapp.ui.components.library.CollectionPicker

/** The picker the library buttons open, for the game the controller names. Closed, it draws nothing. */
@Composable
internal fun GameLibraryPicker(controller: GameLibraryController) {
    CollectionPicker(
        target = controller.target,
        viewModel = controller.pickerModel,
        repository = controller.repository,
        onClose = controller::closePicker,
    )
}
