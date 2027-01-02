// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { fireEvent, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { EventPhase, EventStatusKey } from "braindance";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { shareStrings } from "../components/browse/share";
import { eventCard, eventView, type FakeApp, fakeApp } from "../testing/fakes";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

const LINK = "https://app.test/events/1";

/** The Share button of an event's page: what it tells the shared code, and only after the link really left. */
describe("Sharing, counted", () => {
    let fake: FakeApp;
    let writeText: ReturnType<typeof vi.fn>;
    const shared = () => fake.analytics.shared.mock.calls;

    async function open() {
        fake = fakeApp();
        const holderOf = fake.app.openEvent;
        fake.app.openEvent = vi.fn((id: number) => {
            const holder = holderOf(id);
            (holder as unknown as { state: { set(value: unknown): void } }).state.set(
                eventView(EventPhase.Ready, eventCard(1, EventStatusKey.Upcoming, "INDIE Live Expo"), []),
            );
            return holder;
        });
        await renderApp("/events/1", fake);
    }

    const menu = () => document.querySelector(".bd-share__menu") as HTMLElement;
    const press = () => userEvent.click(screen.getByRole("button", { name: "Share this event" }));

    beforeEach(() => {
        vi.stubEnv("VITE_WEB_ORIGIN", "https://app.test");
        writeText = vi.fn(() => Promise.resolve());
        Object.defineProperty(navigator, "clipboard", { configurable: true, value: { writeText } });
    });

    afterEach(() => {
        vi.unstubAllEnvs();
        Reflect.deleteProperty(navigator, "share");
        Reflect.deleteProperty(navigator, "clipboard");
    });

    it("tells of a copy once, after the link was copied", async () => {
        await open();
        await press();
        expect(shared()).toEqual([]);
        await userEvent.click(screen.getByRole("button", { name: "Copy link" }));
        await waitFor(() => expect(shared()).toEqual([[LINK, "copy"]]));
        expect(writeText).toHaveBeenCalledWith(LINK);
    });

    it("tells of nothing when the copy failed", async () => {
        await open();
        writeText.mockRejectedValue(new Error("denied"));
        await press();
        await userEvent.click(screen.getByRole("button", { name: "Copy link" }));
        await screen.findByText("The link could not be copied.");
        expect(shared()).toEqual([]);
    });

    it("tells of a target once when it is pressed, whichever way, and never of the menu opening", async () => {
        await open();
        await press();
        expect(shared()).toEqual([]);
        // The footer has links of its own, such as X, so only the menu's are looked at.
        const link = (name: string) => within(menu()).getByRole("link", { name: new RegExp(name) });
        // The links would open pages, which jsdom does not do. The click is the press.
        await userEvent.click(link("Email"));
        expect(shared()).toEqual([[LINK, "email"]]);

        await press();
        fireEvent(link("^X\\("), new MouseEvent("auxclick", { bubbles: true, cancelable: true, button: 1 }));
        fireEvent(link("Bluesky"), new MouseEvent("auxclick", { bubbles: true, cancelable: true, button: 2 }));
        expect(shared()).toEqual([
            [LINK, "email"],
            [LINK, "x"],
        ]);
        await userEvent.click(link("Reddit"));
        expect(shared().at(-1)).toEqual([LINK, "reddit"]);
        expect(shared()).toHaveLength(3);
    });

    it("tells of the system sheet only when it took the link", async () => {
        await open();
        const share = vi.fn(() => Promise.resolve());
        Object.defineProperty(navigator, "share", { configurable: true, value: share });
        await press();
        await waitFor(() => expect(shared()).toEqual([[LINK, "sheet"]]));
        expect(share).toHaveBeenCalledTimes(1);
    });

    it("tells of nothing when the sheet is closed, and the menu does not open for it", async () => {
        await open();
        Object.defineProperty(navigator, "share", {
            configurable: true,
            value: vi.fn(() => Promise.reject(new DOMException("closed", "AbortError"))),
        });
        await press();
        await waitFor(() => expect((navigator.share as ReturnType<typeof vi.fn>).mock.calls).toHaveLength(1));
        expect(shared()).toEqual([]);
        expect(screen.getByRole("button", { name: "Share this event" }).getAttribute("aria-expanded")).toBe("false");
    });

    it("tells of nothing when the sheet failed, and the menu opens instead", async () => {
        await open();
        Object.defineProperty(navigator, "share", {
            configurable: true,
            value: vi.fn(() => Promise.reject(new Error("no"))),
        });
        await press();
        await screen.findByRole("button", { name: "Copy link" });
        expect(shared()).toEqual([]);
    });

    it("tells of a copy on a phone, where a link that has no sheet is copied at once", async () => {
        media.desktop = false;
        await open();
        await press();
        await waitFor(() => expect(shared()).toEqual([[LINK, "copy"]]));
    });

    it("never lets a failure of the shared code reach the page", async () => {
        await open();
        fake.analytics.shared.mockImplementation(() => {
            throw new Error("boom");
        });
        await press();
        await userEvent.click(screen.getByRole("button", { name: "Copy link" }));
        await screen.findByText(shareStrings.linkCopied);
    });
});
