// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

pluginManagement {
    repositories {
        google()
        // Before the Plugin Portal, which only redirects to Maven Central for plugins published there, such as KSP.
        // CI's dependency snapshot intermittently failed to resolve KSP's marker through that redirect.
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "braindance"
include(":core")
include(":persistence")
include(":shared")
include(":androidApp")
include(":baselineprofile")
include(":webApp")
