// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.games.Platform
import dev.vladleesi.braindanceapp.utils.ParentPlatformType
import dev.vladleesi.braindanceapp.utils.parentPlatformType

/** How a choice of "Your copy" and "Owned on" changes a game's copy, and which places a game offers. */
object CopyRules {
    private val computerStores = listOf(CopyPlace.Steam, CopyPlace.Gog, CopyPlace.EpicGames)

    private val xboxAndPcServices = listOf(CopyPlace.GamePass, CopyPlace.EaPlay, CopyPlace.UbisoftPlus)

    /** The copy after [kind] is chosen: choosing the kind it has clears it, and another kind has no places yet. */
    fun chooseKind(
        copy: OwnedCopy?,
        kind: CopyKind,
    ): OwnedCopy? = if (copy?.kind == kind.apiName) null else OwnedCopy(kind.apiName, emptyList())

    /** The copy after [place] is picked or unpicked. A place picked for a copy of no kind sets its kind. */
    fun togglePlace(
        copy: OwnedCopy?,
        place: CopyPlace,
    ): OwnedCopy {
        val kind = place.kind.apiName
        val held = copy?.takeIf { it.kind == kind }?.places.orEmpty()
        val places = if (place.apiName in held) held - place.apiName else held + place.apiName
        // A place this app does not know goes last, in the order it came.
        return OwnedCopy(kind, places.sortedBy { placeOf(place.kind, it)?.ordinal ?: Int.MAX_VALUE })
    }

    /**
     * The places "Owned on" or "Included in" offers for [copy] of a game on [platforms]: the ones that fit the
     * platforms, the ones saved, and "another". A copy of no kind offers stores. Empty for a kind without places.
     */
    fun offeredPlaces(
        copy: OwnedCopy?,
        platforms: List<Platform>,
    ): List<CopyPlace> {
        val kind = if (copy == null) CopyKind.Digital else CopyKind.fromApiName(copy.kind)
        val another =
            when (kind) {
                CopyKind.Digital -> CopyPlace.OtherStore
                CopyKind.Subscription -> CopyPlace.OtherService
                CopyKind.Physical, CopyKind.Borrowed, null -> return emptyList()
            }
        val every = CopyPlace.entries.filter { it.kind == kind }
        if (platforms.isEmpty()) return every
        val fitting = platforms.flatMapTo(mutableSetOf()) { placesOf(it) }
        val saved = copy?.places.orEmpty()
        return every.filter { it == another || it in fitting || it.apiName in saved }
    }

    private fun placeOf(
        kind: CopyKind,
        apiName: String,
    ): CopyPlace? = CopyPlace.entries.firstOrNull { it.kind == kind && it.apiName == apiName }

    /** The stores and services that have games for [platform]. */
    private fun placesOf(platform: Platform): List<CopyPlace> {
        // Neither name tells its family to [parentPlatformType].
        val name = platform.name.orEmpty()
        return when {
            name == "Mac" -> computerStores
            name.startsWith("Wii") -> listOf(CopyPlace.NintendoEShop)
            else -> placesOf(platform.parentPlatformType())
        }
    }

    private fun placesOf(family: ParentPlatformType): List<CopyPlace> =
        when (family) {
            ParentPlatformType.PC -> computerStores + CopyPlace.MicrosoftStore + xboxAndPcServices
            ParentPlatformType.MacOS -> computerStores
            ParentPlatformType.Linux -> listOf(CopyPlace.Steam, CopyPlace.Gog)
            ParentPlatformType.PlayStation ->
                listOf(CopyPlace.PlayStationStore, CopyPlace.PlayStationPlus, CopyPlace.EaPlay, CopyPlace.UbisoftPlus)
            ParentPlatformType.Xbox -> xboxAndPcServices + CopyPlace.MicrosoftStore
            ParentPlatformType.Switch -> listOf(CopyPlace.NintendoEShop)
            ParentPlatformType.IOS, ParentPlatformType.Android, ParentPlatformType.Other -> emptyList()
        }
}
