// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, fireEvent, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { LoadStatus, type PageRef } from "braindance";
import { describe, expect, it } from "vitest";
import { ThemeKind } from "../bridge/preferences";
import { settingsStrings } from "../components/settings/settingsStrings";
import { type PageName, pageFrame, type Tab } from "../router/pages";
import { strings } from "../strings";
import { fakeApp, homeView } from "../testing/fakes";
import { media } from "../testing/media";
import { findPage, nextPopState, renderApp } from "../testing/render";

/** A tab of the header's main navigation; the footer links to the same pages. */
function tab(name: string): HTMLElement {
    return within(screen.getByRole("navigation", { name: strings.mainNavigation })).getByRole("link", { name });
}

describe("Links", () => {
    it("are real links to the Kotlin paths, with the base path", async () => {
        await renderApp("/sub/", fakeApp(), "/sub/");
        const nav = screen.getByRole("navigation", { name: strings.mainNavigation });
        const discover = within(nav).getByRole("link", { name: strings.navigation.discover });
        expect(discover.getAttribute("href")).toBe("/sub/discover");
        expect(screen.getByRole("link", { name: strings.homeLink }).getAttribute("href")).toBe("/sub/");
    });

    it("open the page in place on a plain click", async () => {
        const { router } = await renderApp("/");
        const length = window.history.length;
        await userEvent.click(tab(strings.navigation.discover));

        expect(window.location.pathname).toBe("/discover");
        expect(window.history.length).toBe(length + 1);
        expect(router.getLocation().page?.kind.name).toBe("Discover");
        expect(await findPage(strings.pages.Discover)).toBeTruthy();
    });

    it("leave clicks with a modifier or another button to the browser", async () => {
        await renderApp("/");
        const link = tab(strings.navigation.news);
        for (const modifier of [
            { ctrlKey: true },
            { metaKey: true },
            { shiftKey: true },
            { altKey: true },
            { button: 1 },
        ]) {
            const notCancelled = fireEvent.click(link, modifier);
            expect(notCancelled).toBe(true);
        }
        expect(window.location.pathname).toBe("/");
    });
});

describe("Footer", () => {
    it("links to Popular of all time among the lists", async () => {
        await renderApp("/");
        const more = within(screen.getByRole("navigation", { name: strings.footerMore }));
        expect(more.getByRole("link", { name: strings.popularAllTime }).getAttribute("href")).toBe("/all-time");
    });
});

describe("Titles", () => {
    it("keep Home's served title", async () => {
        await renderApp("/");
        await waitFor(() => expect(document.title).toBe(strings.homeDocumentTitle));
    });

    it("name each page once known, and show Braindance before that", async () => {
        await renderApp("/");
        await userEvent.click(tab(strings.navigation.library));
        await findPage(strings.pages.Library);
        await waitFor(() => expect(document.title).toBe(`${strings.pages.Library} | Braindance`));
    });

    it("go back to the page's own title after Back", async () => {
        await renderApp("/");
        await userEvent.click(tab(strings.navigation.news));
        await findPage(strings.pages.News);
        const popped = nextPopState();
        window.history.back();
        await popped;
        await waitFor(() => expect(document.title).toBe(strings.homeDocumentTitle));
    });
});

describe("Focus", () => {
    it("starts with the skip link, which leads to main", async () => {
        await renderApp("/");
        await userEvent.tab();
        const skip = screen.getByRole("link", { name: strings.skipToContent });
        expect(document.activeElement).toBe(skip);
        expect(skip.getAttribute("href")).toBe("#main");
        expect(document.getElementById("main")?.getAttribute("tabindex")).toBe("-1");
    });

    it("leaves focus alone on the first page and moves it to the new page's heading after a navigation", async () => {
        await renderApp("/");
        expect(document.activeElement).toBe(document.body);

        await userEvent.click(tab(strings.navigation.releases));
        const heading = await findPage(strings.pages.Releases);
        await waitFor(() => expect(document.activeElement).toBe(heading));
    });

    // The alpha tag sits right after the logo, as the WebHeader board has it (owner 2026-12-21).
    it("follows reading order: skip link, logo, alpha tag, tabs, search, notifications, account", async () => {
        await renderApp("/");
        const order: string[] = [];
        for (let step = 0; step < 11; step++) {
            await userEvent.tab();
            const element = document.activeElement as HTMLElement;
            order.push(element.getAttribute("aria-label") ?? element.textContent ?? "");
        }
        expect(order).toEqual([
            strings.skipToContent,
            strings.homeLink,
            `${strings.alpha}${strings.alphaLabel}`,
            strings.navigation.home,
            strings.navigation.discover,
            strings.navigation.releases,
            strings.navigation.news,
            strings.navigation.library,
            strings.searchPlaceholder,
            strings.notifications,
            strings.account,
        ]);
    });
});

describe("Alpha tag", () => {
    /**
     * Owner 2026-12-21 ("DO ALL ONLY BY DESIGN"): the WebHeader and WebDevStatus boards put one outlined tag by the
     * desktop logo that opens the roadmap. The phone header has no room for it. Since the WebRoadmap board (owner
     * 2026-12-21), the roadmap is a page of the app, so the tag opens it in place.
     */
    it("sits right after the desktop logo and opens the app's roadmap page", async () => {
        media.desktop = true;
        await renderApp("/");
        const banner = screen.getByRole("banner");
        const home = within(banner).getByRole("link", { name: strings.homeLink });
        const tag = within(banner).getByRole("link", { name: new RegExp(`^${strings.alphaLabel}`) });
        expect(home.nextElementSibling).toBe(tag);
        expect(tag.getAttribute("href")).toBe("/roadmap");
        expect(tag.getAttribute("target")).toBeNull();
        expect(tag.getAttribute("title")).toBe(strings.alphaTitle);
        expect(tag.querySelector(".bd-tag--outline")?.textContent).toBe(strings.alpha);
    });

    it("is not in the phone header", async () => {
        media.desktop = false;
        await renderApp("/");
        expect(within(screen.getByRole("banner")).queryByText(strings.alpha)).toBeNull();
    });
});

describe("Semantics", () => {
    it("has the landmarks and one h1", async () => {
        await renderApp("/");
        expect(screen.getByRole("banner")).toBeTruthy();
        expect(screen.getByRole("navigation", { name: strings.mainNavigation })).toBeTruthy();
        expect(screen.getByRole("main").id).toBe("main");
        expect(screen.getByRole("contentinfo")).toBeTruthy();
        expect(screen.getAllByRole("heading", { level: 1 })).toHaveLength(1);
    });

    it("marks the current tab and keeps the stripes for it", async () => {
        await renderApp("/discover");
        const current = tab(strings.navigation.discover);
        expect(current.getAttribute("aria-current")).toBe("page");
        expect(tab(strings.navigation.home).getAttribute("aria-current")).toBeNull();
    });

    it("keeps Discover the parent tab of Popular of all time, without a second current page", async () => {
        media.desktop = false;
        await renderApp("/all-time");
        const bar = within(screen.getByRole("navigation", { name: strings.mainNavigation }));
        expect(bar.getByRole("link", { name: strings.navigation.discover }).getAttribute("aria-current")).toBe("true");
        expect(bar.getByRole("link", { name: strings.navigation.home }).getAttribute("aria-current")).toBeNull();

        // Desktop: the trail's last item is the one current page, so no header link says "page" as well.
        act(() => media.set({ desktop: true }));
        const header = within(screen.getByRole("navigation", { name: strings.mainNavigation }));
        for (const link of header.getAllByRole("link")) expect(link.getAttribute("aria-current")).not.toBe("page");
        const trail = within(screen.getByRole("navigation", { name: strings.breadcrumb }));
        expect(trail.getByText(strings.lists.AllTime).getAttribute("aria-current")).toBe("page");
    });

    it("gives phones the bottom bar, and the sign-in page the minimal header", async () => {
        media.desktop = false;
        await renderApp("/popular");
        const bar = screen.getByRole("navigation", { name: strings.mainNavigation });
        expect(within(bar).getByRole("link", { name: strings.navigation.home }).getAttribute("aria-current")).toBe(
            "true",
        );
        expect(screen.queryByRole("contentinfo")).toBeNull();

        act(() => media.set({ desktop: true }));
        await userEvent.click(screen.getByRole("button", { name: strings.account }));
        await userEvent.click(screen.getByRole("link", { name: strings.signIn }));
        await findPage(strings.pages.SignIn);
        expect(screen.queryByRole("navigation", { name: strings.mainNavigation })).toBeNull();
        expect(screen.getByRole("link", { name: strings.close }).getAttribute("href")).toBe("/popular");
    });

    // Search is a tab of the bar, so a page without the bar was a dead end for someone who wanted another game.
    it("shows phones the bottom bar on every page but sign-in and Links, and marks a tab on main pages", () => {
        const marked: Record<PageName, Tab | null | "no bar"> = {
            Home: "home",
            Discover: "discover",
            Popular: "home",
            Anticipated: "home",
            Giveaways: "home",
            AllTime: "discover",
            Events: "home",
            Event: null,
            Game: null,
            Giveaway: null,
            Releases: "releases",
            News: "news",
            Library: "library",
            LibraryList: "library",
            LibraryImport: "library",
            Settings: null,
            User: null,
            SignIn: "no bar",
            About: null,
            Changelog: null,
            Roadmap: null,
            Links: "no bar",
            NotFound: null,
        };
        for (const [name, tab] of Object.entries(marked)) {
            const frame = pageFrame(name === "NotFound" ? null : ({ kind: { name } } as PageRef));
            expect(frame.bottomNav ? frame.mobileTab : "no bar", name).toBe(tab);
        }
    });
});

describe("Kotlin state through the bridge", () => {
    it("renders Home's holder state as it changes, and opens one holder per entry", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        expect(fake.homes).toHaveLength(1);
        const home = fake.homes[0];
        if (!home) throw new Error("no Home holder");
        act(() => home.state.set(homeView(LoadStatus.Ready)));
        await waitFor(() => expect(document.querySelectorAll('[data-shelf-status="Ready"]')).toHaveLength(5));
        expect(fake.homes).toHaveLength(1);
    });

    it("tells Home when the page is hidden and shown again", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        const home = fake.homes[0];
        Object.defineProperty(document, "hidden", { configurable: true, value: true });
        document.dispatchEvent(new Event("visibilitychange"));
        Object.defineProperty(document, "hidden", { configurable: true, value: false });
        document.dispatchEvent(new Event("visibilitychange"));
        expect(home?.pageHidden).toHaveBeenCalledTimes(1);
        expect(home?.pageShown).toHaveBeenCalledTimes(1);
    });
});

describe("Theme", () => {
    it("applies the chosen theme and the system's for System", async () => {
        const meta = document.createElement("meta");
        meta.name = "theme-color";
        document.head.append(meta);
        const fake = fakeApp();
        await renderApp("/settings/appearance", fake);
        expect(document.documentElement.dataset.theme).toBe("dark");
        expect(meta.content).toBe("#070A10");

        const themes = screen.getByRole("radiogroup", { name: settingsStrings.appearance });
        await userEvent.click(within(themes).getByRole("radio", { name: strings.themeLight }));
        expect(fake.choose).toHaveBeenCalledWith(ThemeKind.Light);
        await waitFor(() => expect(document.documentElement.dataset.theme).toBe("light"));
        expect(meta.content).toBe("#FFFFFF");

        await userEvent.click(within(themes).getByRole("radio", { name: strings.themeSystem }));
        expect(document.documentElement.dataset.theme).toBe("dark");
        act(() => media.set({ systemDark: false }));
        expect(document.documentElement.dataset.theme).toBe("light");
        meta.remove();
    });

    it("moves the selection with the arrow keys", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        await userEvent.click(screen.getByRole("button", { name: strings.account }));
        const group = within(document.querySelector(".bd-menu") as HTMLElement).getByRole("radiogroup");
        const dark = within(group).getByRole("radio", { name: strings.themeDark });
        expect((dark as HTMLInputElement).checked).toBe(true);

        dark.focus();
        await userEvent.keyboard("{ArrowLeft}");
        expect(fake.choose).toHaveBeenLastCalledWith(ThemeKind.System);
        expect((within(group).getByRole("radio", { name: strings.themeSystem }) as HTMLInputElement).checked).toBe(
            true,
        );
    });
});
