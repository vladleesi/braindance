// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

/** Why the shown page may be out of date. */
internal sealed interface LibraryBannerKind {
    /** The device is offline with [pending] changes waiting. */
    data class Pending(
        val pending: Int,
    ) : LibraryBannerKind

    /** The device is offline and nothing waits. */
    data object LastSynced : LibraryBannerKind

    /** A refresh failed for another reason. */
    data object Stale : LibraryBannerKind
}
