// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

/** The backend sent something its contract does not allow, such as a live list without a name. */
internal class LibraryContractException(
    message: String,
) : Exception(message)
