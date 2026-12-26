// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, screen, within } from "@testing-library/react";
import { LibrarySection } from "braindance";
import { afterEach, describe, expect, it, vi } from "vitest";
import { libraryStrings } from "../components/library/libraryStrings";
import { strings } from "../strings";
import { getCount } from "../testing/counts";
import { type FakeApp, fakeApp } from "../testing/fakes";
import {
    type fakeLibrary,
    LIST_ID,
    LibraryAccountKind,
    libraryCard,
    libraryListView,
    libraryResults,
    libraryView,
    overviewView,
} from "../testing/libraryFakes";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

const words = libraryStrings;
const head = () => document.querySelector("main .bd-running-head") as HTMLElement;
const kicker = () => head().querySelector(".bd-running-head__strap")?.textContent;
const headings = () => screen.getAllByRole("heading", { level: 1 });

/** An app whose library screen starts as [view]. */
function appWith(view: ReturnType<typeof libraryView>): FakeApp {
    const fake = fakeApp();
    const open = fake.app.openLibrary;
    fake.app.openLibrary = ((requested: LibrarySection) => {
        const screen = open(requested) as unknown as ReturnType<typeof fakeLibrary>;
        screen.state.set(view);
        return screen as never;
    }) as typeof fake.app.openLibrary;
    return fake;
}

function listApp(view: ReturnType<typeof libraryListView>): FakeApp {
    const fake = fakeApp();
    const open = fake.app.openLibraryList;
    fake.app.openLibraryList = ((id: string) => {
        const screen = open(id) as unknown as { state: { set: (next: unknown) => void } };
        screen.state.set(view);
        return screen as never;
    }) as typeof fake.app.openLibraryList;
    return fake;
}

const guest = libraryView({ account: LibraryAccountKind.SignedOut, overview: null, results: null });
const unknown = libraryView({ account: LibraryAccountKind.Unknown, overview: null, results: null });

describe("The library's running head", () => {
    it.each([
        ["the collection", "/library", libraryView()],
        ["a status", "/library/playing", libraryView({}, LibrarySection.Playing)],
        ["the wishlist", "/library/wishlist", libraryView({}, LibrarySection.Wishlist)],
        ["the lists", "/library/lists", libraryView({}, LibrarySection.Lists)],
        ["a guest", "/library", guest],
        ["an account not yet known", "/library", unknown],
    ])("opens %s with the kicker, one h1 and no way back, on a computer", async (_, path, view) => {
        media.desktop = true;
        await renderApp(path, appWith(view));
        expect(kicker()).toBe(words.kicker);
        expect(head().querySelector("nav")).toBeNull();
        expect(screen.queryByRole("navigation", { name: strings.breadcrumb })).toBeNull();
        expect(headings()).toHaveLength(1);
        // It is the first thing on the page, and the kicker never repeats the title.
        expect(head().parentElement?.firstElementChild).toBe(head());
        expect(words.kicker).not.toBe(words.title);
    });

    it("opens a list with the same kicker and no way back on a computer, and Library stays plain text", async () => {
        media.desktop = true;
        await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView()));
        expect(kicker()).toBe(words.kicker);
        expect(screen.queryByRole("navigation", { name: strings.breadcrumb })).toBeNull();
        expect(headings().map((heading) => heading.textContent)).toEqual(["Co-op nights"]);
        const side = document.querySelector(".bd-lib-side") as HTMLElement;
        expect(side.firstElementChild?.tagName).toBe("P");
        expect(side.firstElementChild?.textContent).toBe(words.title);
    });

    it.each([
        ["the collection", "/library", libraryView()],
        ["the lists", "/library/lists", libraryView({}, LibrarySection.Lists)],
        ["a guest", "/library", guest],
    ])("puts the kicker above the top bar of %s on a phone", async (_, path, view) => {
        media.desktop = false;
        await renderApp(path, appWith(view));
        const bar = document.querySelector(".bd-page-bar") as HTMLElement;
        expect(kicker()).toBe(words.kicker);
        expect(head().compareDocumentPosition(bar) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
        expect(headings().map((heading) => heading.textContent)).toEqual([words.title]);
    });

    it("leads from a list on a phone to the lists, under its Back bar, with the list as the only h1", async () => {
        media.desktop = false;
        await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView()));
        const bar = document.querySelector(".bd-page-bar") as HTMLElement;
        const trail = screen.getByRole("navigation", { name: strings.breadcrumb });
        expect(bar.compareDocumentPosition(trail) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
        expect(within(trail).getByRole("link", { name: words.title }).getAttribute("href")).toBe("/library/lists");
        expect(screen.getAllByRole("navigation", { name: strings.breadcrumb })).toHaveLength(1);
        expect(headings().map((heading) => heading.textContent)).toEqual(["Co-op nights"]);
        // The label and the description follow the way back, and a list has no tabs.
        const about = trail.closest(".bd-lib-list-about") as HTMLElement;
        expect(within(about).getByText(words.listPrivate)).toBeTruthy();
        expect(within(about).getByText("Games for Friday")).toBeTruthy();
        expect(screen.queryByRole("navigation", { name: words.sectionsNav })).toBeNull();
    });

    it("gives a list's Share the title row's size on a computer, and a written name two lines on a phone", async () => {
        media.desktop = true;
        const view = await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView()));
        expect(screen.getByRole("button", { name: /^Share/ }).closest(".bd-share")?.className).toContain(
            "bd-share--title",
        );
        view.unmount();
        media.desktop = false;
        await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView()));
        expect(headings()[0]?.className).toContain("bd-page-bar__title--name");
    });

    it("gives a phone's list that is not found or not signed in no label, and no way back for a guest", async () => {
        media.desktop = false;
        const view = await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView({ header: null, notFound: true })));
        const about = document.querySelector(".bd-lib-list-about") as HTMLElement;
        expect(within(about).queryByText(words.listPrivate)).toBeNull();
        expect(within(about).queryByText(words.listPublic)).toBeNull();
        view.unmount();
        await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView({ account: LibraryAccountKind.SignedOut })));
        expect(screen.queryByRole("navigation", { name: strings.breadcrumb })).toBeNull();
    });
});

describe("The side column's way to the profile", () => {
    const profileLink = () => screen.queryByRole("link", { name: words.viewYourProfile });

    it("opens the player's own page once Kotlin knows the username, and Settings until then", async () => {
        media.desktop = true;
        const fake = appWith(libraryView());
        await renderApp("/library", fake);
        expect(profileLink()?.getAttribute("href")).toBe("/settings/profile");
        expect(profileLink()?.closest(".bd-lib-side")).toBeTruthy();
        act(() => fake.ownProfile.set("/u/yellow_comet"));
        expect(profileLink()?.getAttribute("href")).toBe("/u/yellow_comet");
    });

    it("asks Kotlin for the username once as the column appears, never for a guest or an unknown account", async () => {
        media.desktop = true;
        const signedIn = appWith(libraryView());
        const view = await renderApp("/library", signedIn);
        expect(signedIn.ownProfileRefresh).toHaveBeenCalledTimes(1);
        view.unmount();
        for (const other of [guest, unknown]) {
            const fake = appWith(other);
            const rendered = await renderApp("/library", fake);
            expect(profileLink()).toBeNull();
            expect(fake.ownProfileRefresh).not.toHaveBeenCalled();
            rendered.unmount();
        }
    });

    it("is not on a phone, which has no column", async () => {
        media.desktop = false;
        await renderApp("/library", appWith(libraryView()));
        expect(profileLink()).toBeNull();
    });

    it("is on a list's page too, where the column stays", async () => {
        media.desktop = true;
        await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView()));
        expect(profileLink()).toBeTruthy();
    });
});

describe("The side column's place on the page", () => {
    afterEach(() => {
        vi.restoreAllMocks();
        Object.defineProperty(window, "innerHeight", { value: 768, configurable: true });
    });

    /** Gives the column the height [column] and the window [windowHeight], as jsdom has no layout. */
    function layout(column: number, windowHeight: number) {
        Object.defineProperty(window, "innerHeight", { value: windowHeight, configurable: true });
        vi.spyOn(HTMLElement.prototype, "offsetHeight", "get").mockImplementation(function (this: HTMLElement) {
            return this.classList.contains("bd-lib-side") ? column : 0;
        });
        document.documentElement.style.setProperty("--bd-sticky-top", "73px");
    }
    const side = () => document.querySelector(".bd-lib-side") as HTMLElement;
    const railTop = () => side().style.getPropertyValue("--bd-rail-top");
    const railPosition = () => side().style.getPropertyValue("--bd-rail-position");

    it("sticks under the header when the whole column fits the window", async () => {
        layout(700, 900);
        await renderApp("/library", appWith(libraryView()));
        // The header's 73px and the 24px gap.
        expect(railTop()).toBe("97px");
        expect(railPosition()).toBe("sticky");
    });

    it("sticks only while the whole column fits the window, so Tab never lands on a link that is off screen", async () => {
        layout(1800, 768);
        await renderApp("/library", appWith(libraryView()));
        // A column taller than the window goes with the page, however far it has scrolled.
        expect(railPosition()).toBe("static");
        // The column fits once 97px above and 24px below leave room for it: 700 + 97 + 24 = 821.
        layout(700, 820);
        act(() => window.dispatchEvent(new Event("resize")));
        expect(railPosition()).toBe("static");
        layout(700, 821);
        act(() => window.dispatchEvent(new Event("resize")));
        expect(railPosition()).toBe("sticky");
        // And it lets go again when the window shrinks.
        layout(700, 700);
        act(() => window.dispatchEvent(new Event("resize")));
        expect(railPosition()).toBe("static");
    });

    it("decides again when its lists arrive or one is added, as its height changes, without a resize", async () => {
        const observers: Array<() => void> = [];
        vi.stubGlobal(
            "ResizeObserver",
            class {
                private readonly callback: () => void;
                constructor(callback: () => void) {
                    this.callback = callback;
                }
                observe() {
                    observers.push(this.callback);
                }
                disconnect() {}
            },
        );
        layout(500, 768);
        await renderApp("/library", appWith(libraryView({ overview: null })));
        expect(railPosition()).toBe("sticky");
        // Thirty lists make the column 1,800px tall, which the browser reports to the column's observer.
        layout(1800, 768);
        await act(async () => {
            for (const notify of observers) notify();
        });
        expect(railPosition()).toBe("static");
        // One removed, and it fits the window again.
        layout(600, 768);
        await act(async () => {
            for (const notify of observers) notify();
        });
        expect(railPosition()).toBe("sticky");
    });

    it("holds every one of thirty lists as a link, each with its name whole as a title and its count", async () => {
        media.desktop = true;
        const lists = Array.from({ length: 30 }, (_, index) => ({
            id: `id-${index}`,
            name: `List number ${index + 1}`,
            path: `/lists/id-${index}`,
            count: index,
            countText: String(index),
            covers: [],
        }));
        await renderApp("/library", appWith(libraryView({ overview: overviewView({ lists }) })));
        const nav = screen.getByRole("navigation", { name: words.sectionsNav });
        const links = within(nav)
            .getAllByRole("link")
            .filter((link) => link.getAttribute("href")?.startsWith("/lists/"));
        expect(links).toHaveLength(30);
        expect(links[29]?.getAttribute("title")).toBe("List number 30");
        expect(links[29]?.textContent).toBe("List number 30 29");
        // The statuses are never cut, so they carry no title of their own.
        expect(within(nav).getByRole("link", { name: "Playing 3" }).hasAttribute("title")).toBe(false);
    });

    it("keeps a name of 60 letters whole in the column's title and link, which the stylesheet cuts", async () => {
        media.desktop = true;
        const name = "Soulslike".repeat(7).slice(0, 60);
        const overview = overviewView({
            lists: [{ id: LIST_ID, name, path: `/lists/${LIST_ID}`, count: 2, countText: "2", covers: [] }],
        });
        await renderApp(
            `/lists/${LIST_ID}`,
            listApp(libraryListView({ overview, header: { ...libraryListView().header, name } })),
        );
        expect(screen.getByRole("heading", { level: 1 }).textContent).toBe(name);
        expect(screen.getByRole("link", { name: `${name} 2` }).getAttribute("title")).toBe(name);
    });
});

describe("The count beside the library's titles", () => {
    it("is one phrase, with the number as a numeral, for one game, many, and a number Kotlin formatted", async () => {
        media.desktop = true;
        const results = (total: number, totalText: string) => libraryResults({ total, totalText }, [libraryCard(1)]);
        const one = await renderApp("/library", appWith(libraryView({ results: results(1, "1") })));
        expect(getCount("1 game").querySelector(".bd-numeral")?.textContent).toBe("1");
        one.unmount();
        const many = await renderApp("/library", appWith(libraryView({ results: results(12480, "12,480") })));
        expect(getCount("12,480 games").querySelector(".bd-numeral")?.textContent).toBe("12,480");
        many.unmount();
        await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView()));
        const listCount = getCount("2 games");
        expect(listCount.closest(".bd-lib-content-title")).toBeTruthy();
        expect(listCount.querySelector(".bd-numeral")?.textContent).toBe("2");
    });
});
