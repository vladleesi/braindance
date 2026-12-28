// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, fireEvent, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { strings } from "../strings";
import { fakeApp } from "../testing/fakes";
import { noticeView } from "../testing/libraryFakes";
import { renderApp } from "../testing/render";

afterEach(() => {
    vi.useRealTimers();
});

describe("Notifications and feedback", () => {
    it("says notifications are coming in a polite toast that leaves after four seconds", async () => {
        await renderApp("/");
        vi.useFakeTimers({ toFake: ["setTimeout", "clearTimeout"] });
        fireEvent.click(screen.getByRole("button", { name: strings.notifications }));

        const region = screen.getByRole("status");
        expect(region.textContent).toContain(strings.notifications);
        act(() => vi.advanceTimersByTime(3999));
        expect(region.textContent).toContain(strings.notifications);
        act(() => vi.advanceTimersByTime(1));
        expect(region.textContent).not.toContain(strings.notifications);
    });

    it("keeps an action toast for ten seconds, and holds any toast while the pointer or focus is on it", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        vi.useFakeTimers({ toFake: ["setTimeout", "clearTimeout"] });
        act(() => fake.notices.state.set(noticeView({ id: 7 })));
        const region = screen.getByRole("status");
        expect(within(region).getByRole("button", { name: strings.libraryNotice.undo })).toBeTruthy();
        act(() => vi.advanceTimersByTime(5000));
        fireEvent.pointerEnter(region);
        act(() => vi.advanceTimersByTime(60000));
        expect(region.textContent).toContain("Added to Playing");
        fireEvent.pointerLeave(region);
        act(() => vi.advanceTimersByTime(9999));
        expect(region.textContent).toContain("Added to Playing");
        act(() => vi.advanceTimersByTime(1));
        expect(region.textContent).not.toContain("Added to Playing");
        // A plain toast still goes after four seconds.
        fireEvent.click(screen.getByRole("button", { name: strings.notifications }));
        act(() => vi.advanceTimersByTime(3999));
        expect(region.textContent).toContain(strings.notifications);
        act(() => vi.advanceTimersByTime(1));
        expect(region.textContent).not.toContain(strings.notifications);
    });

    it("keeps its time while a modal dialog covers the page, so it never comes back stale", async () => {
        const fake = fakeApp();
        // The page's root, which a modal dialog makes inert. The test's own container has no such id.
        const root = document.createElement("div");
        root.id = "root";
        document.body.append(root);
        await renderApp("/", fake);
        vi.useFakeTimers({ toFake: ["setTimeout", "clearTimeout"] });
        await act(async () => {
            root.setAttribute("inert", "");
        });
        act(() => fake.notices.state.set(noticeView({ id: 8 })));
        const region = screen.getByRole("status");
        act(() => vi.advanceTimersByTime(9999));
        expect(region.textContent).toContain("Added to Playing");
        act(() => vi.advanceTimersByTime(1));
        expect(region.textContent, "gone under the dialog").not.toContain("Added to Playing");
        await act(async () => {
            root.removeAttribute("inert");
        });
        expect(region.textContent, "not back once the dialog closes").not.toContain("Added to Playing");
        expect(fake.notices.dismiss).toHaveBeenCalledWith(8);
        root.remove();
    });

    it("is not held by a control that went with the toast before it", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        vi.useFakeTimers({ toFake: ["setTimeout", "clearTimeout"] });
        act(() => fake.notices.state.set(noticeView({ id: 9, canUndo: false, listPath: "/lists/one" })));
        const region = screen.getByRole("status");
        const view = within(region).getByRole("link", { name: strings.libraryNotice.viewList });
        // Following the link focuses it and takes the toast, and the focus, away with no blur event.
        act(() => view.focus());
        act(() => {
            fireEvent.click(view);
        });
        expect(region.textContent).not.toContain("Added to Playing");
        act(() => fake.notices.state.set(noticeView({ id: 10, status: { name: "Backlog" } })));
        expect(region.textContent).toContain("Added to Backlog");
        act(() => vi.advanceTimersByTime(10_000));
        expect(region.textContent, "the next toast still leaves").not.toContain("Added to Backlog");
    });

    it("names an icon-only button in a tooltip after 400 ms", async () => {
        await renderApp("/");
        vi.useFakeTimers({ toFake: ["setTimeout", "clearTimeout"] });
        const bell = screen.getByRole("button", { name: strings.notifications });
        act(() => bell.focus());
        const tooltip = () => bell.parentElement?.querySelector(".bd-tooltip");
        act(() => vi.advanceTimersByTime(399));
        expect(tooltip()).toBeFalsy();
        act(() => vi.advanceTimersByTime(1));
        expect(tooltip()?.textContent).toBe(strings.notifications);
        act(() => document.dispatchEvent(new KeyboardEvent("keydown", { key: "Escape" })));
        expect(tooltip()).toBeFalsy();
    });
});
