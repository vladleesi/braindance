// SPDX-License-Identifier: MPL-2.0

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

    it("removes every listener when stopped", () => {
        const { calls, stop } = listen();
        stop();
        window.dispatchEvent(transition("pagehide", true));
        window.dispatchEvent(transition("pageshow", true));
        document.dispatchEvent(new Event("visibilitychange"));
        window.dispatchEvent(new Event("focus"));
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
