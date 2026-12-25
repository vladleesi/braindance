// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.ic_platform_logo_android
import dev.vladleesi.braindanceapp.resources.ic_platform_logo_ios
import dev.vladleesi.braindanceapp.resources.ic_platform_logo_playstation
import dev.vladleesi.braindanceapp.resources.ic_platform_logo_switch
import dev.vladleesi.braindanceapp.resources.ic_platform_logo_xbox
import dev.vladleesi.braindanceapp.resources.ic_store_logo_epic_games
import dev.vladleesi.braindanceapp.resources.ic_store_logo_gog
import dev.vladleesi.braindanceapp.resources.ic_store_logo_steam
import org.jetbrains.compose.resources.DrawableResource

val StoreTypeModel.image: DrawableResource
    get() =
        when (store) {
            StoreType.PlayStationStore -> Res.drawable.ic_platform_logo_playstation
            StoreType.XboxStore -> Res.drawable.ic_platform_logo_xbox
            StoreType.NintendoStore -> Res.drawable.ic_platform_logo_switch
            StoreType.AppStore -> Res.drawable.ic_platform_logo_ios
            StoreType.GooglePlay -> Res.drawable.ic_platform_logo_android
            StoreType.Steam -> Res.drawable.ic_store_logo_steam
            StoreType.GOG -> Res.drawable.ic_store_logo_gog
            StoreType.EpicGamesStore -> Res.drawable.ic_store_logo_epic_games
        }
