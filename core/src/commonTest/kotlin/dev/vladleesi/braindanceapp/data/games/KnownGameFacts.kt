// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.games

/** Everything a [KnownGame] says, to compare two of them. It has no equality of its own, which nothing else needs. */
internal fun KnownGame?.said(): List<Any?>? =
    this?.let {
        said(it.name, it.coverUrl, it.adult, it.hasBackdrop, it.status)
    }

internal fun said(
    name: String,
    coverUrl: String?,
    adult: Boolean = false,
    hasBackdrop: Boolean? = null,
    status: String? = null,
): List<Any?> = listOf(name, coverUrl, adult, hasBackdrop, status)
