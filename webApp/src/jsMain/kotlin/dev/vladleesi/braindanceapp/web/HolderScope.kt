// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

/**
 * What one state holder owns: its view models, which live in their own store, and anything else to undo when it goes.
 * [dispose] clears the store, which cancels every coroutine the view models and the holder's views run, so no response
 * that arrives later changes anything. A second call does nothing.
 */
internal class HolderScope {
    private val store = ViewModelStore()
    private val cleanups = mutableListOf<() -> Unit>()

    var disposed: Boolean = false
        private set

    /** The view model under [key], made by [create] the first time. */
    inline fun <reified VM : ViewModel> viewModel(
        key: String,
        noinline create: () -> VM,
    ): VM = ViewModelProvider.create(store, viewModelFactory { initializer { create() } })[key, VM::class]

    /** Runs [cleanup] when the holder is disposed. */
    fun onDispose(cleanup: () -> Unit) {
        cleanups += cleanup
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        cleanups.forEach { it() }
        cleanups.clear()
        store.clear()
    }
}
