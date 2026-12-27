// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

/** Why a list's name or description was not accepted. */
enum class ListFormProblem {
    /** The name is empty, longer than 60 characters, or has control characters. */
    Name,

    /** The description is longer than 300 characters or has control characters other than line breaks and tabs. */
    Description,

    /** The player already has as many lists as they can. */
    AtLimit,

    /** There is nothing to save it to, such as after the list was deleted. */
    NotAvailable,
}
