// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

type Callback = (entries: IntersectionObserverEntry[], observer: IntersectionObserver) => void;

/**
 * jsdom has no layout and no IntersectionObserver. This one watches nothing by itself: a test says which elements are
 * near the window with [intersection.show], as the browser would, and can read the options each observer was made with.
 */
class FakeIntersectionObserver {
    readonly watched = new Set<Element>();
    disconnected = false;

    constructor(
        private readonly callback: Callback,
        readonly options: IntersectionObserverInit = {},
    ) {
        intersection.observers.push(this);
    }

    observe(element: Element): void {
        this.watched.add(element);
    }

    unobserve(element: Element): void {
        this.watched.delete(element);
    }

    disconnect(): void {
        this.watched.clear();
        this.disconnected = true;
    }

    takeRecords(): IntersectionObserverEntry[] {
        return [];
    }

    /** Tells the callback about [element], as the browser does when it enters or leaves the margin. */
    notify(element: Element, isIntersecting: boolean): void {
        if (!this.watched.has(element)) return;
        this.callback(
            [{ target: element, isIntersecting } as IntersectionObserverEntry],
            this as unknown as IntersectionObserver,
        );
    }
}

export const intersection = {
    observers: [] as FakeIntersectionObserver[],

    reset(): void {
        this.observers = [];
    },

    /** Moves every element that a live observer watches near the window ([near]) or away from it. */
    show(near = true): void {
        for (const observer of [...this.observers]) {
            for (const element of [...observer.watched]) observer.notify(element, near);
        }
    },
};

export { FakeIntersectionObserver };
