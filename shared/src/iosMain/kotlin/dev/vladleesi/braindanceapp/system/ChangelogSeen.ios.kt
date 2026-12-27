// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.Foundation.NSUserDefaults

@Composable
internal actual fun rememberChangelogSeen(): ChangelogSeen =
    remember {
        val defaults = NSUserDefaults.standardUserDefaults
        ChangelogSeen(defaults.stringForKey(CHANGELOG_SEEN_KEY)) { version ->
            defaults.setObject(version, forKey = CHANGELOG_SEEN_KEY)
        }
    }
