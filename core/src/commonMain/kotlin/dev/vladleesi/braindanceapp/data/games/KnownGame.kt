// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.games

/**
 * What a card already said about a game, for the top of its page. [coverUrl] is null for a game without a cover, as an
 * [adult] one always is. [hasBackdrop] says whether the page has a picture, or null when that is not known. [status] is
 * the API's name of a development status such as early access, or null without one.
 */
class KnownGame(
    val name: String,
    val coverUrl: String?,
    val adult: Boolean,
    val hasBackdrop: Boolean?,
    val status: String?,
)
