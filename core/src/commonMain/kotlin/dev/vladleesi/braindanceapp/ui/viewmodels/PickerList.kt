// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import dev.vladleesi.braindanceapp.data.repository.ListSummary

/** A list in the picker: ticked when the game is on it. */
data class PickerList(
    val list: ListSummary,
    val ticked: Boolean,
)
