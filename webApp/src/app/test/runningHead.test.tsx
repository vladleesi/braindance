// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, screen, within } from "@testing-library/react";
import { LoadStatus } from "braindance";
import { describe, expect, it } from "vitest";
import { ThemeKind } from "../bridge/preferences";
import { strings } from "../strings";
import { eventCard, eventsView, fakeApp } from "../testing/fakes";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

/** The page's running head, which is the first row of its content. */
const head = () => document.querySelector("main .bd-running-head") as HTMLElement;

describe("The running head", () => {
    it("is the strap line of a main page, a short kicker with a rule, and no navigation", async () => {
        await renderApp("/news");
        expect(head().querySelector(".bd-running-head__strap")?.textContent).toBe(strings.news.kicker);
        expect(head().querySelector(".bd-running-head__rule")?.getAttribute("aria-hidden")).toBe("true");
        expect(head().querySelector("nav")).toBeNull();
        // It never repeats the title, and it is the first thing on the page.
        expect(strings.news.kicker).not.toBe(strings.pages.News);
        expect(head().closest(".bd-title-block")?.firstElementChild).toBe(head());
    });

    it("is the way back on a deeper page: the page above as a link, and the page itself as hidden text", async () => {
        await renderApp("/popular");
        const trail = within(head()).getByRole("navigation", { name: strings.breadcrumb });
        const home = within(trail).getByRole("link", { name: strings.navigation.home });
        expect(home.getAttribute("href")).toBe("/");
        expect(home.classList.contains("bd-running-head__link")).toBe(true);
        const current = trail.querySelector('[aria-current="page"]') as HTMLElement;
        expect(current.textContent).toBe(strings.lists.Popular);
        expect(current.classList.contains("bd-visually-hidden")).toBe(true);
        expect(within(trail).getAllByRole("link")).toHaveLength(1);
        // The h1 follows the running head.
        const heading = screen.getByRole("heading", { level: 1, name: strings.lists.Popular });
        expect(head().compareDocumentPosition(heading) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    });

    it("leads back to Discover from Popular of all time", async () => {
        await renderApp("/all-time");
        expect(within(head()).getByRole("link").getAttribute("href")).toBe("/discover");
    });

    it("leads back to Home from Gaming events", async () => {
        const fake = fakeApp();
        await renderApp("/events", fake);
        act(() => fake.eventLists[0]?.state.set(eventsView(LoadStatus.Ready, [eventCard(1)])));
        expect(within(head()).getByRole("link", { name: strings.navigation.home }).getAttribute("href")).toBe("/");
    });

    it("is drawn by the phone layout as the first thing under the Back bar, with the way back", async () => {
        media.desktop = false;
        await renderApp("/popular");
        const bar = document.querySelector("main .bd-page-bar") as HTMLElement;
        const phoneHead = document.querySelector("main .bd-phone-head") as HTMLElement;
        expect(bar.nextElementSibling).toBe(phoneHead);
        expect(phoneHead.firstElementChild).toBe(head());
        expect(within(head()).getByRole("link", { name: strings.navigation.home }).getAttribute("href")).toBe("/");
        // The bar's Back is the other way out, and only the running head is a "Breadcrumb".
        expect(screen.getByRole("link", { name: strings.back })).toBeTruthy();
        expect(screen.getAllByRole("navigation", { name: strings.breadcrumb })).toHaveLength(1);
    });
});

describe("BD", () => {
    const mascot = () => document.querySelector("img.bd-mascot") as HTMLImageElement | null;

    it("stands on the page-not-found page as a decorative picture, in the file of the theme's shadow", async () => {
        const fake = fakeApp();
        await renderApp("/nope", fake);
        const dark = mascot();
        expect(dark?.getAttribute("alt")).toBe("");
        expect(dark?.getAttribute("src")).toContain("error-dark");
        expect([dark?.width, dark?.height]).toEqual([160, 160]);
        expect(within(screen.getByRole("main")).queryByRole("img")).toBeNull();
        act(() => fake.theme.set({ mode: ThemeKind.Light, lightOverride: true } as never));
        expect(mascot()?.getAttribute("src")).toContain("error-light");
    });

    it("stands on Home twice, in the development note at the top and on the last scene's card at the end, still", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        const standing = () => [...document.querySelectorAll<HTMLImageElement>("img.bd-mascot")];
        expect(standing().map((picture) => picture.closest("aside, section")?.tagName)).toEqual(["ASIDE", "SECTION"]);
        expect(standing().every((picture) => picture.getAttribute("src")?.includes("still-dark"))).toBe(true);
        act(() => fake.theme.set({ mode: ThemeKind.Light, lightOverride: true } as never));
        expect(standing().every((picture) => picture.getAttribute("src")?.includes("still-light"))).toBe(true);
        // Closing the note leaves the last scene's BD, the page's only one.
        act(() => fake.preferences.developmentNote.hide("android-alpha"));
        expect(standing().map((picture) => picture.closest("aside, section")?.tagName)).toEqual(["SECTION"]);
    });
});
