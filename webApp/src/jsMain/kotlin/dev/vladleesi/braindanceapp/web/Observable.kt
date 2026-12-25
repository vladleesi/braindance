// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.js.JsExport

/**
 * A value that changes over time, in the shape React's `useSyncExternalStore` reads: [get] returns the same instance
 * until the value changes, and [subscribe] adds a listener that runs once after each change. A listener is never
 * called while it is being subscribed, and the function [subscribe] returns removes it. Calling that again does
 * nothing.
 *
 * It exists because React cannot read the view models' `StateFlow`s. A Flow cannot be exported to JavaScript, and
 * collecting one needs a coroutine. So the facade copies each state into an Observable ([DerivedView]), and the React
 * hook `useObservable` reads it.
 */
@JsExport
class Observable<T> internal constructor(
    initial: T,
) {
    private var value: T = initial
    private val listeners = mutableListOf<Subscription>()

    fun get(): T = value

    fun subscribe(listener: () -> Unit): () -> Unit {
        val subscription = Subscription(listener)
        listeners += subscription
        return {
            subscription.active = false
            listeners.remove(subscription)
        }
    }

    /** Makes [next] the value and tells each listener once. The same instance again changes nothing. */
    internal fun set(next: T) {
        if (next === value) return
        value = next
        // A listener may subscribe or unsubscribe others while it runs: each one subscribed now is told once.
        listeners.toList().forEach { subscription -> if (subscription.active) subscription.listener() }
    }

    private class Subscription(
        val listener: () -> Unit,
    ) {
        var active = true
    }
}

/**
 * Publishes the view of each new [inputs] value to an [Observable] that starts with the view of [initial], the inputs
 * as they are now. Inputs equal to the last ones publish nothing, so a view instance stays until its inputs change.
 */
internal class DerivedView<I, V>(
    initial: I,
    private val toView: (I) -> V,
) {
    private var last: I = initial
    val observable: Observable<V> = Observable(toView(initial))

    /** The current view; the same instance until the inputs change. */
    val value: V get() = observable.get()

    /** Follows [inputs] in [scope] until it is cancelled. */
    fun follow(
        scope: CoroutineScope,
        inputs: Flow<I>,
    ): Job =
        scope.launch {
            inputs.collect { next -> publish(next) }
        }

    /** Publishes the view of [next] unless it equals the inputs of the current view. */
    fun publish(next: I) {
        if (next == last) return
        last = next
        observable.set(toView(next))
    }
}
