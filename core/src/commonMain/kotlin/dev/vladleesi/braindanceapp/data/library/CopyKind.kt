// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** How the player has a game. [apiName] is how the server names it. */
enum class CopyKind(
    val apiName: String,
) {
    Digital("digital"),
    Physical("physical"),
    Subscription("subscription"),
    Borrowed("borrowed"),
    ;

    companion object {
        fun fromApiName(apiName: String): CopyKind? = entries.firstOrNull { it.apiName == apiName }
    }
}
