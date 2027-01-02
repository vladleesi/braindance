// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The main tabs share one head, so the words in it stay in place when the player goes from tab to tab.
import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { strings } from "../strings";
import { fakeApp } from "../testing/fakes";
import { type fakeLibrary, LibraryAccountKind, libraryView } from "../testing/libraryFakes";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

const TABS: [string, string][] = [
    ["/discover", strings.pages.Discover],
    ["/releases", strings.pages.Releases],
    ["/news", strings.pages.News],
    ["/library", strings.pages.Library],
];

beforeEach(() => media.reset());
afterEach(() => media.reset());

/** Every tab for a guest, whose Library has no side column to hold its title. */
function guestApp() {
    const fake = fakeApp();
    const open = fake.app.openLibrary;
    fake.app.openLibrary = ((section) => {
        const screen = open(section) as unknown as ReturnType<typeof fakeLibrary>;
        screen.state.set(libraryView({ account: LibraryAccountKind.SignedOut, overview: null, results: null }));
        return screen as never;
    }) as typeof fake.app.openLibrary;
    return fake;
}

/** The way from the head to the title, as class names: what decides where the title stands. */
function titlePath(head: Element): string[] {
    const path: string[] = [];
    let element = document.querySelector("main h1");
    while (element && element !== head) {
        path.unshift(element.className);
        element = element.parentElement;
    }
    return path;
}

describe("The head of a main tab", () => {
    it.each(TABS)("is the same block on a phone, with the kicker, the title and Settings: %s", async (path, title) => {
        media.desktop = false;
        await renderApp(path);
        const head = document.querySelector("main .bd-tab-head") as HTMLElement;
        expect(head.children).toHaveLength(2);
        expect(head.children[0]?.className).toBe("bd-running-head");
        expect(head.children[1]?.className).toBe("bd-page-bar bd-page-bar--tab");
        expect(titlePath(head)).toEqual([
            "bd-page-bar bd-page-bar--tab",
            "bd-tab-head__main",
            expect.stringContaining("bd-page-bar__title--large"),
        ]);
        expect(document.querySelector("main h1")?.textContent).toBe(title);
        expect(head.querySelector(".bd-page-bar > .bd-avatar")?.getAttribute("aria-label")).toBe(strings.settings);
    });

    it.each(TABS)("is the same block from 600px, for a guest in Library too: %s", async (path, title) => {
        media.desktop = true;
        await renderApp(path, guestApp());
        const head = document.querySelector("main .bd-title-block") as HTMLElement;
        expect(head.children[0]?.className).toBe("bd-running-head");
        expect(titlePath(head).slice(1)).toEqual(["bd-tab-head__main", expect.stringContaining("bd-title")]);
        expect(titlePath(head)[0]).toMatch(/^bd-title-row\b/);
        expect(document.querySelector("main h1")?.textContent).toBe(title);
    });
});
