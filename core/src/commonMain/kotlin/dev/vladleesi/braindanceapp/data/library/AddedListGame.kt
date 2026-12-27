// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import io.ktor.client.request.get

/** A game put on a list, and whether it was new (201) or already there (200). */
data class AddedListGame(
    val item: ListGameAdded,
    val created: Boolean,
)
