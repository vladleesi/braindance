// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.data.library.OfflineLibrary

/**
 * The Edit list form of the Android and iOS apps. It closes on the press, because the device keeps the edit. The web's
 * form waits for the server instead, for the reason [OfflineLibrary] gives, and does not use this.
 */
class OfflineListForm(
    private val listId: String,
    private val library: OfflineLibrary,
) {
    /**
     * Saves a new name and description, and [isPublic] unless it is null, which leaves the choice as it is. Returns
     * null when it was saved, or says what is wrong and saves nothing. A list the overview no longer holds, as it is
     * now, cannot be saved to. The problems come in this order: nothing to save to, the name, the description.
     */
    fun save(
        name: String,
        description: String,
        isPublic: Boolean? = null,
    ): ListFormProblem? {
        if (!library.hasList(listId)) return ListFormProblem.NotAvailable
        val cleanName = LibraryRules.cleanName(name) ?: return ListFormProblem.Name
        val cleanDescription = LibraryRules.cleanDescription(description) ?: return ListFormProblem.Description
        library.editList(listId, cleanName, cleanDescription.ifEmpty { null })
        isPublic?.let { library.setListPublic(listId, it) }
        return null
    }
}
