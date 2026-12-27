// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, cleanup, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { AccountPanelKind, AccountPhase, ErrorKind, SignInStageKind, UserPhase } from "braindance";
import { afterEach, describe, expect, it, vi } from "vitest";
import { authStrings } from "../components/auth/authStrings";
import { userStrings } from "../components/profile/userStrings";
import { settingsStrings } from "../components/settings/settingsStrings";
import { strings } from "../strings";
import {
    accountView,
    type FakeAccount,
    type FakeApp,
    fakeApp,
    panelView,
    sessionView,
    signInView,
} from "../testing/fakes";
import { media } from "../testing/media";
import { profileSettingsView, userView } from "../testing/profileFakes";
import { findPage, renderApp } from "../testing/render";

const main = () => within(screen.getByRole("main"));

/** The running heads on the page, as text. */
const heads = () => [...document.querySelectorAll(".bd-running-head__strap")].map((strap) => strap.textContent);

/** Whether [element], or anything between it and the head that holds it, is a heading, a link or a tab stop. */
function isInteractive(element: Element): boolean {
    const head = element.closest(".bd-running-head");
    for (let node: Element | null = element; node && node !== head?.parentElement; node = node.parentElement) {
        if (node.matches("h1, h2, h3, h4, h5, h6, a, button, [tabindex]")) return true;
    }
    return false;
}

function signedInFake(): FakeApp {
    const fake = fakeApp();
    fake.session.set(sessionView({ signedIn: true, label: "Ada" }));
    return fake;
}

describe("The running head of sign-in and the focused steps", () => {
    async function openSignIn(desktop: boolean) {
        media.desktop = desktop;
        const fake = fakeApp();
        await renderApp("/sign-in", fake);
        const holder = fake.signIns[fake.signIns.length - 1];
        act(() => holder?.state.set(signInView(SignInStageKind.EmailSignIn)));
    }

    it("is plain text over Back and the title on a computer, and under the bar on a phone", async () => {
        await openSignIn(true);
        expect(heads()).toEqual([authStrings.auth.kicker]);
        const strap = document.querySelector(".bd-running-head__strap") as HTMLElement;
        expect(isInteractive(strap)).toBe(false);
        expect(strap.closest(".bd-running-head")?.querySelector("a, button, [tabindex]")).toBeNull();
        const column = document.querySelector(".bd-auth__column") as HTMLElement;
        expect(column.firstElementChild?.classList.contains("bd-running-head")).toBe(true);
        expect(column.querySelector(".bd-auth__head h1")).not.toBeNull();
        cleanup();

        await openSignIn(false);
        expect(heads()).toEqual([authStrings.auth.kicker]);
        const bar = document.querySelector(".bd-auth-bar") as HTMLElement;
        expect(bar.nextElementSibling?.querySelector(".bd-running-head__strap")?.textContent).toBe(
            authStrings.auth.kicker,
        );
        expect(bar.parentElement?.firstElementChild).toBe(bar);
    });

    it("is not a heading, a link or a tab stop, and the page keeps its one h1", async () => {
        for (const desktop of [true, false]) {
            await openSignIn(desktop);
            expect(screen.getAllByRole("heading", { level: 1 })).toHaveLength(1);
            expect(screen.queryByRole("heading", { name: authStrings.auth.kicker })).toBeNull();
            expect(screen.queryByRole("link", { name: authStrings.auth.kicker })).toBeNull();
            expect(screen.queryByRole("button", { name: authStrings.auth.kicker })).toBeNull();
            cleanup();
        }
    });

    it("names no address and no state, on every step", async () => {
        media.desktop = true;
        const fake = fakeApp();
        await renderApp("/sign-in", fake);
        const holder = fake.signIns[fake.signIns.length - 1];
        for (const stage of [
            SignInStageKind.Options,
            SignInStageKind.EmailSignIn,
            SignInStageKind.EmailSignUp,
            SignInStageKind.ConfirmEmail,
            SignInStageKind.ForgotPassword,
            SignInStageKind.ResetPassword,
            SignInStageKind.ChooseUsername,
        ]) {
            act(() => holder?.state.set(signInView(stage, { email: "ada@example.com" })));
            expect(heads()).toEqual([authStrings.auth.kicker]);
        }
    });

    it("is the same in Security's focused steps, which share the frame and the words", async () => {
        for (const desktop of [true, false]) {
            media.desktop = desktop;
            const fake = signedInFake();
            const original = fake.app.openAccount;
            fake.app.openAccount = vi.fn(() => {
                const holder = original() as unknown as FakeAccount;
                holder.state.set(accountView(AccountPhase.Ready, { panel: panelView(AccountPanelKind.SetPassword) }));
                return holder as never;
            });
            await renderApp("/settings/security", fake);
            await waitFor(() => expect(heads()).toEqual([authStrings.auth.kicker]));
            expect(document.querySelector(".bd-auth")).not.toBeNull();
            expect(document.querySelector(".bd-settings")).toBeNull();
            cleanup();
        }
    });
});

describe("The running head of Settings", () => {
    it("opens every part on a computer, across both columns, with the same words", async () => {
        for (const path of ["/settings/profile", "/settings/security", "/settings/appearance"]) {
            await renderApp(path, signedInFake());
            await main().findByRole("heading", { level: 2 });
            expect(heads()).toEqual([settingsStrings.kicker]);
            const page = document.querySelector(".bd-settings") as HTMLElement;
            expect(page.firstElementChild?.classList.contains("bd-running-head")).toBe(true);
            expect(page.firstElementChild?.nextElementSibling?.classList.contains("bd-settings__aside")).toBe(true);
            expect(isInteractive(page.querySelector(".bd-running-head__strap") as Element)).toBe(false);
            cleanup();
        }
    });

    it("shows the same words to a guest, over the one part there is", async () => {
        await renderApp("/settings");
        expect(heads()).toEqual([settingsStrings.kicker]);
    });

    it("sits under the bar of the phone's list of parts, with no way back of its own", async () => {
        media.desktop = false;
        await renderApp("/settings", signedInFake());
        expect(heads()).toEqual([settingsStrings.kicker]);
        const bar = document.querySelector(".bd-page-bar") as HTMLElement;
        expect(bar.nextElementSibling?.firstElementChild?.classList.contains("bd-running-head")).toBe(true);
        expect(screen.queryByRole("navigation", { name: strings.breadcrumb })).toBeNull();
    });

    it("leads from a part on a phone back to Settings, as a way back under the bar", async () => {
        media.desktop = false;
        const fake = signedInFake();
        fake.profileSeed.view = profileSettingsView();
        await renderApp("/settings/profile", fake);
        const way = screen.getByRole("navigation", { name: strings.breadcrumb });
        const back = within(way).getByRole("link", { name: strings.pages.Settings });
        expect(back.getAttribute("href")).toBe("/settings");
        expect((document.querySelector(".bd-page-bar") as HTMLElement).nextElementSibling).toBe(
            way.closest(".bd-running-head"),
        );
        // The part's own name stays as hidden text, so a screen reader still hears where it is.
        expect(within(way).getByText(settingsStrings.publicProfile).getAttribute("aria-current")).toBe("page");
        expect(screen.getAllByRole("heading", { level: 1 })).toHaveLength(1);

        await userEvent.click(back);
        expect(await findPage(strings.pages.Settings)).toBeTruthy();
        expect(window.location.pathname).toBe("/settings");
        expect(heads()).toEqual([settingsStrings.kicker]);
    });
});

describe("Settings' side column", () => {
    afterEach(() => {
        vi.restoreAllMocks();
        Object.defineProperty(window, "innerHeight", { value: 768, configurable: true });
    });

    /** Gives the column the height [column] and the window [windowHeight], as jsdom has no layout. */
    function layout(column: number, windowHeight: number) {
        Object.defineProperty(window, "innerHeight", { value: windowHeight, configurable: true });
        vi.spyOn(HTMLElement.prototype, "offsetHeight", "get").mockImplementation(function (this: HTMLElement) {
            return this.classList.contains("bd-settings__aside") ? column : 0;
        });
        document.documentElement.style.setProperty("--bd-sticky-top", "73px");
    }
    const aside = () => document.querySelector(".bd-settings__aside") as HTMLElement;

    it("sticks only while the whole column fits the window, so Tab never lands on a link off screen", async () => {
        layout(250, 900);
        await renderApp("/settings/appearance", signedInFake());
        expect(aside().style.getPropertyValue("--bd-rail-position")).toBe("sticky");
        expect(aside().style.getPropertyValue("--bd-rail-top")).toBe("97px");
        // At large text or in a short window the column is taller than what is left, and it goes with the page.
        layout(900, 700);
        act(() => window.dispatchEvent(new Event("resize")));
        expect(aside().style.getPropertyValue("--bd-rail-position")).toBe("static");
    });
});

describe("The running head of a profile", () => {
    async function open(view = userView(), signedIn = false) {
        const fake = fakeApp();
        if (signedIn) fake.session.set(sessionView({ signedIn: true, label: "Yellow Comet" }));
        fake.profileSeed.user = view;
        await renderApp("/u/pixel_moth", fake);
        return fake;
    }
    const heads_ = Object.values(userStrings.heads);

    it("says it is a player's profile for someone else's, and never names them", async () => {
        for (const desktop of [true, false]) {
            media.desktop = desktop;
            await open();
            expect(heads()).toEqual([userStrings.heads.other]);
            cleanup();
        }
    });

    it("says it is yours on your own public profile, and that it is yours alone while it is private", async () => {
        for (const desktop of [true, false]) {
            media.desktop = desktop;
            await open(userView({ isOwn: true }), true);
            expect(heads()).toEqual([userStrings.heads.own]);
            cleanup();
            await open(userView({ phase: UserPhase.OwnPrivate, isOwn: true, joinedText: null, bio: null }), true);
            expect(heads()).toEqual([userStrings.heads.ownPrivate]);
            // The private head does not call it public next to a Private tag.
            expect(main().getByText(userStrings.ownerTags.private)).toBeTruthy();
            expect(document.body.textContent).not.toContain(userStrings.heads.own);
            cleanup();
        }
    });

    it("is a row in the header, 20px with the strap and the rule, on a phone after the bar", async () => {
        media.desktop = false;
        await open();
        const header = document.querySelector(".bd-user__header") as HTMLElement;
        const bar = header.querySelector(".bd-user__bar") as HTMLElement;
        expect(bar.nextElementSibling?.classList.contains("bd-running-head")).toBe(true);
        expect(bar.nextElementSibling?.nextElementSibling?.classList.contains("bd-user__identity")).toBe(true);
    });

    it("has none on the one page that private, hidden, unknown and bad addresses all get", async () => {
        for (const desktop of [true, false]) {
            media.desktop = desktop;
            await open(userView({ phase: UserPhase.NotAvailable, name: null, handle: "someone_private" }));
            expect(heads()).toEqual([]);
            expect(document.querySelector(".bd-running-head")).toBeNull();
            for (const words of heads_) expect(document.body.textContent).not.toContain(words);
            expect(document.body.textContent).not.toContain("someone_private");
            cleanup();
        }
    });

    it("holds an empty 20px row without words while it loads, since whose page it is is not known yet", async () => {
        for (const desktop of [true, false]) {
            media.desktop = desktop;
            await open(userView({ phase: UserPhase.Loading, name: null }));
            expect(document.querySelector(".bd-running-head")).toBeNull();
            const place = document.querySelector(".bd-user__head-place") as HTMLElement;
            expect(place.textContent).toBe("");
            expect(place.closest("[aria-hidden='true']")).not.toBeNull();
            for (const words of heads_) expect(document.body.textContent).not.toContain(words);
            expect(document.body.textContent).not.toContain("pixel_moth");
            cleanup();
        }
    });

    it("holds the phone's bar in the loading shape, empty, so the picture does not drop when the profile arrives", async () => {
        await open(userView({ phase: UserPhase.Loading, name: null }));
        const bar = document.querySelector(".bd-user__header > .bd-user__bar") as HTMLElement;
        expect(bar.children).toHaveLength(0);
        expect(bar.textContent).toBe("");
        expect(bar.closest("[aria-hidden='true']")).not.toBeNull();
        expect(bar.nextElementSibling?.className).toBe("bd-user__head-place");
    });

    it("has none when the read failed", async () => {
        await open(userView({ phase: UserPhase.Failed, error: ErrorKind.RateLimited }));
        expect(document.querySelector(".bd-running-head")).toBeNull();
        for (const words of heads_) expect(document.body.textContent).not.toContain(words);
    });
});

describe("The profile's tabs and status chips", () => {
    async function open(path = "/u/pixel_moth") {
        const fake = fakeApp();
        fake.profileSeed.user = userView({
            statuses: [
                { status: null, count: 128, countText: "128" },
                { status: { name: "Playing" }, count: 4, countText: "4" },
            ],
        });
        await renderApp(path, fake);
    }

    it("name each tab with its count as a phrase, while its text keeps the number against the word", async () => {
        await open();
        const tabs = within(screen.getByRole("navigation", { name: userStrings.tabsNav }));
        expect(tabs.getByRole("link", { name: "Games 128" }).textContent).toBe("Games128");
        expect(tabs.getByRole("link", { name: "Wishlist 24" })).toBeTruthy();
        expect(tabs.getByRole("link", { name: "Lists 3" })).toBeTruthy();
        // A tab with no count keeps its plain name.
        expect(tabs.getByRole("link", { name: "Overview" })).toBeTruthy();
        for (const count of document.querySelectorAll(".bd-user__tab-count")) {
            expect(count.classList.contains("bd-numeral")).toBe(true);
        }
    });

    it("draw a status chip's count as a numeral, named as 'Playing 4'", async () => {
        await open("/u/pixel_moth/games");
        const all = within(screen.getByRole("radiogroup", { name: userStrings.statuses }));
        expect(all.getByRole("radio", { name: "All 128" })).toBeTruthy();
        expect(all.getByRole("radio", { name: `${strings.libraryNotice.status.Playing} 4` })).toBeTruthy();
        for (const count of document.querySelectorAll(".bd-choice__count")) {
            expect(count.classList.contains("bd-numeral")).toBe(true);
        }
    });
});
