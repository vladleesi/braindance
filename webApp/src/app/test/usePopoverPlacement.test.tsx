// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, renderHook } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
    type DialogChoice,
    forgetMeasuredPinned,
    usePopoverPlacement,
} from "../components/library/usePopoverPlacement";
import type { ToastPresence } from "../components/shell/Toast";

/** Records what the hook observes, and lets a test deliver a size change, as the browser would in its next frame. */
class FakeResizeObserver {
    static instances: FakeResizeObserver[] = [];
    observed: Element[] = [];
    disconnected = false;
    constructor(private readonly callback: (entries: unknown[]) => void) {
        FakeResizeObserver.instances.push(this);
    }
    observe(element: Element) {
        this.observed.push(element);
    }
    disconnect() {
        this.disconnected = true;
    }
    /** A report of sizes, such as the browser makes in a frame. Without entries it is a size change to something. */
    deliver(entries: unknown[] = []) {
        this.callback(entries);
    }
}

const rect = (top: number, left = 100) => ({
    x: 0,
    y: top,
    top,
    bottom: top + 40,
    left,
    right: left + 100,
    width: 100,
    height: 40,
    toJSON: () => ({}),
});

describe("usePopoverPlacement", () => {
    let box: { current: HTMLElement };
    let opener: HTMLElement;
    let openerTop: number;
    let openerLeft: number;
    let openerReads: number;

    beforeEach(() => {
        FakeResizeObserver.instances = [];
        forgetMeasuredPinned();
        vi.stubGlobal("ResizeObserver", FakeResizeObserver);
        Object.defineProperty(window, "innerHeight", { value: 900, configurable: true });
        // Too narrow to stand beside a button: the tests of that set their own width.
        Object.defineProperty(window, "innerWidth", { value: 480, configurable: true });
        box = { current: document.createElement("div") };
        // In the page, as a button that opens a popover is: one the page has replaced is not followed.
        opener = document.body.appendChild(document.createElement("button"));
        openerTop = 100;
        openerLeft = 100;
        openerReads = 0;
        vi.spyOn(HTMLElement.prototype, "scrollHeight", "get").mockReturnValue(300);
        vi.spyOn(opener, "getBoundingClientRect").mockImplementation(() => {
            openerReads += 1;
            return rect(openerTop, openerLeft);
        });
    });

    afterEach(() => {
        opener.remove();
        Object.defineProperty(window, "innerWidth", { value: 1024, configurable: true });
        Object.defineProperty(window, "innerHeight", { value: 768, configurable: true });
    });

    const noToast: ToastPresence = { showing: false, region: { current: null } };

    const stayPopover = { ready: false, onNeedsDialog: () => {} };

    function mount(toast: ToastPresence = noToast, choice: DialogChoice = stayPopover) {
        return renderHook(({ presence, dialog }) => usePopoverPlacement(box, opener, presence, dialog), {
            initialProps: { presence: toast, dialog: choice },
        });
    }

    it("reads the button once for each placement, and the toast only while one shows", () => {
        const region = document.createElement("div");
        const regionReads = vi.spyOn(region, "getBoundingClientRect").mockReturnValue(rect(828) as DOMRect);
        const view = mount({ showing: false, region: { current: region } });
        expect(openerReads).toBe(1);
        expect(regionReads).not.toHaveBeenCalled();
        view.rerender({ presence: { showing: true, region: { current: region } }, dialog: stayPopover });
        expect(openerReads).toBe(2);
        expect(regionReads).toHaveBeenCalledOnce();
    });

    it("sets state only when the placement changed, and places in the next frame, never in the observer's callback", () => {
        vi.useFakeTimers({ toFake: ["requestAnimationFrame", "cancelAnimationFrame"] });
        try {
            const view = mount();
            const [observer] = FakeResizeObserver.instances;
            expect(view.result.current.style).toEqual({ top: 148, left: 100, maxHeight: undefined });
            const placement = view.result.current;
            const frame = () => act(() => vi.advanceTimersByTime(20));
            // The first report is the size it has when it is first watched, which the placement has just read.
            act(() => observer?.deliver());
            frame();
            expect(openerReads).toBe(1);
            act(() => observer?.deliver());
            expect(openerReads, "a size change is only noted in the callback, where its writes would resize it").toBe(
                1,
            );
            frame();
            expect(openerReads).toBe(2);
            expect(view.result.current, "the same placement is the same object").toBe(placement);
            openerTop = 200;
            act(() => observer?.deliver());
            frame();
            expect(view.result.current.style.top).toBe(248);
            expect(view.result.current).not.toBe(placement);
        } finally {
            vi.useRealTimers();
        }
    });

    it("measures at once, before anything is drawn, when what it shows changes", () => {
        const view = mount(noToast, { ready: true, content: "Loading", onNeedsDialog: () => {} });
        expect(openerReads).toBe(1);
        view.rerender({ presence: noToast, dialog: { ready: true, content: "Open", onNeedsDialog: () => {} } });
        expect(openerReads, "placed in the same commit, not a frame later").toBe(2);
    });

    it("takes the popover reaching the height it was asked for as nothing new, and any other size as news", () => {
        vi.useFakeTimers({ toFake: ["requestAnimationFrame", "cancelAnimationFrame"] });
        try {
            mount();
            const [observer] = FakeResizeObserver.instances;
            const sized = (target: Element, blockSize: number) => ({ target, borderBoxSize: [{ blockSize }] });
            const frame = () => act(() => vi.advanceTimersByTime(20));
            act(() => observer?.deliver());
            // The popover is 300 high, as placed.
            act(() => observer?.deliver([sized(box.current, 300)]));
            frame();
            expect(openerReads).toBe(1);
            act(() => observer?.deliver([sized(box.current, 301)]));
            frame();
            expect(openerReads, "within a pixel of it").toBe(1);
            act(() => observer?.deliver([sized(box.current, 340)]));
            frame();
            expect(openerReads, "a size of its own").toBe(2);
            act(() => observer?.deliver([sized(opener, 300)]));
            frame();
            expect(openerReads, "the button, whatever its size").toBe(3);
        } finally {
            vi.useRealTimers();
        }
    });

    it("measures again when what the popover holds changes, but not for an attribute", async () => {
        vi.useFakeTimers({ toFake: ["requestAnimationFrame", "cancelAnimationFrame"] });
        try {
            mount();
            box.current.dataset.density = "compact";
            await Promise.resolve();
            act(() => vi.advanceTimersByTime(20));
            expect(openerReads, "an attribute is not content").toBe(1);
            box.current.append(document.createElement("div"));
            await Promise.resolve();
            act(() => vi.advanceTimersByTime(20));
            expect(openerReads).toBe(2);
        } finally {
            vi.useRealTimers();
        }
    });

    it("watches the popover and the button, and places once for the resizes of a frame", () => {
        vi.useFakeTimers({ toFake: ["requestAnimationFrame", "cancelAnimationFrame"] });
        try {
            const view = mount();
            const [observer] = FakeResizeObserver.instances;
            expect(observer?.observed).toEqual([box.current, opener]);
            openerTop = 300;
            act(() => {
                window.dispatchEvent(new Event("resize"));
                window.dispatchEvent(new Event("resize"));
                window.dispatchEvent(new Event("resize"));
            });
            expect(openerReads, "nothing is read before the frame").toBe(1);
            act(() => vi.advanceTimersByTime(20));
            expect(openerReads).toBe(2);
            expect(view.result.current.style.top).toBe(348);
        } finally {
            vi.useRealTimers();
        }
    });

    it("keeps the popover inside the window's width", () => {
        Object.defineProperty(window, "innerWidth", { value: 1000, configurable: true });
        try {
            openerLeft = 900;
            // Its 320px and the edge's 8px stay between it and the right edge.
            expect(mount().result.current.style.left).toBe(672);
            openerLeft = 2;
            expect(mount().result.current.style.left).toBe(8);
        } finally {
            Object.defineProperty(window, "innerWidth", { value: 1024, configurable: true });
        }
    });

    it("keeps an open popover beside its button where it is when the button's label changes its width", () => {
        vi.useFakeTimers({ toFake: ["requestAnimationFrame", "cancelAnimationFrame"] });
        Object.defineProperty(window, "innerWidth", { value: 1440, configurable: true });
        Object.defineProperty(window, "innerHeight", { value: 600, configurable: true });
        let openerWidth = 176;
        vi.spyOn(opener, "getBoundingClientRect").mockImplementation(
            () => ({ ...rect(300, 100), right: 100 + openerWidth, width: openerWidth }) as DOMRect,
        );
        try {
            // Under the button 600 - 8 - 348 = 244, and above it 300 - 8 - 88 = 204: neither has the popover's 300.
            const view = mount(noToast, { ready: true, content: "Open", onNeedsDialog: () => {} });
            const [observer] = FakeResizeObserver.instances;
            const frame = () => act(() => vi.advanceTimersByTime(20));
            expect(view.result.current.style.left, "at the button's right edge").toBe(100 + 176 + 8);
            const top = view.result.current.style.top;
            act(() => observer?.deliver());
            frame();
            // Picking a status gives the button a shorter label.
            openerWidth = 160;
            act(() => observer?.deliver());
            frame();
            expect(view.result.current.style.left, "where it stood, not 16px nearer").toBe(100 + 176 + 8);
            expect(view.result.current.style.top).toBe(top);
            // A longer one moves it out of the button's way.
            openerWidth = 200;
            act(() => observer?.deliver());
            frame();
            expect(view.result.current.style.left).toBe(100 + 200 + 8);
        } finally {
            vi.useRealTimers();
        }
    });

    it("moves a toast that would cover an open popover aside, instead of moving the popover", () => {
        Object.defineProperty(window, "innerWidth", { value: 1440, configurable: true });
        Object.defineProperty(window, "innerHeight", { value: 600, configurable: true });
        openerTop = 300;
        openerLeft = 600;
        // The popover beside the button, at 600 + 100 + 8 = 708 to 1028, meets a toast centred in the window.
        vi.spyOn(box.current, "getBoundingClientRect").mockImplementation(
            () =>
                ({
                    ...rect(Number.parseFloat(box.current.style.top) || 0),
                    left: 708,
                    right: 1028,
                    width: 320,
                }) as DOMRect,
        );
        const region = document.createElement("div");
        vi.spyOn(region, "getBoundingClientRect").mockReturnValue({ ...rect(528), width: 300 } as DOMRect);
        const open = { ready: true, content: "Open", onNeedsDialog: () => {} };
        const view = mount({ showing: false, region: { current: region } }, open);
        const placed = view.result.current.style;
        view.rerender({ presence: { showing: true, region: { current: region } }, dialog: open });
        expect(view.result.current.style, "not moved or capped for the toast").toEqual(placed);
        expect(region.style.getPropertyValue("--bd-toast-left"), "centred in the room left of it").toBe("354px");
        view.rerender({ presence: { showing: false, region: { current: region } }, dialog: open });
        expect(region.style.getPropertyValue("--bd-toast-left")).toBe("");
    });

    it("measures the popover's width, which is 20rem and so 400px at a 20px root font size", () => {
        Object.defineProperty(window, "innerWidth", { value: 1000, configurable: true });
        const root = document.documentElement;
        root.style.fontSize = "20px";
        try {
            // jsdom lays nothing out, so the box has the width its style gives it: 20rem of the root's size.
            const rootSize = Number.parseFloat(getComputedStyle(root).fontSize);
            expect(rootSize).toBe(20);
            vi.spyOn(box.current, "getBoundingClientRect").mockReturnValue({
                ...rect(0),
                width: 20 * rootSize,
            } as DOMRect);
            openerLeft = 900;
            expect(mount().result.current.style.left, "kept inside the right edge by 400, not 320").toBe(592);
        } finally {
            root.style.fontSize = "";
            Object.defineProperty(window, "innerWidth", { value: 1024, configurable: true });
        }
    });

    it("stops watching when it goes away", () => {
        const view = mount();
        const [observer] = FakeResizeObserver.instances;
        view.unmount();
        expect(observer?.disconnected).toBe(true);
        const reads = openerReads;
        window.dispatchEvent(new Event("resize"));
        expect(openerReads).toBe(reads);
    });

    describe("while the page scrolls", () => {
        let scrollY: number;
        const scrollPage = (by: number) => {
            scrollY += by;
            openerTop -= by;
            Object.defineProperty(window, "scrollY", { value: scrollY, configurable: true });
        };

        beforeEach(() => {
            scrollY = 0;
            Object.defineProperty(window, "scrollY", { value: 0, configurable: true });
            document.body.append(box.current);
            vi.useFakeTimers({ toFake: ["requestAnimationFrame", "cancelAnimationFrame"] });
        });

        afterEach(() => {
            vi.useRealTimers();
            box.current.remove();
            Object.defineProperty(window, "scrollY", { value: 0, configurable: true });
        });

        const startAt = (viewportTop: number, pageScroll: number) => {
            openerTop = viewportTop;
            scrollY = pageScroll;
            Object.defineProperty(window, "scrollY", { value: pageScroll, configurable: true });
        };

        it("places once for the scrolls of a frame, and sets nothing when the popover stays where it is", () => {
            startAt(400, 100);
            const view = mount();
            const placement = view.result.current;
            // Under the button: 400 + 40 + 8 in the window, and 100 more in the page.
            expect(placement.style.top).toBe(548);
            act(() => {
                scrollPage(30);
                document.dispatchEvent(new Event("scroll"));
                scrollPage(10);
                document.dispatchEvent(new Event("scroll"));
            });
            expect(openerReads, "nothing is read before the frame").toBe(1);
            act(() => vi.advanceTimersByTime(20));
            expect(openerReads).toBe(2);
            expect(view.result.current, "the button moved with the page, so the popover has not moved").toBe(placement);
        });

        it("decides again about the room when the scroll changes it, and stays attached to the button", () => {
            startAt(400, 400);
            const view = mount();
            expect(view.result.current.style.top).toBe(848);
            act(() => {
                scrollPage(-350);
                document.dispatchEvent(new Event("scroll"));
                vi.advanceTimersByTime(20);
            });
            // The button is now at 750 in the window, with too little room below, so the popover is above it: it hangs
            // 8px over the button, which is at 800 in the page.
            expect(view.result.current.style.top).toBe(792);
            expect(view.result.current.style.transform).toBe("translateY(-100%)");
        });

        it("ignores the scrolling of the popover's own lists", () => {
            mount();
            act(() => {
                box.current.dispatchEvent(new Event("scroll"));
                vi.advanceTimersByTime(20);
            });
            expect(openerReads).toBe(1);
        });

        it("stops listening when it goes away", () => {
            const view = mount();
            view.unmount();
            act(() => {
                document.dispatchEvent(new Event("scroll"));
                vi.advanceTimersByTime(20);
            });
            expect(openerReads).toBe(1);
        });
    });

    describe("keeping its density while the page scrolls", () => {
        let scrollY: number;
        let scrollReads: number;
        let regularHeight: number;
        let compactHeight: number;
        let attributeWrites: MutationObserver;
        const frame = () => act(() => vi.advanceTimersByTime(20));
        const scrollBy = (by: number) => {
            scrollY += by;
            openerTop -= by;
            Object.defineProperty(window, "scrollY", { value: scrollY, configurable: true });
            document.dispatchEvent(new Event("scroll"));
        };

        beforeEach(() => {
            scrollY = 300;
            Object.defineProperty(window, "scrollY", { value: 300, configurable: true });
            Object.defineProperty(window, "innerHeight", { value: 500, configurable: true });
            scrollReads = 0;
            regularHeight = 300;
            compactHeight = 200;
            vi.spyOn(HTMLElement.prototype, "scrollHeight", "get").mockImplementation(function (this: HTMLElement) {
                scrollReads += 1;
                return this.dataset.density === "compact" ? compactHeight : regularHeight;
            });
            box.current.dataset.density = "regular";
            document.body.append(opener, box.current);
            attributeWrites = new MutationObserver(() => {});
            attributeWrites.observe(box.current, { attributes: true });
            vi.useFakeTimers({ toFake: ["requestAnimationFrame", "cancelAnimationFrame"] });
        });

        afterEach(() => {
            attributeWrites.disconnect();
            vi.useRealTimers();
            opener.remove();
            box.current.remove();
            Object.defineProperty(window, "scrollY", { value: 0, configurable: true });
        });

        it("writes no density and measures nothing for a plain scroll, only moving and capping again", () => {
            openerTop = 40;
            const view = mount();
            expect(view.result.current.density).toBe("regular");
            attributeWrites.takeRecords();
            const readsBefore = scrollReads;
            scrollBy(10);
            scrollBy(10);
            frame();
            expect(attributeWrites.takeRecords(), "no density or other attribute written").toEqual([]);
            expect(scrollReads, "the box is not measured").toBe(readsBefore);
            expect(openerReads, "the button is read once for the frame").toBe(2);
            expect(view.result.current.style.top).toBe(openerTop + 48 + scrollY);
        });

        it("measures again, writing the density, when the density it kept no longer fits", () => {
            openerTop = 40;
            const view = mount();
            attributeWrites.takeRecords();
            // The button is at 300 in a window 500 high: 144 below and 204 above, which regular rows (300) do not
            // fit, and compact ones (200) do, above.
            scrollBy(-260);
            frame();
            expect(box.current.dataset.density).toBe("compact");
            expect(view.result.current.density).toBe("compact");
            expect(view.result.current.style.top).toBe(300 - 8 + scrollY);
            // Back where regular rows fit again, compact rows are kept and nothing is written or measured.
            attributeWrites.takeRecords();
            const readsBefore = scrollReads;
            scrollBy(260);
            frame();
            expect(view.result.current.density).toBe("compact");
            expect(attributeWrites.takeRecords()).toEqual([]);
            expect(scrollReads).toBe(readsBefore);
        });

        it("ignores the scrolls of boxes that cannot move the button, and follows those of the boxes that hold it", () => {
            const holder = document.createElement("div");
            document.body.append(holder);
            holder.append(opener);
            const carousel = document.createElement("div");
            document.body.append(carousel);
            openerTop = 40;
            mount();
            carousel.dispatchEvent(new Event("scroll"));
            frame();
            expect(openerReads, "a carousel beside it").toBe(1);
            holder.dispatchEvent(new Event("scroll"));
            frame();
            expect(openerReads, "a box around it").toBe(2);
            carousel.remove();
            holder.remove();
        });

        it("cancels a frame it was waiting for when it goes away", () => {
            const view = mount();
            window.dispatchEvent(new Event("resize"));
            view.unmount();
            frame();
            expect(openerReads, "nothing is placed after it is gone").toBe(1);
        });

        it("sets the density it chose on the box when the last one it measured was another", () => {
            Object.defineProperty(window, "innerHeight", { value: 500, configurable: true });
            // Compact rows need 100 and 96 of the lists, which fit above, so no dialog is asked for.
            compactHeight = 100;
            openerTop = 300;
            mount(noToast, { ready: true, onNeedsDialog: () => {} });
            // Regular rows (300) do not fit and compact ones (100) do, above. Asking about a dialog measures compact
            // first and regular after, so regular is what the box was left with.
            expect(box.current.dataset.density).toBe("compact");
        });
    });

    describe("hanging from its button", () => {
        beforeEach(() => {
            document.body.append(opener, box.current);
            vi.useFakeTimers({ toFake: ["requestAnimationFrame", "cancelAnimationFrame"] });
        });

        afterEach(() => {
            vi.useRealTimers();
            opener.remove();
            box.current.remove();
        });

        it("keeps the edge it shares with the button where it is when the popover above grows", () => {
            // The button is at 700 in a window 900 high: 144 below, 604 above, which holds the 300 it is.
            openerTop = 700;
            const view = mount();
            expect(view.result.current.style).toMatchObject({ top: 692, transform: "translateY(-100%)" });
            // Its content grows, as when the choices arrive.
            vi.spyOn(HTMLElement.prototype, "scrollHeight", "get").mockReturnValue(450);
            act(() => {
                window.dispatchEvent(new Event("resize"));
                vi.advanceTimersByTime(20);
            });
            expect(view.result.current.style, "the bottom edge is 8px over the button, as it was").toMatchObject({
                top: 692,
                transform: "translateY(-100%)",
            });
        });

        it("holds the height of the lists while the choices load above the button, and lets go when they arrive", () => {
            openerTop = 700;
            const loading = { ready: true, content: "Loading", onNeedsDialog: () => {} };
            const view = mount(noToast, loading);
            // 604 above the button, less the 300 that stays in view.
            expect(view.result.current.style).toMatchObject({ "--bd-picker-reserve": "304px" });
            view.rerender({ presence: noToast, dialog: { ...loading, content: "Open" } });
            expect(view.result.current.style).not.toHaveProperty("--bd-picker-reserve");
        });

        it("places it while loading as it will be open with many lists, so it does not move to another side", () => {
            openerTop = 700;
            const loading = { ready: true, content: "Loading", onNeedsDialog: () => {} };
            const view = mount(noToast, loading);
            // 300 would fit above, uncapped. Taken as capped by many lists, it is above and capped to the room, 604.
            expect(view.result.current.style).toMatchObject({ top: 692, maxHeight: 604 });
            view.rerender({ presence: noToast, dialog: { ...loading, content: "Open" } });
            expect(view.result.current.style.top, "the same side, and the same edge by the button").toBe(692);
            expect(view.result.current.style.maxHeight).toBeUndefined();
        });

        it("holds nothing under the button, where the statuses do not move as the popover grows", () => {
            const view = mount(noToast, { ready: true, content: "Loading", onNeedsDialog: () => {} });
            expect(view.result.current.style).not.toHaveProperty("--bd-picker-reserve");
        });

        it("hangs from its top under the button, with no transform", () => {
            const view = mount();
            expect(view.result.current.style.top).toBe(148);
            expect(view.result.current.style.transform).toBeUndefined();
        });
    });

    describe("while fonts load", () => {
        let fonts: EventTarget;

        beforeEach(() => {
            fonts = new EventTarget();
            Object.defineProperty(document, "fonts", { value: fonts, configurable: true });
            vi.useFakeTimers({ toFake: ["requestAnimationFrame", "cancelAnimationFrame"] });
        });

        afterEach(() => {
            vi.useRealTimers();
            Reflect.deleteProperty(document, "fonts");
        });

        it("measures again once in the next frame when a font has loaded, and stops listening when it goes away", () => {
            const view = mount();
            fonts.dispatchEvent(new Event("loadingdone"));
            fonts.dispatchEvent(new Event("loadingdone"));
            expect(openerReads, "nothing is read before the frame").toBe(1);
            act(() => vi.advanceTimersByTime(20));
            expect(openerReads).toBe(2);
            view.unmount();
            fonts.dispatchEvent(new Event("loadingdone"));
            act(() => vi.advanceTimersByTime(20));
            expect(openerReads, "nothing after it is gone").toBe(2);
        });
    });

    describe("choosing a dialog", () => {
        const tooShort = () => Object.defineProperty(window, "innerHeight", { value: 400, configurable: true });

        it("asks for one once, when the choices are shown and not even the pinned part fits", () => {
            tooShort();
            const asked = vi.fn();
            const view = mount(noToast, { ready: false, onNeedsDialog: asked });
            expect(asked, "the pinned part is only measured on the choices").not.toHaveBeenCalled();
            view.rerender({ presence: noToast, dialog: { ready: true, onNeedsDialog: asked } });
            expect(asked).toHaveBeenCalledOnce();
            view.rerender({ presence: { ...noToast, showing: true }, dialog: { ready: true, onNeedsDialog: asked } });
            expect(asked).toHaveBeenCalledOnce();
        });

        it("decides from the pinned part measured before when the choices are not there to measure", () => {
            const first = mount(noToast, { ready: true, onNeedsDialog: () => {} });
            first.unmount();
            tooShort();
            opener.remove();
            opener = document.body.appendChild(document.createElement("button"));
            vi.spyOn(opener, "getBoundingClientRect").mockImplementation(() => rect(openerTop, openerLeft));
            const asked = vi.fn();
            mount(noToast, { ready: false, onNeedsDialog: asked });
            expect(asked, "the 300px measured before, and 96 of the lists, do not fit in 244").toHaveBeenCalledOnce();
        });

        it("waits for something to measure when nothing was measured before", () => {
            tooShort();
            const asked = vi.fn();
            mount(noToast, { ready: false, onNeedsDialog: asked });
            expect(asked).not.toHaveBeenCalled();
        });

        it("allows for height the pinned part is still to gain when the decision is made before the choices", () => {
            Object.defineProperty(window, "innerHeight", { value: 700, configurable: true });
            // Below: 700 - 8 - 148 = 544. The 300 pinned and 96 of the lists fit, and 160 more would not.
            const fits = vi.fn();
            mount(noToast, { ready: true, slack: 0, onNeedsDialog: fits });
            expect(fits).not.toHaveBeenCalled();
            forgetMeasuredPinned();
            opener.remove();
            opener = document.body.appendChild(document.createElement("button"));
            vi.spyOn(opener, "getBoundingClientRect").mockImplementation(() => rect(openerTop, openerLeft));
            const tooMuch = vi.fn();
            mount(noToast, { ready: true, slack: 160, onNeedsDialog: tooMuch });
            expect(tooMuch).toHaveBeenCalledOnce();
        });

        it("never asks for one after the popover was shown with room, whatever happens to the room", () => {
            const asked = vi.fn();
            const view = mount(noToast, { ready: true, onNeedsDialog: asked });
            tooShort();
            view.rerender({ presence: { ...noToast, showing: true }, dialog: { ready: true, onNeedsDialog: asked } });
            act(() => {
                window.dispatchEvent(new Event("resize"));
            });
            expect(asked).not.toHaveBeenCalled();
        });
    });
});
