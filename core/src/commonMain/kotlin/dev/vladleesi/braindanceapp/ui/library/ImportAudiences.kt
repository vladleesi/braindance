// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.profile.ProfileException
import dev.vladleesi.braindanceapp.data.profile.ProfileRemote

/** Who sees the collection and the wishlist, or null when the profile does not come. */
internal suspend fun ProfileRemote.importAudiences(): Pair<ImportAudience, ImportAudience>? {
    val mine =
        try {
            mine()
        } catch (error: ProfileException) {
            return null
        }

    fun audience(shown: Boolean) =
        if (mine.publicProfile && !mine.hidden && shown) ImportAudience.Everyone else ImportAudience.OnlyYou
    return audience(mine.showGames) to audience(mine.showWishlist)
}
