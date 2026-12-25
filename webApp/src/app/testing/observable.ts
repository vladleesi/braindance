// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/** A Kotlin Observable: the same value until [set] changes it, and each listener told once per change. */
export class FakeObservable<T> {
    private readonly listeners = new Set<() => void>();
    subscriptions = 0;

    constructor(private value: T) {}

    get(): T {
        return this.value;
    }

    subscribe(listener: () => void): () => void {
        this.subscriptions += 1;
        const own = () => listener();
        this.listeners.add(own);
        return () => {
            this.listeners.delete(own);
        };
    }

    set(next: T): void {
        if (next === this.value) return;
        this.value = next;
        for (const listener of [...this.listeners]) listener();
    }

    get listenerCount(): number {
        return this.listeners.size;
    }
}
