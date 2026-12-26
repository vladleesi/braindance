// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.auth.SessionReplacedListener

/**
 * Carries the session manager's "your account was replaced" call to the page's guard, which is TypeScript. The manager
 * calls it synchronously from inside its lock, so the guard may hide the page before the new state is published. It
 * keeps its listeners in order, calls each once per replacement, and never calls one while it is being added.
 */
internal class ReplacedRelay : SessionReplacedListener {
    private val listeners = mutableListOf<() -> Unit>()

    /** Adds [listener]. The returned function removes it, and removing twice is harmless. */
    fun add(listener: () -> Unit): () -> Unit {
        listeners += listener
        return { listeners.remove(listener) }
    }

    override fun accountReplaced() {
        // A copy: a listener may remove itself, or add another, while it runs.
        listeners.toList().forEach { it() }
    }
}
