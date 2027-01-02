// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** What the player thought of a game, from worst to best. [apiName] is the entry's rating on the server. */
enum class LogVerdict(
    val apiName: String,
) {
    NotForMe("not_for_me"),
    Mixed("mixed"),
    Liked("like"),
    Loved("love"),
    ;

    companion object {
        fun fromApiName(apiName: String?): LogVerdict? = entries.firstOrNull { it.apiName == apiName }
    }
}
