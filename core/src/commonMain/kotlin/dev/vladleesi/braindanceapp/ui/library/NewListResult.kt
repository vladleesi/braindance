// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.data.library.LibraryRules

/** The result of making a list: its [id] when it is on its way, otherwise what is wrong. */
data class NewListResult(
    val id: String?,
    val problem: ListFormProblem?,
)

/**
 * Cleans [name] and [description] with the library's rules and, when they pass and the player may have another list,
 * makes the list. Nothing is sent for a bad value. The id the repository returns is only a promise: when it is not in
 * the overview right after the call, nothing was made (the session ended, or the store refused), so there is no list
 * to show or open. [isPublic] shows the new list on the public profile. The problems come in this order: nothing to
 * save to, the limit, the name, the description.
 */
internal fun makeList(
    repository: LibraryRepository,
    name: String,
    description: String,
    isPublic: Boolean = false,
): NewListResult {
    val summary = repository.memory.value.summary ?: return NewListResult(null, ListFormProblem.NotAvailable)
    if (summary.lists.size >= summary.caps.lists) return NewListResult(null, ListFormProblem.AtLimit)
    val cleanName = LibraryRules.cleanName(name) ?: return NewListResult(null, ListFormProblem.Name)
    val cleanDescription =
        LibraryRules.cleanDescription(description) ?: return NewListResult(null, ListFormProblem.Description)
    val id = repository.createList(cleanName, cleanDescription.ifEmpty { null })
    if (!repository.hasList(id)) return NewListResult(null, ListFormProblem.NotAvailable)
    // The list is private until it says otherwise. The choice goes out behind the creation, in the same queue.
    if (isPublic) repository.setListPublic(id, true)
    return NewListResult(id, null)
}

/** Whether the overview holds the list [listId] right now. */
internal fun LibraryRepository.hasList(listId: String): Boolean =
    memory.value.summary
        ?.lists
        ?.any { it.id == listId } == true
