// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

/**
 * Which part of the collection picker shows. A game page's white pill opens the statuses alone, and its Add to list
 * pill the lists with their footer. Everywhere else the whole picker opens.
 */
internal enum class PickerPart {
    All,
    Status,
    Lists,
}
