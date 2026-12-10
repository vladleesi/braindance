// SPDX-License-Identifier: MPL-2.0

import { act, fireEvent, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { strings } from "../strings";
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
