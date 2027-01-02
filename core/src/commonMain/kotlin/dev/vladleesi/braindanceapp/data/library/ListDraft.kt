// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/**
 * What a list form changed: a field is null when the player left it alone, so it is never sent. An empty [description]
 * clears it. The text is the player's own, cleaned by the repository.
 */
class ListDraft(
    val name: String? = null,
    val description: String? = null,
    val isPublic: Boolean? = null,
)
