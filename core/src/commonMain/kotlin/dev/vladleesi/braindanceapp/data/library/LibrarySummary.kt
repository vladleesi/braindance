// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** The counts and lists of the whole library. [counts] has an entry for each collection status. */
data class LibrarySummary(
    val counts: Map<LibraryStatus, Int>,
    val collectionTotal: Int,
    val wishlistCount: Int,
    val lists: List<ListSummary>,
    val caps: LibraryCaps,
) {
    /**
     * What a public link to the list [id] holds in place of the whole ID: its first [LibraryRules.SHORT_ID_LENGTH]
     * characters, unless another list of the player, public or private, starts with them, and then the whole ID. The
     * list itself never counts. The API opens a short link only while exactly one public list starts with it and never
     * counts a private one, so a link made while the other is private would mean something else once its owner made
     * it public. Counting every list keeps a link made today from changing its meaning.
     */
    fun linkId(id: String): String {
        val prefix = id.take(LibraryRules.SHORT_ID_LENGTH)
        val shared = lists.any { it.id != id && it.id.startsWith(prefix) }
        return if (shared) id else prefix
    }
}
