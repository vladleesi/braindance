// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.Composable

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
