// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/**
 * The library of a device that keeps it, which only the Android and iOS apps do: everything of [LibraryRepository],
 * and editing a list.
 *
 * Editing is apart from [LibraryRepository] because the two platforms cannot promise the same thing. The apps write an
 * edit to the device's database at once and send it with a later sync, also without a connection. The form can close
 * on the press and nothing typed is lost. The web keeps the library in memory only. An edit there exists nowhere until
 * the server answers, so its form stays open and [RemoteLibraryRepository.saveList] tells it how the save ended.
 *
 * In the shared interface, the web would need an edit function that can only fail. Kept apart, calling it on the web
 * does not compile.
 */
interface OfflineLibrary : LibraryRepository {
    /**
     * Gives the list a new name and description, null for none. The caller has cleaned both with [LibraryRules]. A list
     * the overview does not hold is left alone.
     */
    fun editList(
        listId: String,
        name: String,
        description: String?,
    )

    /**
     * Shows the list on the player's public profile, or hides it. The last choice wins. A list the overview does not
     * hold is left alone.
     */
    fun setListPublic(
        listId: String,
        isPublic: Boolean,
    )
}
