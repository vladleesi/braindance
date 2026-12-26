// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import dev.vladleesi.braindanceapp.data.games.Platform

fun List<Platform>.parentPlatformTypes(): List<ParentPlatformType> = this.map { it.parentPlatformType() }.distinct()

fun Platform.parentPlatformType(): ParentPlatformType {
    val platformName = this.name ?: return ParentPlatformType.Other
    return when {
        platformName.contains("PlayStation", ignoreCase = true) -> ParentPlatformType.PlayStation
        platformName.contains("Xbox", ignoreCase = true) -> ParentPlatformType.Xbox
        platformName.contains("PC", ignoreCase = true) -> ParentPlatformType.PC
        platformName.contains("Apple", ignoreCase = true) -> ParentPlatformType.MacOS
        platformName.contains("Nintendo", ignoreCase = true) -> ParentPlatformType.Switch
        platformName.contains("iOS", ignoreCase = true) -> ParentPlatformType.IOS
        platformName.contains("Android", ignoreCase = true) -> ParentPlatformType.Android
        platformName.contains("Linux", ignoreCase = true) -> ParentPlatformType.Linux
        else -> ParentPlatformType.Other
    }
}

fun String.giveawayPlatforms(): List<ParentPlatformType> = split(", ").map { Platform(null, it) }.parentPlatformTypes()

/** A platform family, shown as its logo where the UI has one (see the shared module's `iconRes`). */
enum class ParentPlatformType {
    PlayStation,
    Xbox,
    PC,
    MacOS,
    Switch,
    IOS,
    Android,
    Linux,
    Other,
}
