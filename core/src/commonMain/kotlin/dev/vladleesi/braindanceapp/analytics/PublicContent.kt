// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

/** What became public, as the `content_type` parameter of `make_public` spells it. */
enum class PublicContent(
    val value: String,
) {
    Profile("profile"),
    List("list"),
}
