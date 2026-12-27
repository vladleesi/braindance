// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import dev.vladleesi.braindanceapp.data.library.LibraryStatus

/** What the picker's controls do. Each is a command the view model sends on at once. */
@Suppress("LongParameterList")
internal class PickerActions(
    val onPickStatus: (LibraryStatus) -> Unit,
    val onToggleList: (String) -> Unit,
    val onCreateList: (String) -> ListFormProblem?,
    val onRemoveFromCollection: () -> Unit,
    val onRemoveFromWishlist: () -> Unit,
    /** Takes the game off the list the picker was opened from, by its ID. */
    val onRemoveFromList: (String) -> Unit,
    val onRetry: () -> Unit,
    val onDone: () -> Unit,
    val onClose: () -> Unit,
)
