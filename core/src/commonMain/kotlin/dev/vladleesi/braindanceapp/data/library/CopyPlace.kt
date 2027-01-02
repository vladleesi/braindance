// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/**
 * A store a digital copy is in, or a service a subscription copy is from, in the order they are offered. [apiName] is
 * how the server names it, which is unique among the places of one [kind].
 */
enum class CopyPlace(
    val apiName: String,
    val kind: CopyKind,
) {
    Steam("steam", CopyKind.Digital),
    Gog("gog", CopyKind.Digital),
    EpicGames("epic", CopyKind.Digital),
    PlayStationStore("playstation", CopyKind.Digital),
    MicrosoftStore("microsoft", CopyKind.Digital),
    NintendoEShop("nintendo", CopyKind.Digital),
    OtherStore("other", CopyKind.Digital),
    PlayStationPlus("ps_plus", CopyKind.Subscription),
    GamePass("game_pass", CopyKind.Subscription),
    EaPlay("ea_play", CopyKind.Subscription),
    UbisoftPlus("ubisoft_plus", CopyKind.Subscription),
    OtherService("other", CopyKind.Subscription),
}
