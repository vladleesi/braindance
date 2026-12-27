// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { clearCampaignWhenSettled } from "../analytics/campaignAddress";
import type { CountingPhase } from "../analytics/visitCounting";
import { Cell } from "../bridge/preferences";

const CAMPAIGN = "utm_source=reddit&utm_medium=social&utm_campaign=evergreen&utm_content=sidebar";
const STATE = { routerSlot: 7 };

/** Counting in [phase] on a page opened at [address], with the browser's Back played by the test. */
function setup(address: string, phase: CountingPhase | null) {
    window.history.replaceState(STATE, "", address);
    const view = phase === null ? null : new Cell<{ phase: CountingPhase }>({ phase });
    clearCampaignWhenSettled(view);
    return {
        go: (next: CountingPhase) => view?.set({ phase: next }),
        move: () => window.dispatchEvent(new PopStateEvent("popstate", { state: STATE })),
    };
}
const shown = () => window.location.pathname + window.location.search + window.location.hash;

describe("The campaign in the address bar", () => {
    const listen = window.addEventListener.bind(window);
    let listening = new AbortController();
    beforeEach(() => {
        window.history.replaceState(null, "", "/");
        listening = new AbortController();
        vi.spyOn(window, "addEventListener").mockImplementation(
            (type: string, listener: EventListenerOrEventListenerObject) =>
                listen(type, listener, { signal: listening.signal }),
        );
    });
    afterEach(() => listening.abort());

    it("stays while the question is open and the script is on its way, and goes once the visit is counted", () => {
        const page = setup(`/?${CAMPAIGN}`, "asking");
        expect(shown()).toBe(`/?${CAMPAIGN}`);
        page.go("starting");
        expect(shown()).toBe(`/?${CAMPAIGN}`);
        page.go("counting");
        expect(shown()).toBe("/");
    });

    it.each(["denied", "failed", "stopped", null] as const)(
        "goes at once when nothing will be counted: %s",
        (phase) => {
            setup(`/links?${CAMPAIGN}`, phase);
            expect(shown()).toBe("/links");
        },
    );

    it("keeps the rest of the address as written, the router's state, and the history's length", () => {
        const length = window.history.length;
        setup("/about?q=a%20b+c&utm_source=reddit&UTM_term=x&empty=&utm_id&my_utm_x=1#faq", "denied");
        expect(shown()).toBe("/about?q=a%20b+c&empty=&my_utm_x=1#faq");
        expect(window.history.state).toEqual(STATE);
        expect(window.history.length).toBe(length);
    });

    it("leaves an address without a campaign alone", () => {
        const page = setup("/discover?q=zelda#top", "asking");
        const replace = vi.spyOn(window.history, "replaceState");
        page.go("counting");
        page.move();
        expect(replace).not.toHaveBeenCalled();
        replace.mockRestore();
    });

    it("cleans the first entry when Back returns to it after the answer, and not before", () => {
        const page = setup(`/?${CAMPAIGN}`, "asking");
        page.move();
        expect(shown()).toBe(`/?${CAMPAIGN}`);
        window.history.replaceState(STATE, "", "/library");
        page.go("counting");
        window.history.replaceState(STATE, "", `/?${CAMPAIGN}`);
        page.move();
        expect(shown()).toBe("/");
    });

    it("does not stop the others who follow the answer when the browser refuses the change", () => {
        window.history.replaceState(STATE, "", `/?${CAMPAIGN}`);
        const view = new Cell<{ phase: CountingPhase }>({ phase: "asking" });
        clearCampaignWhenSettled(view);
        const box = vi.fn<() => void>();
        view.subscribe(box);
        const refused = vi.spyOn(window.history, "replaceState").mockImplementation(() => {
            throw new DOMException("too many calls", "SecurityError");
        });
        expect(() => view.set({ phase: "denied" })).not.toThrow();
        expect(refused).toHaveBeenCalled();
        expect(box).toHaveBeenCalledOnce();
    });
});
