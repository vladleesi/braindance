// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

/** The platform family's own name, which is a brand and so never translated, or null for "other". */
internal val ParentPlatformType.displayName: String?
    get() =
        when (this) {
            ParentPlatformType.PlayStation -> "PlayStation"
            ParentPlatformType.Xbox -> "Xbox"
            ParentPlatformType.PC -> "PC"
            ParentPlatformType.MacOS -> "macOS"
            ParentPlatformType.Switch -> "Switch"
            ParentPlatformType.IOS -> "iOS"
            ParentPlatformType.Android -> "Android"
            ParentPlatformType.Linux -> "Linux"
            ParentPlatformType.Other -> null
        }
