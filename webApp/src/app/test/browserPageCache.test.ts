// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { afterEach, describe, expect, it } from "vitest";
import { browserPageCache } from "../bridge/browserPageCache";

const transition = (type: string, persisted: boolean) => new PageTransitionEvent(type, { persisted });

/** The browser's own page cache service, driven with the events a browser sends. */
describe("The browser's page cache service", () => {
    afterEach(() => browserPageCache.setHidden(false));

    function listen() {
        const calls: string[] = [];
        const stop = browserPageCache.listen({
            onHide: (persisted) => calls.push(`hide persisted=${persisted}`),
            onShow: (persisted) => calls.push(`show persisted=${persisted}`),
            onResume: () => calls.push("resume"),
            onStorageChange: (...args: unknown[]) => calls.push(`storage args=${args.length}`),
            onTraverse: (...args: unknown[]) => calls.push(`traverse args=${args.length}`),
        });
        return { calls, stop };
    }

    it("passes on pagehide and pageshow with whether the page is kept", () => {
        const { calls, stop } = listen();
        window.dispatchEvent(transition("pagehide", true));
        window.dispatchEvent(transition("pageshow", false));
        expect(calls).toEqual(["hide persisted=true", "show persisted=false"]);
        stop();
    });

    it("says resume when the page becomes visible or takes focus", () => {
        const { calls, stop } = listen();
        document.dispatchEvent(new Event("visibilitychange"));
        window.dispatchEvent(new Event("focus"));
        expect(calls).toEqual(["resume", "resume"]);
        stop();
    });

    it("does not call a page that becomes hidden a resume", () => {
        const { calls, stop } = listen();
        Object.defineProperty(document, "visibilityState", { value: "hidden", configurable: true });
        try {
            document.dispatchEvent(new Event("visibilitychange"));
        } finally {
            Reflect.deleteProperty(document, "visibilityState");
        }
        expect(calls).toEqual([]);
        stop();
    });

    it("says so when another page changed the storage and when the page moved through its history", () => {
        const { calls, stop } = listen();
        window.dispatchEvent(new StorageEvent("storage"));
        window.dispatchEvent(new PopStateEvent("popstate"));
        expect(calls).toEqual(["storage args=0", "traverse args=0"]);
        stop();
    });

    it("passes nothing of a storage event on, not the key nor either value", () => {
        const { calls, stop } = listen();
        window.dispatchEvent(
            new StorageEvent("storage", { key: "braindance.signedIn", oldValue: "ann", newValue: "bob" }),
        );
        expect(calls, "the handler is called without arguments").toEqual(["storage args=0"]);
        stop();
    });

    it("removes every listener when stopped", () => {
        const { calls, stop } = listen();
        stop();
        window.dispatchEvent(transition("pagehide", true));
        window.dispatchEvent(transition("pageshow", true));
        document.dispatchEvent(new Event("visibilitychange"));
        window.dispatchEvent(new Event("focus"));
        window.dispatchEvent(new StorageEvent("storage"));
        window.dispatchEvent(new PopStateEvent("popstate"));
        expect(calls).toEqual([]);
    });

    it("hides through CSSOM, and showing leaves no style attribute behind", () => {
        const root = document.documentElement;
        browserPageCache.setHidden(true);
        expect(root.style.visibility).toBe("hidden");
        expect(window.getComputedStyle(root).visibility).toBe("hidden");
        browserPageCache.setHidden(false);
        expect(window.getComputedStyle(root).visibility).not.toBe("hidden");
        expect(root.getAttribute("style"), "no empty style attribute is left behind").toBeNull();
    });
});
