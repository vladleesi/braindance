// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

/** How many results a search answered with, in the three ranges the `search` event reports instead of the number. */
enum class ResultRange(
    val value: String,
) {
    None("0"),
    Some("1-9"),
    Many("10+"),
    ;

    companion object {
        /** The range [count] falls in. A negative count is none. */
        fun forCount(count: Int): ResultRange =
            when {
                count <= 0 -> None
                count < MANY_FROM -> Some
                else -> Many
            }

        private const val MANY_FROM = 10
    }
}
