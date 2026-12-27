// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.Foundation.NSUserDefaults

@Composable
internal actual fun rememberLibraryViewChoice(): LibraryViewChoice =
    remember {
        val defaults = NSUserDefaults.standardUserDefaults
        val mode = LibraryViewMode.restore(defaults.stringForKey(LIBRARY_VIEW_KEY))
        LibraryViewChoice(mode) { choice ->
            defaults.setObject(choice.storedValue, forKey = LIBRARY_VIEW_KEY)
        }
    }
