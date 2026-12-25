// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { PageCache } from "../bridge/pageCacheGuard";

/** The browser's back and forward cache and the page's visibility, which the tests drive by hand. */
export class FakePageCache implements PageCache {
    hidden = false;
    changes = 0;
    private hideListeners: Array<(persisted: boolean) => void> = [];
    private showListeners: Array<(persisted: boolean) => void> = [];
    private resumeListeners: Array<() => void> = [];
    private storageListeners: Array<() => void> = [];
    private traverseListeners: Array<() => void> = [];
    private delayed: Array<() => void> = [];

    get listening() {
        return (
            this.hideListeners.length +
            this.showListeners.length +
            this.resumeListeners.length +
            this.storageListeners.length +
            this.traverseListeners.length
        );
    }

    listen(handlers: Parameters<PageCache["listen"]>[0]) {
        this.hideListeners.push(handlers.onHide);
        this.showListeners.push(handlers.onShow);
        this.resumeListeners.push(handlers.onResume);
        this.storageListeners.push(handlers.onStorageChange);
        this.traverseListeners.push(handlers.onTraverse);
        return () => {
            this.hideListeners = this.hideListeners.filter((it) => it !== handlers.onHide);
            this.showListeners = this.showListeners.filter((it) => it !== handlers.onShow);
            this.resumeListeners = this.resumeListeners.filter((it) => it !== handlers.onResume);
            this.storageListeners = this.storageListeners.filter((it) => it !== handlers.onStorageChange);
            this.traverseListeners = this.traverseListeners.filter((it) => it !== handlers.onTraverse);
        };
    }

    setHidden(hidden: boolean) {
        this.hidden = hidden;
        this.changes += 1;
    }

    later(_delayMs: number, action: () => void) {
        this.delayed.push(action);
    }

    leave(persisted: boolean) {
        for (const listener of [...this.hideListeners]) listener(persisted);
    }

    come(persisted: boolean) {
        for (const listener of [...this.showListeners]) listener(persisted);
    }

    resume() {
        for (const listener of [...this.resumeListeners]) listener();
    }

    /** Another page of the origin changed the browser's storage. */
    storageChanges() {
        for (const listener of [...this.storageListeners]) listener();
    }

    /** The page moved through its history without leaving the document. */
    traverse() {
        for (const listener of [...this.traverseListeners]) listener();
    }

    timePasses() {
        const due = this.delayed;
        this.delayed = [];
        for (const action of due) action();
    }
}
