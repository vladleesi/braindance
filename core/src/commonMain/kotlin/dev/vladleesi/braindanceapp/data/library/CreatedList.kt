// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import io.ktor.client.request.get

/** A list made, and whether the request created it (201) or the account already had it (200, a repeated request). */
data class CreatedList(
    val list: LibraryList,
    val created: Boolean,
)
