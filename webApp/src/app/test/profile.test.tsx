// SPDX-License-Identifier: MPL-2.0

import { act, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { strings } from "../strings";
import { type FakeApp, fakeApp, sessionView } from "../testing/fakes";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

function card(): HTMLElement {
    return screen.getByRole("region", { name: strings.profilePage.account });
}

function signIn(fake: FakeApp, overrides: Parameters<typeof sessionView>[0] = {}) {
    act(() => fake.session.set(sessionView({ signedIn: true, label: "Ada", ...overrides })));
}

describe("Profile account card for someone signed in", () => {
    it("shows the initial, Signed in as, and the label, with Account and security and Sign out", async () => {
        const fake = fakeApp();
        await renderApp("/profile", fake);
        signIn(fake);

        const inCard = within(card());
        expect(card().querySelector(".bd-account-card__avatar")?.textContent).toBe("A");
        expect(inCard.getByText(strings.signedInAs)).toBeTruthy();
        const name = inCard.getByRole("heading", { level: 2, name: "Ada" });
        expect(name.getAttribute("title")).toBe("Ada");
        const account = inCard.getByRole("link", { name: strings.accountAndSecurity });
        expect(account.getAttribute("href")).toBe("/account");
        expect(account.className).toContain("bd-button--primary");
        expect(account.querySelector("svg")).toBeTruthy();
        expect(inCard.getByRole("button", { name: strings.signOut })).toBeTruthy();
        expect(inCard.getByText(strings.profilePage.comingSoon)).toBeTruthy();
        expect(inCard.queryByText(strings.profilePage.comingWithAccounts)).toBeNull();
        expect(inCard.queryByRole("link", { name: strings.signIn })).toBeNull();
    });

    it("shows the user icon and a bar while the label is read, and never the word Signed in", async () => {
        const fake = fakeApp();
        await renderApp("/profile", fake);
        signIn(fake, { label: null, resolving: true });

        expect(card().querySelector(".bd-account-card__avatar svg")).toBeTruthy();
        expect(within(card()).getByText(strings.signedInAs)).toBeTruthy();
        expect(within(card()).queryByText(strings.signedIn)).toBeNull();
        expect(card().querySelector(".bd-skeleton")).toBeTruthy();
    });

    it("says only Signed in when no label can be read", async () => {
        const fake = fakeApp();
        await renderApp("/profile", fake);
        signIn(fake, { label: null });

        expect(within(card()).getByRole("heading", { level: 2, name: strings.signedIn })).toBeTruthy();
        expect(within(card()).queryByText(strings.signedInAs)).toBeNull();
    });

    it("signs out through Kotlin once, is busy while it runs, and moves focus to Sign in after", async () => {
        const fake = fakeApp();
        await renderApp("/profile", fake);
        signIn(fake);

        await userEvent.dblClick(within(card()).getByRole("button", { name: strings.signOut }));
        expect(fake.signOut).toHaveBeenCalledTimes(1);

        signIn(fake, { signingOut: true });
        const busy = within(card()).getByRole("button", { name: strings.signOut });
        expect(busy.getAttribute("aria-busy")).toBe("true");
        await userEvent.click(busy);
        expect(fake.signOut).toHaveBeenCalledTimes(1);

        act(() => fake.session.set(sessionView()));

        const link = within(card()).getByRole("link", { name: strings.signIn });
        expect(document.activeElement).toBe(link);
        expect(window.location.pathname).toBe("/profile");
        expect(screen.getAllByText(strings.signedOut)).toHaveLength(1);
        expect(within(card()).getByText(strings.profilePage.comingWithAccounts)).toBeTruthy();
    });

    it("leaves the focus alone when the person moved it elsewhere before the sign-out ended", async () => {
        const fake = fakeApp();
        await renderApp("/profile", fake);
        signIn(fake);
        await userEvent.click(within(card()).getByRole("button", { name: strings.signOut }));
        const search = screen.getByRole("searchbox") as HTMLElement;
        search.focus();

        act(() => fake.session.set(sessionView()));

        expect(document.activeElement).toBe(search);
    });

    it("does not take the focus when someone else ends the session", async () => {
        const fake = fakeApp();
        await renderApp("/profile", fake);
        signIn(fake);

        act(() => fake.session.set(sessionView()));

        expect(document.activeElement).not.toBe(within(card()).getByRole("link", { name: strings.signIn }));
    });
});

describe("Profile account card for a guest", () => {
    it("is unchanged: Guest, the invitation, Sign in, and Coming with accounts", async () => {
        await renderApp("/profile");

        const inCard = within(card());
        expect(inCard.getByRole("heading", { level: 2, name: strings.guest })).toBeTruthy();
        expect(inCard.getByText(strings.guestDescription)).toBeTruthy();
        expect(inCard.getByRole("link", { name: strings.signIn }).getAttribute("href")).toBe("/sign-in");
        expect(inCard.getByText(strings.profilePage.comingWithAccounts)).toBeTruthy();
        expect(inCard.queryByRole("button", { name: strings.signOut })).toBeNull();
        expect(card().querySelector(".bd-account-card__avatar svg")).toBeTruthy();
    });
});

describe("Profile theme cards", () => {
    it("marks only the chosen theme's preview, which wears the trail through its class", async () => {
        const fake = fakeApp();
        await renderApp("/profile", fake);
        const group = screen.getByRole("radiogroup", { name: strings.profilePage.appearance });

        const checked = () => Array.from(group.querySelectorAll(".bd-theme-card.is-checked"));
        expect(checked()).toHaveLength(1);
        expect(checked()[0]?.textContent).toBe(strings.themeDark);

        await userEvent.click(within(group).getByRole("radio", { name: strings.themeLight }));

        expect(fake.choose).toHaveBeenCalledTimes(1);
        expect(checked()).toHaveLength(1);
        expect(checked()[0]?.textContent).toBe(strings.themeLight);
    });
});

describe("Profile data credits", () => {
    const credits = () =>
        screen.getByRole("region", { name: strings.profilePage.about }).querySelector(".bd-about__credits");

    it("leaves the IGDB and GamerPower credits to the footer on a computer", async () => {
        await renderApp("/profile");

        expect(credits()).toBeNull();
        const footer = screen.getByRole("contentinfo");
        expect(within(footer).getByRole("link", { name: new RegExp(strings.igdb) })).toBeTruthy();
        expect(within(footer).getByRole("link", { name: new RegExp(strings.gamerPower) })).toBeTruthy();
    });

    it("keeps the credits on a phone, which has no footer", async () => {
        media.desktop = false;
        await renderApp("/profile");

        expect(screen.queryByRole("contentinfo")).toBeNull();
        expect(credits()?.textContent).toContain(strings.igdb);
        expect(credits()?.textContent).toContain(strings.gamerPower);
    });
});
