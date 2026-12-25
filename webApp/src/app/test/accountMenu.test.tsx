// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { act, render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { AppProvider } from "../bridge/AppContext";
import { MobileHeader } from "../components/shell/Headers";
import { ToastProvider } from "../components/shell/Toast";
import { pageFrame } from "../router/pages";
import { RouterProvider } from "../router/RouterContext";
import { Router } from "../router/router";
import { strings } from "../strings";
import { type FakeApp, fakeApp, sessionView } from "../testing/fakes";
import { media } from "../testing/media";
import { PAGE_LOAD_TIMEOUT_MS, renderApp } from "../testing/render";

function accountButton(): HTMLElement {
    return screen.getByRole("button", { name: strings.account });
}

function menu(): HTMLElement {
    const panel = document.getElementById(accountButton().getAttribute("aria-controls") ?? "");
    if (!panel) throw new Error("no menu");
    return panel;
}

function isOpen(): boolean {
    return accountButton().getAttribute("aria-expanded") === "true";
}

/** The accessible names of the menu's keyboard stops, in order. */
function stops(): string[] {
    return Array.from(menu().querySelectorAll<HTMLElement>("a[href], button, input[type=radio]:checked")).map(
        (element) =>
            element instanceof HTMLInputElement
                ? `theme:${element.value}`
                : (element.textContent ?? "").replace(/\s*\(opens in a new tab\)/, "").trim(),
    );
}

const ada = { signedIn: true, label: "Ada" };

function signIn(fake: FakeApp, overrides: Parameters<typeof sessionView>[0] = {}) {
    act(() => fake.session.set(sessionView({ ...ada, ...overrides })));
}

async function openMenu(path = "/", fake: FakeApp = fakeApp()) {
    await renderApp(path, fake);
    await userEvent.click(accountButton());
    return fake;
}

describe("Account menu for a guest", () => {
    it("shows who they are, Sign in, Settings, the theme, and the project links, in that order", async () => {
        await openMenu();
        const inMenu = within(menu());
        expect(inMenu.getByText(strings.guest)).toBeTruthy();
        expect(inMenu.getByText(strings.menuGuestNote)).toBeTruthy();
        expect(inMenu.getByRole("link", { name: strings.signIn }).getAttribute("href")).toBe("/sign-in");
        expect(stops()).toEqual([
            strings.signIn,
            strings.settings,
            "theme:dark",
            `${strings.whatsNew}${strings.newTag}, ${strings.newRelease}`,
            strings.contactSupport,
        ]);
        expect(inMenu.queryByText(strings.yourProfile)).toBeNull();
        expect(inMenu.queryByText(strings.signOut)).toBeNull();
        expect(inMenu.getByRole("link", { name: strings.settings }).getAttribute("href")).toBe("/settings");
        const support = inMenu.getByRole("link", { name: new RegExp(strings.contactSupport) });
        expect(support.getAttribute("href")).toBe("mailto:support@example.com");
        expect(support.getAttribute("target")).toBeNull();
        const whatsNew = inMenu.getByRole("link", { name: new RegExp(strings.whatsNew) });
        expect(whatsNew.getAttribute("href")).toBe("/changelog");
        expect(whatsNew.getAttribute("target")).toBeNull();
    });

    it("is a plain disclosure: closed at rest, no menu role, no popup promise", async () => {
        await renderApp("/");
        const button = accountButton();
        expect(button.getAttribute("aria-expanded")).toBe("false");
        expect(button.hasAttribute("aria-haspopup")).toBe(false);
        expect(button.getAttribute("aria-controls")).toBeTruthy();
        await userEvent.click(button);
        expect(document.querySelector("[role=menu], [role=menuitem]")).toBeNull();
        expect(button.hasAttribute("aria-haspopup")).toBe(false);
    });

    it("has the user icon in the button, and no initial", async () => {
        await renderApp("/");
        expect(accountButton().querySelector("svg")).toBeTruthy();
        expect(accountButton().textContent).toBe("");
    });
});

describe("Account menu for someone signed in", () => {
    it("lists Your profile, Settings, the theme, the links, and Sign out, with no Sign in", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        signIn(fake);
        // This version's notes were opened, so What's new carries no New tag.
        act(() => fake.changelogSeen.set(fake.app.build.version));
        await userEvent.click(accountButton());

        expect(stops()).toEqual([
            strings.yourProfile,
            strings.settings,
            "theme:dark",
            strings.whatsNew,
            strings.contactSupport,
            strings.signOut,
        ]);
        const inMenu = within(menu());
        expect(inMenu.getByRole("link", { name: strings.yourProfile }).getAttribute("href")).toBe("/settings/profile");
        expect(inMenu.getByRole("link", { name: strings.settings }).getAttribute("href")).toBe("/settings");
        expect(inMenu.queryByRole("link", { name: strings.signIn })).toBeNull();
        expect(inMenu.queryByRole("link", { name: strings.account })).toBeNull();
        expect(inMenu.queryByText(strings.guest)).toBeNull();
    });

    it("sends Your profile to the player's own page once Kotlin knows the username, and to Settings until then", async () => {
        const fake = fakeApp();
        signIn(fake);
        await renderApp("/", fake);
        await userEvent.click(accountButton());
        expect(fake.ownProfileRefresh).toHaveBeenCalled();
        expect(within(menu()).getByRole("link", { name: strings.yourProfile }).getAttribute("href")).toBe(
            "/settings/profile",
        );

        act(() => fake.ownProfile.set("/u/yellow_comet"));
        expect(within(menu()).getByRole("link", { name: strings.yourProfile }).getAttribute("href")).toBe(
            "/u/yellow_comet",
        );
    });

    it("names the account first by its label, with the label in a title for long ones", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        const long = "a.very.long.address.that.does.not.fit.on.one.line@example.com";
        signIn(fake, { label: long });
        await userEvent.click(accountButton());

        const label = within(menu()).getByText(long);
        expect(label.getAttribute("title")).toBe(long);
        expect(label.className).toContain("bd-menu__label");
    });

    it("shows a bar and never the word Signed in while the label is read", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        signIn(fake, { label: null, resolving: true });
        await userEvent.click(accountButton());

        expect(within(menu()).queryByText(strings.signedIn)).toBeNull();
        expect(menu().querySelector(".bd-skeleton")).toBeTruthy();
        expect(menu().querySelector(".bd-menu__avatar svg")).toBeTruthy();
    });

    it("says only Signed in when no label can be read", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        signIn(fake, { label: null, resolving: false });
        await userEvent.click(accountButton());

        expect(within(menu()).getByText(strings.signedIn)).toBeTruthy();
    });

    it("puts the theme's name and its chosen value on one line, as the board draws them", () => {
        // jsdom has no layout, so the rule is read as the style sheet states it, as the other style tests do.
        const css = readFileSync(resolve(import.meta.dirname, "../styles/shell.css"), "utf8");
        const text = css.match(/\n\.bd-menu__theme-text \{([^}]*)\}/)?.[1] ?? "";

        expect(text).toContain("align-items: baseline;");
        expect(text).not.toContain("flex-direction: column;");
    });

    it("keeps the identity out of the keyboard's way", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        signIn(fake);
        await userEvent.click(accountButton());
        const identity = menu().querySelector(".bd-menu__identity");
        expect(identity?.querySelector("a, button, input, [tabindex]")).toBeNull();
    });
});

describe("Header avatar", () => {
    it("shows the initial, hidden from screen readers, and keeps the account's name", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        signIn(fake);

        const button = accountButton();
        expect(button.textContent).toBe("A");
        expect(button.querySelector("[aria-hidden=true]")?.textContent).toBe("A");
        expect(button.getAttribute("aria-label")).toBe(strings.account);
        expect(button.getAttribute("title")).toBeNull();
        expect(button.textContent).not.toContain("Ada");
    });

    it("shows the user icon while the account is not known", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        signIn(fake, { label: null, resolving: true });

        expect(accountButton().querySelector("svg")).toBeTruthy();
        expect(accountButton().textContent).toBe("");
    });

    it("wears the ring while its menu is open and on Settings, then not", async () => {
        await renderApp("/");
        expect(accountButton().classList.contains("is-current")).toBe(false);
        await userEvent.click(accountButton());
        expect(accountButton().classList.contains("is-current")).toBe(true);
        await userEvent.keyboard("{Escape}");
        expect(accountButton().classList.contains("is-current")).toBe(false);
    });

    it.each(["/settings", "/profile", "/account"])("wears the ring on %s", async (path) => {
        await renderApp(path);
        expect(accountButton().classList.contains("is-current")).toBe(true);
    });

    it("wears the ring on the phone's Settings link when its page is the account's, with the initial", async () => {
        // Phones draw their own bar on Settings, so the shell's header is drawn here as the frame says.
        media.desktop = false;
        const fake = fakeApp();
        await renderApp("/", fake);
        signIn(fake);
        const router = new Router(fake.app.routes, window, "/", null);
        render(
            <AppProvider app={fake.app}>
                <RouterProvider router={router}>
                    <ToastProvider>
                        <MobileHeader frame={{ ...pageFrame(null), account: true, mobileHeader: true }} />
                    </ToastProvider>
                </RouterProvider>
            </AppProvider>,
        );
        const link = screen.getAllByRole("link", { name: strings.settings }).at(-1) as HTMLElement;
        expect(link.classList.contains("is-current")).toBe(true);
        expect(link.getAttribute("aria-current")).toBe("page");
        expect(link.textContent).toBe("A");
    });

    it("does not wear the ring elsewhere on the phone", async () => {
        media.desktop = false;
        await renderApp("/");
        const link = screen.getByRole("link", { name: strings.settings });
        expect(link.classList.contains("is-current")).toBe(false);
    });
});

describe("Account menu theme", () => {
    it("shows the chosen theme and chooses another through Kotlin once, updating its icon and value", async () => {
        const fake = await openMenu();
        const value = () => menu().querySelector(".bd-menu__theme-value")?.textContent;
        expect(value()).toBe(strings.themeDark);
        expect(menu().querySelector(".bd-menu__theme > svg")).toBeTruthy();

        const group = within(menu()).getByRole("radiogroup", { name: strings.theme });
        await userEvent.click(within(group).getByRole("radio", { name: strings.themeLight }));

        expect(fake.choose).toHaveBeenCalledTimes(1);
        expect(value()).toBe(strings.themeLight);
        expect(within(group).getByRole("radio", { name: strings.themeLight })).toHaveProperty("checked", true);
    });

    it("hides the value from screen readers", async () => {
        await openMenu();
        expect(menu().querySelector(".bd-menu__theme-value")?.getAttribute("aria-hidden")).toBe("true");
    });
});

describe("Account menu keyboard", () => {
    it("goes to the first and last stop from the button with the arrows", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        signIn(fake);
        await userEvent.click(accountButton());
        accountButton().focus();

        await userEvent.keyboard("{ArrowDown}");
        expect(document.activeElement?.textContent).toContain(strings.yourProfile);

        accountButton().focus();
        await userEvent.keyboard("{ArrowUp}");
        expect(document.activeElement?.textContent).toContain(strings.signOut);
    });

    it("moves between stops with the arrows and wraps around", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        signIn(fake);
        await userEvent.click(accountButton());
        within(menu()).getByRole("link", { name: strings.yourProfile }).focus();

        await userEvent.keyboard("{ArrowDown}");
        expect(document.activeElement?.textContent).toContain(strings.settings);
        await userEvent.keyboard("{ArrowUp}{ArrowUp}");
        expect(document.activeElement?.textContent).toContain(strings.signOut);
        await userEvent.keyboard("{ArrowDown}");
        expect(document.activeElement?.textContent).toContain(strings.yourProfile);
    });

    it("treats the theme group as one stop that the arrows pass through without choosing", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        signIn(fake);
        await userEvent.click(accountButton());
        const checked = within(menu()).getByRole("radio", { name: strings.themeDark });
        checked.focus();

        await userEvent.keyboard("{ArrowDown}");
        expect(document.activeElement?.textContent).toContain(strings.whatsNew);
        expect(fake.choose).not.toHaveBeenCalled();

        await userEvent.keyboard("{ArrowUp}");
        expect(document.activeElement).toBe(checked);
        await userEvent.keyboard("{ArrowUp}");
        expect(document.activeElement?.textContent).toContain(strings.settings);
        expect(fake.choose).not.toHaveBeenCalled();
    });

    it("still chooses a theme with Left and Right", async () => {
        const fake = await openMenu();
        within(menu()).getByRole("radio", { name: strings.themeDark }).focus();

        await userEvent.keyboard("{ArrowLeft}");

        expect(fake.choose).toHaveBeenCalledTimes(1);
        expect(within(menu()).getByRole("radio", { name: strings.themeSystem })).toHaveProperty("checked", true);
    });

    it("tabs through the theme group as one stop", async () => {
        await openMenu();
        within(menu()).getByRole("link", { name: strings.settings }).focus();
        await userEvent.tab();
        expect((document.activeElement as HTMLInputElement).type).toBe("radio");
        expect((document.activeElement as HTMLInputElement).value).toBe("dark");
        await userEvent.tab();
        expect(document.activeElement?.textContent).toContain(strings.whatsNew);
    });

    it("closes on Escape and gives focus back to the button", async () => {
        await openMenu();
        await userEvent.tab();
        await userEvent.keyboard("{Escape}");
        expect(isOpen()).toBe(false);
        expect(document.activeElement).toBe(accountButton());
    });

    it("traps nothing: tabbing past its last item closes it", async () => {
        await openMenu();
        for (let step = 0; step < 12 && isOpen(); step++) await userEvent.tab();
        expect(isOpen()).toBe(false);
    });
});

describe("Account menu dismissal", () => {
    it("closes on a press outside and when a page opens", async () => {
        await renderApp("/");
        await userEvent.click(accountButton());
        await userEvent.click(screen.getByRole("main"));
        expect(isOpen()).toBe(false);

        await userEvent.click(accountButton());
        await userEvent.click(screen.getByRole("link", { name: strings.settings }));
        expect(window.location.pathname).toBe("/settings");
        expect(isOpen()).toBe(false);
    });

    it("closes when What's new opens the changelog and when an external row is pressed", async () => {
        await openMenu();
        await userEvent.click(within(menu()).getByRole("link", { name: new RegExp(strings.whatsNew) }));
        expect(window.location.pathname).toBe("/changelog");
        expect(isOpen()).toBe(false);
        // The changelog's code loads lazily, so the menu opens again over the page once it is there.
        await screen.findByRole("heading", { level: 1, name: strings.changelog }, { timeout: PAGE_LOAD_TIMEOUT_MS });

        await userEvent.click(accountButton());
        await userEvent.click(within(menu()).getByRole("link", { name: new RegExp(strings.contactSupport) }));
        expect(isOpen()).toBe(false);
    });

    it("closes when the session changes under it, and keeps the focus it had", async () => {
        const fake = await openMenu();
        within(menu()).getByRole("link", { name: strings.settings }).focus();

        signIn(fake);

        expect(isOpen()).toBe(false);
        expect(document.activeElement).toBe(accountButton());
    });
});

describe("Sign out from the menu", () => {
    it("signs out through Kotlin once, closes the menu, and focuses the button", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        signIn(fake);
        await userEvent.click(accountButton());

        await userEvent.dblClick(within(menu()).getByRole("button", { name: strings.signOut }));

        expect(fake.signOut).toHaveBeenCalledTimes(1);
        expect(isOpen()).toBe(false);
        expect(document.activeElement).toBe(accountButton());
    });

    it("shows Sign out as disabled and ignores it while a sign-out runs", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        signIn(fake, { signingOut: true });
        await userEvent.click(accountButton());

        const row = within(menu()).getByRole("button", { name: strings.signOut });
        expect(row.getAttribute("aria-disabled")).toBe("true");
        await userEvent.click(row);
        expect(fake.signOut).not.toHaveBeenCalled();
        expect(isOpen()).toBe(true);
    });

    it("says Signed out once when the sign-out ends, and stays on the page", async () => {
        const fake = fakeApp();
        await renderApp("/discover", fake);
        signIn(fake);
        await userEvent.click(accountButton());
        await userEvent.click(within(menu()).getByRole("button", { name: strings.signOut }));
        expect(screen.queryByText(strings.signedOut)).toBeNull();

        signIn(fake, { signingOut: true });
        expect(screen.queryByText(strings.signedOut)).toBeNull();
        act(() => fake.session.set(sessionView()));

        expect(screen.getAllByText(strings.signedOut)).toHaveLength(1);
        expect(window.location.pathname).toBe("/discover");
        expect(screen.getByRole("heading", { level: 1, name: strings.pages.Discover })).toBeTruthy();

        // Closing it and drawing again does not bring it back.
        await userEvent.click(screen.getByRole("button", { name: strings.dismiss }));
        act(() => fake.session.set(sessionView()));
        await userEvent.click(accountButton());
        expect(screen.queryByText(strings.signedOut)).toBeNull();
    });

    it("shows a guest the moment Sign out is pressed, without waiting for the backend, and says Signed out", async () => {
        const fake = fakeApp();
        // As Kotlin signs out now: the session ends here at once, and the backend is told in the background.
        fake.signOut.mockImplementation(() => {
            fake.session.set(sessionView({ signingOut: true }));
            setTimeout(() => act(() => fake.session.set(sessionView())), 0);
        });
        await renderApp("/discover", fake);
        signIn(fake);
        await userEvent.click(accountButton());

        await userEvent.click(within(menu()).getByRole("button", { name: strings.signOut }));

        expect(await screen.findAllByText(strings.signedOut)).toHaveLength(1);
        await userEvent.click(accountButton());
        expect(within(menu()).getByRole("link", { name: strings.signIn })).toBeTruthy();
        expect(within(menu()).queryByRole("button", { name: strings.signOut })).toBeNull();
        expect(fake.signOut).toHaveBeenCalledTimes(1);
    });

    it("says nothing on a page that starts as a guest, and nothing for a sign-in", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        expect(screen.queryByText(strings.signedOut)).toBeNull();
        signIn(fake);
        expect(screen.queryByText(strings.signedOut)).toBeNull();
    });
});
