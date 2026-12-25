// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useCallback, useSyncExternalStore } from "react";

/** The shape of the Kotlin facade's Observable: the current value, and listeners told after each change. */
export interface ObservableSource<T> {
    get(): T;
    subscribe(listener: () => void): () => void;
}

/**
 * The value of a Kotlin state holder's [source], kept current. The facade returns the same instance until the state
 * changes and calls a listener once after each change, which is what React's external-store reading expects.
 */
export function useObservable<T>(source: ObservableSource<T>): T {
    // The facade's methods need their object as `this`, and React resubscribes when these functions change.
    const subscribe = useCallback((listener: () => void) => source.subscribe(listener), [source]);
    const read = useCallback(() => source.get(), [source]);
    return useSyncExternalStore(subscribe, read, read);
}
