// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

const val THEME_KEY = "braindance.theme"
const val LIGHT_THEME_KEY = "braindance.lightTheme"

enum class ThemeMode(
    val storedValue: String,
    val lightOverride: Boolean?,
) {
    Light("light", true),
    System("system", null),
    Dark("dark", false),
    ;

    companion object {
        fun restore(
            stored: String?,
            legacyLight: Boolean?,
        ): ThemeMode =
            entries.firstOrNull { it.storedValue == stored }
                ?: when (legacyLight) {
                    true -> Light
                    false -> Dark
                    null -> System
                }
    }
}
