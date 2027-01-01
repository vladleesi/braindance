// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi

/**
 * A process that is killed and brought back: what the page saved is kept, and everything else is built again. The
 * multiplatform `StateRestorationTester` is not implemented on iOS, so this does what it does on Android: the content
 * leaves the composition, and comes back under a registry that holds what `rememberSaveable` saved. The content stays
 * at the same place in the composition, so the keys `rememberSaveable` saves under are the same ones.
 */
@OptIn(ExperimentalTestApi::class)
internal class ProcessDeath {
    private var registry by mutableStateOf(SaveableStateRegistry(restoredValues = null, canBeSaved = { true }))
    private var alive by mutableStateOf(true)

    /** What the page had saved when it was last killed. */
    var kept: Map<String, List<Any?>> = emptyMap()
        private set

    @Composable
    fun Survives(content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalSaveableStateRegistry provides registry) { if (alive) content() }
    }

    /** Kills the process and brings it back. [meanwhile] runs while it is gone. */
    fun happens(
        test: ComposeUiTest,
        meanwhile: () -> Unit = {},
    ) {
        test.runOnIdle {
            kept = registry.performSave()
            alive = false
        }
        test.waitForIdle()
        test.runOnIdle {
            meanwhile()
            registry = SaveableStateRegistry(restoredValues = kept, canBeSaved = { true })
            alive = true
        }
    }
}
