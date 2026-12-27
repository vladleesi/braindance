// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** Where a game is in the library. [apiName] is the wire value. */
enum class LibraryStatus(
    val apiName: String,
) {
    Playing("playing"),
    Completed("completed"),
    Backlog("backlog"),
    Paused("paused"),
    Dropped("dropped"),
    Wishlist("wishlist"),
    ;

    companion object {
        /** The collection's statuses in the order screens list them. The wishlist is a shelf of its own. */
        val collection: List<LibraryStatus> = listOf(Playing, Completed, Backlog, Paused, Dropped)

        /** The status named [apiName], or null for one this client does not know: show the game without a label. */
        fun fromApiName(apiName: String?): LibraryStatus? = entries.firstOrNull { it.apiName == apiName }
    }
}
