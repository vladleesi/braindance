// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** The backend sent something its contract does not allow, such as a live list without a name. */
internal class LibraryContractException(
    message: String,
) : Exception(message)
