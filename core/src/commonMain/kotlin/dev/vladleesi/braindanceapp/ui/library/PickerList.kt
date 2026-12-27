// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.ListSummary

/** A list in the picker: ticked when the game is on it. */
data class PickerList(
    val list: ListSummary,
    val ticked: Boolean,
)
