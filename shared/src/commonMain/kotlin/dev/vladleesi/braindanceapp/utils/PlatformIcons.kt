// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.ic_platform_logo_android
import dev.vladleesi.braindanceapp.resources.ic_platform_logo_ios
import dev.vladleesi.braindanceapp.resources.ic_platform_logo_linux
import dev.vladleesi.braindanceapp.resources.ic_platform_logo_macos
import dev.vladleesi.braindanceapp.resources.ic_platform_logo_playstation
import dev.vladleesi.braindanceapp.resources.ic_platform_logo_switch
import dev.vladleesi.braindanceapp.resources.ic_platform_logo_windows
import dev.vladleesi.braindanceapp.resources.ic_platform_logo_xbox
import org.jetbrains.compose.resources.DrawableResource

val ParentPlatformType.iconRes: DrawableResource?
    get() =
        when (this) {
            ParentPlatformType.PlayStation -> Res.drawable.ic_platform_logo_playstation
            ParentPlatformType.Xbox -> Res.drawable.ic_platform_logo_xbox
            ParentPlatformType.PC -> Res.drawable.ic_platform_logo_windows
            ParentPlatformType.MacOS -> Res.drawable.ic_platform_logo_macos
            ParentPlatformType.Switch -> Res.drawable.ic_platform_logo_switch
            ParentPlatformType.IOS -> Res.drawable.ic_platform_logo_ios
            ParentPlatformType.Android -> Res.drawable.ic_platform_logo_android
            ParentPlatformType.Linux -> Res.drawable.ic_platform_logo_linux
            ParentPlatformType.Other -> null
        }
