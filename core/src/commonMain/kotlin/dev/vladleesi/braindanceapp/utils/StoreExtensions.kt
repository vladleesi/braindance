// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import dev.vladleesi.braindanceapp.data.games.WebsiteType
import dev.vladleesi.braindanceapp.data.games.Websites

data class StoreTypeModel(
    val name: String,
    val store: StoreType,
    val url: String,
)

fun List<Websites>.toStoreTypes(): List<StoreTypeModel> =
    this
        .validWebsites()
        .mapNotNull { it.storeType() }

private fun Websites.storeType(): StoreTypeModel? {
    val storeType =
        StoreType.entries.firstOrNull { type ->
            type.websiteType == this.type
        } ?: return null
    val url = url.toSafeExternalUrl() ?: return null
    return storeType.toStoreModel(url)
}

/** A store the game page links to, shown with its logo (see the shared module's `image`). */
enum class StoreType(
    internal val websiteType: WebsiteType,
    internal val storeName: String,
) {
    PlayStationStore(
        websiteType = WebsiteType.PLAYSTATION,
        storeName = "PlayStation",
    ),
    XboxStore(
        websiteType = WebsiteType.XBOX,
        storeName = "Xbox",
    ),
    NintendoStore(
        websiteType = WebsiteType.NINTENDO,
        storeName = "Nintendo",
    ),
    AppStore(
        websiteType = WebsiteType.IPHONE,
        storeName = "App Store",
    ),
    GooglePlay(
        websiteType = WebsiteType.ANDROID,
        storeName = "Google Play",
    ),
    Steam(
        websiteType = WebsiteType.STEAM,
        storeName = "Steam",
    ),
    GOG(
        websiteType = WebsiteType.GOG,
        storeName = "GOG",
    ),
    EpicGamesStore(
        websiteType = WebsiteType.EPIC_GAMES,
        storeName = "Epic Games",
    ),
}

private fun List<Websites>.validWebsites(): List<Websites> =
    this.filter { !it.url.isNullOrEmpty() && deprecatedStoreUrls.none { url -> it.url.contains(url) } }

private fun StoreType.toStoreModel(url: String): StoreTypeModel =
    StoreTypeModel(
        name = this.storeName,
        store = this,
        url = url,
    )

private val deprecatedStoreUrls =
    hashSetOf(
        "marketplace.xbox.com",
    )
