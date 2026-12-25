// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

/** How a link was shared, as the `method` parameter of `share` spells it. */
enum class ShareMethod(
    val value: String,
) {
    /** The system's share sheet took the link. */
    Sheet("sheet"),
    Copy("copy"),
    Email("email"),
    X("x"),
    Bluesky("bluesky"),
    Reddit("reddit"),
    ;

    companion object {
        /** The method that [value] spells, or null for any other word, which the page cannot make up. */
        fun fromValue(value: String): ShareMethod? = entries.firstOrNull { it.value == value }
    }
}
