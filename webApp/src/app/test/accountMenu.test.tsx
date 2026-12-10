// SPDX-License-Identifier: MPL-2.0

import { act, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { SessionView } from "braindance";
import { describe, expect, it } from "vitest";
import { strings } from "../strings";
import { fakeApp } from "../testing/fakes";
import { renderApp } from "../testing/render";

function accountButton(): HTMLElement {
    return screen.getByRole("button", { name: strings.account });
}

describe("Account menu", () => {
    it("opens for a guest with Sign in, Profile, the theme, and the project links", async () => {
        await renderApp("/");
        expect(accountButton().getAttribute("aria-expanded")).toBe("false");
        await userEvent.click(accountButton());
        expect(accountButton().getAttribute("aria-expanded")).toBe("true");

        const menu = document.getElementById(accountButton().getAttribute("aria-controls") ?? "");
        if (!menu) throw new Error("no menu");
        const inMenu = within(menu);
        expect(inMenu.getByText(strings.guest)).toBeTruthy();
        expect(inMenu.getByRole("link", { name: strings.signIn }).getAttribute("href")).toBe("/sign-in");
        expect(inMenu.getByRole("link", { name: strings.profileAndSettings }).getAttribute("href")).toBe("/profile");
        expect(inMenu.getByRole("radiogroup", { name: strings.theme })).toBeTruthy();
        const support = inMenu.getByRole("link", { name: new RegExp(strings.contactSupport) });
        expect(support.getAttribute("href")).toBe("mailto:support@example.com");
        expect(support.getAttribute("target")).toBeNull();
        const notes = inMenu.getByRole("link", { name: new RegExp(strings.releaseNotes) });
        expect(notes.getAttribute("rel")).toBe("noopener noreferrer");
    });

    it("closes on Escape and gives focus back to the button", async () => {
        await renderApp("/");
        await userEvent.click(accountButton());
        await userEvent.tab();
        await userEvent.keyboard("{Escape}");
        expect(accountButton().getAttribute("aria-expanded")).toBe("false");
        expect(document.activeElement).toBe(accountButton());
    });

    it("traps nothing: tabbing past its last item closes it", async () => {
        await renderApp("/");
        await userEvent.click(accountButton());
        for (let step = 0; step < 12 && accountButton().getAttribute("aria-expanded") === "true"; step++) {
            await userEvent.tab();
        }
        expect(accountButton().getAttribute("aria-expanded")).toBe("false");
    });

    it("closes on a press outside and when a page opens", async () => {
        await renderApp("/");
        await userEvent.click(accountButton());
        await userEvent.click(screen.getByRole("main"));
        expect(accountButton().getAttribute("aria-expanded")).toBe("false");

        await userEvent.click(accountButton());
        await userEvent.click(screen.getByRole("link", { name: strings.profileAndSettings }));
        expect(window.location.pathname).toBe("/profile");
        expect(accountButton().getAttribute("aria-expanded")).toBe("false");
    });

    it("shows the signed-in name with Account in place of Sign in", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        act(() => fake.session.set({ signedIn: true, name: "Ada", resolving: false } as unknown as SessionView));
        await userEvent.click(accountButton());

        expect(screen.getByText("Ada")).toBeTruthy();
        expect(screen.getByRole("link", { name: strings.account }).getAttribute("href")).toBe("/account");
        expect(screen.queryByRole("link", { name: strings.signIn })).toBeNull();
        expect(screen.queryByText(strings.guest)).toBeNull();
    });

    it("never shows a generic word that later becomes a name", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        act(() => fake.session.set({ signedIn: true, name: null, resolving: true } as unknown as SessionView));
        await userEvent.click(accountButton());
        expect(screen.queryByText(strings.signedIn)).toBeNull();

        act(() => fake.session.set({ signedIn: true, name: null, resolving: false } as unknown as SessionView));
        expect(screen.getByText(strings.signedIn)).toBeTruthy();
    });
});
