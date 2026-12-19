// SPDX-License-Identifier: MPL-2.0

import { act, cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { LibrarySection, LoadStatus, ReleaseKind } from "braindance";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { LibraryViewKind } from "../bridge/preferences";
import { libraryStrings } from "../components/library/libraryStrings";
import { type FakeApp, fakeApp } from "../testing/fakes";
import {
    LIST_ID,
    LibrarySortKey,
    libraryCard,
    libraryListView,
    libraryResults,
    libraryView,
    PickerKind,
    pickerView,
    StandingKind,
} from "../testing/libraryFakes";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

const words = libraryStrings;

type Cards = ReturnType<typeof libraryCard>[];

/** An app whose library page for [section] shows [view], in the list view, as a person with a mouse sees it. */
function sectionApp(view: ReturnType<typeof libraryView>, view_: LibraryViewKind = LibraryViewKind.List): FakeApp {
    const fake = fakeApp();
    fake.libraryChoice.state.set(view_);
    const open = fake.app.openLibrary;
    fake.app.openLibrary = ((requested: LibrarySection) => {
        const screen = open(requested) as unknown as { state: { set: (next: unknown) => void } };
        screen.state.set(view);
        return screen as never;
    }) as typeof fake.app.openLibrary;
    return fake;
}

function listApp(view: ReturnType<typeof libraryListView>): FakeApp {
    const fake = fakeApp();
    fake.libraryChoice.state.set(LibraryViewKind.List);
    const open = fake.app.openLibraryList;
    fake.app.openLibraryList = ((id: string) => {
        const screen = open(id) as unknown as { state: { set: (next: unknown) => void } };
        screen.state.set(view);
        return screen as never;
    }) as typeof fake.app.openLibraryList;
    return fake;
}

function resultsOf(cards: Cards, sort: unknown = LibrarySortKey.Added) {
    return libraryResults({ sort }, cards);
}

const collection: Cards = [
    libraryCard(1, { title: "Hades", releaseYear: 2020, addedText: "Dec 14, 2026" }),
    libraryCard(2, {
        title: "Celeste",
        status: { name: "Completed" },
        releaseYear: 2018,
        addedText: "Dec 12, 2026",
        addedShortText: "Dec 12",
    }),
];

function tableOf(name: string) {
    return screen.getByRole("table", { name });
}

function dataRows(table: HTMLElement) {
    return within(table)
        .getAllByRole("row")
        .filter((row) => within(row).queryAllByRole("columnheader").length === 0);
}

beforeEach(() => {
    media.desktop = true;
    media.precisePointer = true;
});

afterEach(() => {
    cleanup();
    media.reset();
});

describe("The list view on a computer: the table (criteria 10 and 11)", () => {
    it("is a table named by the page's heading, whichever page it is", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        expect(tableOf("All games")).toBeTruthy();
        cleanup();
        await renderApp(
            "/library/playing",
            sectionApp(libraryView({ results: resultsOf(collection) }, LibrarySection.Playing)),
        );
        expect(tableOf("Playing")).toBeTruthy();
        cleanup();
        await renderApp(
            "/library/wishlist",
            sectionApp(libraryView({ results: resultsOf(collection) }, LibrarySection.Wishlist)),
        );
        expect(tableOf("Wishlist")).toBeTruthy();
        cleanup();
        await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView({ results: resultsOf(collection) })));
        expect(tableOf("Co-op nights")).toBeTruthy();
    });

    it("has a header row of four column headers, the last with words only a screen reader gets", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        const headers = within(tableOf("All games")).getAllByRole("columnheader");
        expect(headers.map((header) => header.textContent)).toEqual([
            words.table.game,
            words.table.status,
            words.table.added,
            words.table.actions,
        ]);
        expect(headers[3]?.querySelector(".bd-visually-hidden")?.textContent).toBe(words.table.actions);
    });

    it("makes every child of every row a cell, or a column header in the header row", async () => {
        const cards = [...collection, libraryCard(3, { title: null, path: null, image: null })];
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(cards) })));
        const table = tableOf("All games");
        const rows = within(table).getAllByRole("row");
        expect(rows).toHaveLength(1 + cards.length);
        for (const row of rows) {
            const roles = [...row.children].map((child) => child.getAttribute("role"));
            expect(roles, row.textContent ?? "").toHaveLength(4);
            expect(new Set(roles).size).toBe(1);
            expect(["cell", "columnheader"]).toContain(roles[0]);
        }
        // The rows are the table's own children, so a screen reader counts them as its rows.
        for (const row of rows) expect(row.parentElement).toBe(table);
    });

    it("shows the status pill, the date, and the more button for a game in the collection", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        const [first, second] = dataRows(tableOf("All games"));
        if (!first || !second) throw new Error("two rows");
        const cells = within(first).getAllByRole("cell");
        expect(
            within(cells[0] as HTMLElement)
                .getByRole("link", { name: /Hades/ })
                .getAttribute("href"),
        ).toBe("/games/1");
        const pill = within(cells[1] as HTMLElement).getByRole("button", {
            name: words.table.pillName("Hades", "Playing"),
        });
        expect(pill.textContent).toBe("Playing");
        expect(pill.getAttribute("aria-haspopup"), "it opens a menu").toBe("menu");
        expect(pill.getAttribute("aria-expanded")).toBe("false");
        expect(pill.getAttribute("aria-label"), "its name holds the words it shows").toContain(pill.textContent);
        expect(cells[2]?.textContent).toBe("Dec 14, 2026");
        const more = within(cells[3] as HTMLElement).getByRole("button", { name: words.rowMenu.moreName("Hades") });
        expect(more.getAttribute("aria-haspopup")).toBe("menu");
        expect(more.getAttribute("title")).toBe(words.rowMenu.more);
        expect(
            within(second).getByRole("button", { name: words.table.pillName("Celeste", "Completed") }).textContent,
        ).toBe("Completed");
    });

    it("shows a game's status as plain text, with no pill, when IGDB no longer lists it", async () => {
        const cards = [libraryCard(3, { title: null, path: null, image: null })];
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(cards) })));
        const [row] = dataRows(tableOf("All games"));
        if (!row) throw new Error("a row");
        const cells = within(row).getAllByRole("cell");
        expect(within(cells[1] as HTMLElement).queryByRole("button")).toBeNull();
        expect(cells[1]?.textContent).toBe("Playing");
        expect(within(row).queryByRole("link")).toBeNull();
        expect(within(row).getByText(words.unavailableHint)).toBeTruthy();
        expect(within(row).getByRole("button", { name: words.quickLabelUnavailable })).toBeTruthy();
    });

    it("asks to set a status for a game in the collection with none known, and for one no longer in it", async () => {
        const cards = [
            libraryCard(1, { title: "Hades", status: null }),
            libraryCard(2, { title: "Celeste", standing: StandingKind.NotInLibrary, status: null }),
        ];
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(cards) })));
        const [first, second] = dataRows(tableOf("All games"));
        for (const [row, title] of [
            [first, "Hades"],
            [second, "Celeste"],
        ] as const) {
            if (!row) throw new Error("a row");
            const pill = within(row).getByRole("button", { name: words.table.pillNameUnset(title) });
            expect(pill.textContent).toBe(words.table.setStatus);
            expect(pill.getAttribute("aria-label"), "its name starts with the words it shows").toMatch(
                new RegExp(`^${words.table.setStatus}`),
            );
        }
    });

    it("keeps the fold's words and the year in one line, a class of its own, for the style sheet to move", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        const line = first.querySelector(".bd-card__meta.bd-lib-row__line");
        expect([...(line?.children ?? [])].map((part) => part.className)).toEqual([
            "bd-lib-row__fold",
            "bd-lib-row__year",
        ]);
        // The year is in what the link is called, which a hidden or removed year would not be.
        expect(within(first).getByRole("link", { name: /2020/ })).toBeTruthy();
    });

    it("marks the sort control while a press is what focused it, so its ring shows only for the keyboard", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        const sort = screen.getByRole("combobox", { name: words.sortLabel });
        fireEvent.pointerDown(sort);
        expect(sort.hasAttribute("data-pointer")).toBe(true);
        fireEvent.keyDown(sort, { key: "ArrowDown" });
        expect(sort.hasAttribute("data-pointer")).toBe(false);
        fireEvent.pointerDown(sort);
        fireEvent.blur(sort);
        expect(sort.hasAttribute("data-pointer")).toBe(false);
        // What shows is the choice's name beside the word Sort. The select itself is not seen.
        expect(sort.closest(".bd-lib-sort")?.querySelector(".bd-lib-sort__value")?.textContent).toBe(
            (sort as HTMLSelectElement).selectedOptions[0]?.textContent,
        );
    });

    it("names the sort control Sort for a screen reader, with the word in a label of its own", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        const sort = screen.getByRole("combobox", { name: words.sortLabel });
        const label = document.querySelector(`label[for="${sort.id}"]`);
        expect(label?.textContent).toBe(words.sortLabel);
        expect(label?.classList.contains("bd-lib-sort__label")).toBe(true);
    });

    it("shows the release as plain text on the wishlist, and 'To be announced' with no date", async () => {
        const cards = [
            libraryCard(1, {
                title: "Hades II",
                standing: StandingKind.OnWishlist,
                status: null,
                releaseKind: ReleaseKind.Day,
                releaseText: "Nov 19, 2026",
            }),
            libraryCard(2, {
                title: "Silksong",
                standing: StandingKind.OnWishlist,
                status: null,
                releaseKind: ReleaseKind.ToBeAnnounced,
                releaseText: null,
                releaseYear: null,
            }),
        ];
        await renderApp(
            "/library/wishlist",
            sectionApp(libraryView({ results: resultsOf(cards, LibrarySortKey.Release) }, LibrarySection.Wishlist)),
        );
        const table = tableOf("Wishlist");
        expect(within(table).getAllByRole("columnheader")[1]?.textContent).toBe(words.table.release);
        expect(within(table).queryByRole("button", { name: /Status of/ })).toBeNull();
        const [first, second] = dataRows(table);
        if (!first || !second) throw new Error("two rows");
        expect(within(first).getAllByRole("cell")[1]?.textContent).toBe("Nov 19, 2026");
        expect(within(second).getAllByRole("cell")[1]?.textContent).toBe(words.toBeAnnounced);
    });

    it("shows where each game stands on a list, with the status icon, and the list's own date", async () => {
        const cards = [
            libraryCard(1, { title: "Hades", addedText: "Dec 1, 2026" }),
            libraryCard(2, { title: "Celeste", standing: StandingKind.OnWishlist, status: null }),
            libraryCard(3, { title: "Tunic", standing: StandingKind.NotInLibrary, status: null }),
        ];
        await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView({ results: resultsOf(cards) })));
        const table = tableOf("Co-op nights");
        const headers = within(table)
            .getAllByRole("columnheader")
            .map((header) => header.textContent);
        expect(headers.slice(0, 3)).toEqual([words.table.game, words.table.yourStatus, words.table.addedToList]);
        expect(within(table).queryByRole("button", { name: /Status of/ })).toBeNull();
        const [first, second, third] = dataRows(table).map((row) => within(row).getAllByRole("cell"));
        expect(first?.[1]?.textContent).toBe("Playing");
        expect(first?.[1]?.querySelector("svg")).toBeTruthy();
        expect(first?.[2]?.textContent).toBe("Dec 1, 2026");
        expect(second?.[1]?.textContent).toBe(words.onWishlist);
        expect(second?.[1]?.querySelector("svg")).toBeTruthy();
        expect(third?.[1]?.textContent).toBe(words.notInLibrary);
        expect(third?.[1]?.querySelector("svg")).toBeNull();
    });

    it("ends the table with a closing rule that a screen reader skips", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        const end = tableOf("All games").lastElementChild;
        expect(end?.className).toBe("bd-lib-table__end");
        expect(end?.getAttribute("aria-hidden")).toBe("true");
    });

    it("leaves the date cell empty when a row has lost its date, with the cell still there", async () => {
        const cards = [libraryCard(1, { title: "Hades", addedText: null, addedShortText: null })];
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(cards) })));
        const [row] = dataRows(tableOf("All games"));
        if (!row) throw new Error("a row");
        const cells = within(row).getAllByRole("cell");
        expect(cells).toHaveLength(4);
        expect(cells[2]?.textContent).toBe("");
    });

    it("drops the date from a row that loses it between two emissions", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const table = tableOf("All games");
        expect(
            within(table)
                .getAllByRole("cell")
                .some((cell) => cell.textContent === "Dec 14, 2026"),
        ).toBe(true);
        const { act } = await import("@testing-library/react");
        act(() => {
            fake.libraries[0]?.state.set(
                libraryView({
                    results: resultsOf([
                        { ...collection[0], addedText: null, addedShortText: null } as never,
                        collection[1] as never,
                    ]),
                }),
            );
        });
        expect(within(tableOf("All games")).queryByText("Dec 14, 2026")).toBeNull();
        expect(within(tableOf("All games")).getByText("Dec 12, 2026")).toBeTruthy();
    });
});

describe("The line under the title on a computer (criterion 12)", () => {
    it("is the release year and nothing else for a game with a release date", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        const link = within(first).getByRole("link");
        expect(link.querySelector(".bd-lib-row__year")?.textContent).toBe("2020");
        expect(link.querySelector(".bd-card__title")?.textContent).toBe("Hades");
    });

    it("is empty for a game to be announced or with an unknown date", async () => {
        const cards = [
            libraryCard(1, {
                title: "Silksong",
                releaseKind: ReleaseKind.ToBeAnnounced,
                releaseText: null,
                releaseYear: null,
            }),
        ];
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(cards) })));
        const [row] = dataRows(tableOf("All games"));
        if (!row) throw new Error("a row");
        expect(row.querySelector(".bd-lib-row__year")).toBeNull();
        expect(within(row).queryByText(words.toBeAnnounced)).toBeNull();
    });

    it("keeps 'IGDB no longer lists this game.' for an unavailable game", async () => {
        const cards = [libraryCard(3, { title: null, path: null, image: null, releaseYear: 2020 })];
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(cards) })));
        const [row] = dataRows(tableOf("All games"));
        if (!row) throw new Error("a row");
        expect(within(row).getByText(words.unavailableHint)).toBeTruthy();
        expect(row.querySelector(".bd-lib-row__year")).toBeNull();
    });
});

describe("The second column folded into the line under the title (criterion 17)", () => {
    // The fold itself is the style sheet's, which libraryTableStyle.test.ts holds. Here is what it folds.
    it("holds the pill's words, then the year, in the line, for the collection", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        const line = first.querySelector(".bd-card__meta");
        expect([...(line?.children ?? [])].map((part) => [part.className, part.textContent])).toEqual([
            ["bd-lib-row__fold", "Playing"],
            ["bd-lib-row__year", "2020"],
        ]);
    });

    it("holds the release on the wishlist and where the game stands on a list", async () => {
        const wished = [
            libraryCard(1, { standing: StandingKind.OnWishlist, status: null, releaseText: "Nov 19, 2026" }),
        ];
        await renderApp(
            "/library/wishlist",
            sectionApp(libraryView({ results: resultsOf(wished) }, LibrarySection.Wishlist)),
        );
        expect(document.querySelector(".bd-lib-row__fold")?.textContent).toBe("Nov 19, 2026");
        cleanup();
        const onList = [libraryCard(1, { standing: StandingKind.NotInLibrary, status: null })];
        await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView({ results: resultsOf(onList) })));
        expect(document.querySelector(".bd-lib-row__fold")?.textContent).toBe(words.notInLibrary);
    });
});

describe("The headers as sort indicators (criterion 13)", () => {
    /** The names of the headers that carry aria-sort, with the value, in order. */
    function sorted(table: HTMLElement): string[] {
        return within(table)
            .getAllByRole("columnheader")
            .filter((header) => header.hasAttribute("aria-sort"))
            .map((header) => `${header.textContent}:${header.getAttribute("aria-sort")}`);
    }

    it("marks Added descending on the collection by default, Game ascending by name, and none by release", async () => {
        const statuses = [LibrarySection.All, LibrarySection.Playing];
        for (const section of statuses) {
            for (const [sort, expected] of [
                [LibrarySortKey.Added, [`${words.table.added}:descending`]],
                [LibrarySortKey.Name, [`${words.table.game}:ascending`]],
                [LibrarySortKey.Release, []],
            ] as const) {
                const path = section === LibrarySection.All ? "/library" : "/library/playing";
                await renderApp(path, sectionApp(libraryView({ results: resultsOf(collection, sort) }, section)));
                expect(sorted(screen.getByRole("table")), `${section.name} by ${sort.name}`).toEqual(expected);
                cleanup();
            }
        }
    });

    it("marks Release ascending on the wishlist by default, Added descending, and Game ascending", async () => {
        for (const [sort, expected] of [
            [LibrarySortKey.Release, [`${words.table.release}:ascending`]],
            [LibrarySortKey.Added, [`${words.table.added}:descending`]],
            [LibrarySortKey.Name, [`${words.table.game}:ascending`]],
        ] as const) {
            await renderApp(
                "/library/wishlist",
                sectionApp(libraryView({ results: resultsOf(collection, sort) }, LibrarySection.Wishlist)),
            );
            expect(sorted(screen.getByRole("table")), sort.name).toEqual(expected);
            cleanup();
        }
    });

    it("marks 'Added to list' ascending in list order, a list's default, and never the status column", async () => {
        for (const [sort, expected] of [
            [LibrarySortKey.Added, [`${words.table.addedToList}:ascending`]],
            [LibrarySortKey.Name, [`${words.table.game}:ascending`]],
            [LibrarySortKey.Release, []],
        ] as const) {
            await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView({ results: resultsOf(collection, sort) })));
            expect(sorted(screen.getByRole("table")), sort.name).toEqual(expected);
            cleanup();
        }
    });

    it("draws an arrow in the header it marks, and in no other", async () => {
        await renderApp(
            "/library/wishlist",
            sectionApp(
                libraryView({ results: resultsOf(collection, LibrarySortKey.Release) }, LibrarySection.Wishlist),
            ),
        );
        const headers = within(screen.getByRole("table")).getAllByRole("columnheader");
        expect(headers.map((header) => header.querySelector("svg") != null)).toEqual([false, true, false, false]);
        expect(headers[1]?.getAttribute("aria-sort")).toBe("ascending");
        expect(headers[1]?.querySelector("svg")?.getAttribute("aria-hidden")).toBe("true");
    });

    it("keeps the headers out of the tab order and the sort in the toolbar", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        const table = tableOf("All games");
        for (const header of within(table).getAllByRole("columnheader")) {
            expect(header.matches("button, a, [tabindex]")).toBe(false);
            expect(header.querySelector("button, a, [tabindex], input")).toBeNull();
        }
        expect(screen.getByRole("combobox", { name: words.sortLabel })).toBeTruthy();
    });
});

describe("The row's two menus: the pill's statuses and More (criteria 14, 15 and 18a, owner batch 2026-12-18)", () => {
    function rect(top: number, left: number) {
        return {
            x: left,
            y: top,
            top,
            bottom: top + 36,
            left,
            right: left + 118,
            width: 118,
            height: 36,
            toJSON: () => ({}),
        };
    }

    beforeEach(() => {
        Object.defineProperty(window, "innerHeight", { value: 900, configurable: true });
        Object.defineProperty(window, "innerWidth", { value: 1440, configurable: true });
        vi.spyOn(HTMLElement.prototype, "scrollHeight", "get").mockReturnValue(300);
    });

    afterEach(() => {
        Object.defineProperty(window, "innerWidth", { value: 1024, configurable: true });
        Object.defineProperty(window, "innerHeight", { value: 768, configurable: true });
    });

    /** Makes the page's picker read [game] as standing [standing] with [status], on the lists [ticked] of two. */
    function readsAs(fake: FakeApp, standing: unknown, status: string | null, ticked: string[] = []) {
        const picker = (fake.libraries[0] ?? fake.libraryLists[0])?.picker;
        if (!picker) throw new Error("a page");
        picker.open.mockImplementation(() =>
            picker.state.set(
                pickerView({
                    standing,
                    status: status ? { name: status } : null,
                    lists: [
                        {
                            id: LIST_ID,
                            name: "Co-op nights",
                            count: 2,
                            countText: "2",
                            ticked: ticked.includes(LIST_ID),
                        },
                        { id: "fav", name: "Favorites", count: 8, countText: "8", ticked: ticked.includes("fav") },
                    ],
                }),
            ),
        );
        return picker;
    }

    function itemNames(menu: HTMLElement) {
        return [...menu.querySelectorAll('[role^="menuitem"]')].map((item) => item.textContent?.trim());
    }

    it("opens the five statuses from the pill, with the current one checked and focused, and nothing else", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const picker = readsAs(fake, StandingKind.InCollection, "Playing");
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        const pill = within(first).getByRole("button", { name: words.table.pillName("Hades", "Playing") });
        await userEvent.click(pill);
        expect(picker.open).toHaveBeenCalledWith(1);
        const menu = screen.getByRole("menu", { name: words.rowMenu.status });
        expect(itemNames(menu)).toEqual(["Playing", "Completed", "Backlog", "Paused", "Dropped"]);
        const playing = within(menu).getByRole("menuitemradio", { name: "Playing" });
        expect(playing.getAttribute("aria-checked")).toBe("true");
        expect(within(menu).getAllByRole("menuitemradio", { checked: true })).toHaveLength(1);
        expect(document.activeElement).toBe(playing);
        expect(pill.getAttribute("aria-expanded"), "pressed while open").toBe("true");
        expect(first.classList.contains("is-open"), "the row keeps its tint").toBe(true);
        expect(screen.queryByRole("dialog"), "not the picker").toBeNull();
    });

    it("saves a picked status and closes, with the focus back on the pill", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const picker = readsAs(fake, StandingKind.InCollection, "Playing");
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        const pill = within(first).getByRole("button", { name: words.table.pillName("Hades", "Playing") });
        await userEvent.click(pill);
        await userEvent.click(screen.getByRole("menuitemradio", { name: "Completed" }));
        expect(picker.pickStatus).toHaveBeenCalledTimes(1);
        expect(picker.pickStatus.mock.calls[0]?.[0]?.name).toBe("Completed");
        expect(screen.queryByRole("menu")).toBeNull();
        expect(picker.close).toHaveBeenCalled();
        await waitFor(() => expect(document.activeElement).toBe(pill));
        expect(pill.getAttribute("aria-expanded")).toBe("false");
    });

    it("moves through the items with the arrows, Home, End and a letter, and closes on Escape", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        readsAs(fake, StandingKind.InCollection, "Playing");
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        const pill = within(first).getByRole("button", { name: words.table.pillName("Hades", "Playing") });
        await userEvent.click(pill);
        const item = (name: string) => screen.getByRole("menuitemradio", { name });
        await userEvent.keyboard("{ArrowDown}");
        expect(document.activeElement).toBe(item("Completed"));
        await userEvent.keyboard("{End}");
        expect(document.activeElement).toBe(item("Dropped"));
        await userEvent.keyboard("{ArrowDown}");
        expect(document.activeElement, "round to the first").toBe(item("Playing"));
        await userEvent.keyboard("{ArrowUp}");
        expect(document.activeElement, "round to the last").toBe(item("Dropped"));
        await userEvent.keyboard("{Home}");
        expect(document.activeElement).toBe(item("Playing"));
        await userEvent.keyboard("p");
        expect(document.activeElement, "the next one with P").toBe(item("Paused"));
        await userEvent.keyboard("b");
        expect(document.activeElement).toBe(item("Backlog"));
        await userEvent.keyboard("{Escape}");
        expect(screen.queryByRole("menu")).toBeNull();
        await waitFor(() => expect(document.activeElement).toBe(pill));
    });

    it("sits just after its button for Tab: Tab closes it and goes on, Shift+Tab closes it and goes back", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        readsAs(fake, StandingKind.InCollection, "Playing");
        const [first, second] = dataRows(tableOf("All games"));
        if (!first || !second) throw new Error("two rows");
        const pill = within(first).getByRole("button", { name: words.table.pillName("Hades", "Playing") });
        const more = within(first).getByRole("button", { name: words.rowMenu.moreName("Hades") });
        await userEvent.click(pill);
        await userEvent.keyboard("{ArrowDown}");
        await userEvent.tab();
        expect(screen.queryByRole("menu")).toBeNull();
        expect(document.activeElement, "the control after the pill").toBe(more);
        await userEvent.click(more);
        await userEvent.tab();
        expect(screen.queryByRole("menu")).toBeNull();
        expect(document.activeElement, "the next row's link").toBe(
            within(second).getByRole("link", { name: /Celeste/ }),
        );
        await userEvent.click(pill);
        await userEvent.tab({ shift: true });
        expect(screen.queryByRole("menu")).toBeNull();
        expect(document.activeElement, "back on the pill").toBe(pill);

        await userEvent.click(more);
        await userEvent.click(screen.getByRole("menuitem", { name: words.rowMenu.newList }));
        await userEvent.type(screen.getByRole("textbox", { name: words.rowMenu.newListName }), "Soulslikes");
        await userEvent.tab();
        expect(screen.getByRole("menu"), "Tab in the name field stays in the form").toBeTruthy();
        expect(document.activeElement).toBe(screen.getByRole("button", { name: words.rowMenu.create }));
    });

    it("closes when its button is pressed again or another opens, so only one menu is open", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        readsAs(fake, StandingKind.InCollection, "Playing");
        const [first, second] = dataRows(tableOf("All games"));
        if (!first || !second) throw new Error("two rows");
        const pill = within(first).getByRole("button", { name: words.table.pillName("Hades", "Playing") });
        await userEvent.click(pill);
        expect(screen.getAllByRole("menu")).toHaveLength(1);
        await userEvent.click(pill);
        expect(screen.queryByRole("menu")).toBeNull();
        await userEvent.click(pill);
        await userEvent.click(within(second).getByRole("button", { name: words.rowMenu.moreName("Celeste") }));
        expect(screen.getAllByRole("menu")).toHaveLength(1);
        expect(screen.getByRole("menu", { name: words.rowMenu.more })).toBeTruthy();
        expect(pill.getAttribute("aria-expanded")).toBe("false");
        expect(first.classList.contains("is-open")).toBe(false);
        expect(second.classList.contains("is-open")).toBe(true);
    });

    it("holds the lists, New list, and Remove from collection in More on the collection, and no status", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const picker = readsAs(fake, StandingKind.InCollection, "Playing", [LIST_ID]);
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        const more = within(first).getByRole("button", { name: words.rowMenu.moreName("Hades") });
        await userEvent.click(more);
        const menu = screen.getByRole("menu", { name: words.rowMenu.more });
        expect(itemNames(menu)).toEqual([
            "Co-op nights2",
            "Favorites8",
            words.rowMenu.newList,
            words.rowMenu.removeFromCollection,
        ]);
        expect(within(menu).queryAllByRole("menuitemradio"), "the pill has the status").toHaveLength(0);
        expect(within(menu).getByRole("group", { name: words.rowMenu.lists })).toBeTruthy();
        expect(document.activeElement).toBe(within(menu).getByRole("menuitemcheckbox", { name: /Co-op nights/ }));
        expect(more.getAttribute("aria-expanded")).toBe("true");

        await userEvent.click(within(menu).getByRole("menuitemcheckbox", { name: /Favorites/ }));
        expect(picker.toggleList).toHaveBeenCalledWith("fav");
        expect(screen.getByRole("menu"), "a tick leaves the menu open").toBeTruthy();

        await userEvent.click(within(menu).getByRole("menuitem", { name: words.rowMenu.removeFromCollection }));
        expect(picker.removeFromCollection).toHaveBeenCalledTimes(1);
        expect(screen.queryByRole("menu")).toBeNull();
    });

    it("waits for the lists before it moves the focus in More, and never onto the red item", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const picker = readsAs(fake, StandingKind.InCollection, "Playing");
        picker.open.mockImplementation(() => picker.state.set(pickerView({ kind: PickerKind.Loading })));
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        await userEvent.click(within(first).getByRole("button", { name: words.rowMenu.moreName("Hades") }));
        const menu = screen.getByRole("menu", { name: words.rowMenu.more });
        expect(document.activeElement, "on the menu while the lists load").toBe(menu);
        const remove = within(menu).getByRole("menuitem", { name: words.rowMenu.removeFromCollection });
        expect(remove.getAttribute("aria-disabled")).toBe("true");
        await userEvent.click(remove);
        expect(picker.removeFromCollection, "not before the game is read").not.toHaveBeenCalled();
        act(() => picker.state.set(pickerView({ standing: StandingKind.InCollection, status: { name: "Playing" } })));
        expect(document.activeElement).toBe(within(menu).getByRole("menuitemcheckbox", { name: /Co-op nights/ }));
    });

    it("turns New list into a name field that makes the list and keeps the menu, and Escape leaves the field", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const picker = readsAs(fake, StandingKind.InCollection, "Playing");
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        await userEvent.click(within(first).getByRole("button", { name: words.rowMenu.moreName("Hades") }));
        await userEvent.click(screen.getByRole("menuitem", { name: words.rowMenu.newList }));
        const field = screen.getByRole("textbox", { name: words.rowMenu.newListName });
        expect(document.activeElement).toBe(field);
        await userEvent.keyboard("{ArrowDown}");
        expect(document.activeElement, "the arrows stay in the field").toBe(field);
        await userEvent.keyboard("{Escape}");
        expect(screen.getByRole("menu"), "Escape leaves the field, not the menu").toBeTruthy();
        expect(document.activeElement).toBe(screen.getByRole("menuitem", { name: words.rowMenu.newList }));
        await userEvent.click(screen.getByRole("menuitem", { name: words.rowMenu.newList }));
        await userEvent.type(screen.getByRole("textbox", { name: words.rowMenu.newListName }), "Soulslikes{Enter}");
        expect(picker.createList).toHaveBeenCalledWith("Soulslikes");
        expect(screen.getByRole("menu")).toBeTruthy();
        expect(screen.queryByRole("textbox")).toBeNull();

        picker.createList.mockReturnValue({ name: "NameEmpty" });
        await userEvent.click(screen.getByRole("menuitem", { name: words.rowMenu.newList }));
        await userEvent.type(screen.getByRole("textbox", { name: words.rowMenu.newListName }), " {Enter}");
        expect(screen.getByRole("alert").textContent).toBe(words.rowMenu.nameProblem);
        expect(screen.getByRole("textbox", { name: words.rowMenu.newListName }).getAttribute("aria-invalid")).toBe(
            "true",
        );
    });

    it("on the wishlist, has no pill and starts More with the statuses that move the game to the collection", async () => {
        const wishlist: Cards = [
            libraryCard(3, { title: "Hollow Knight: Silksong", standing: StandingKind.OnWishlist, status: null }),
        ];
        const fake = sectionApp(
            libraryView({ results: resultsOf(wishlist, LibrarySortKey.Release) }, LibrarySection.Wishlist),
        );
        await renderApp("/library/wishlist", fake);
        const picker = readsAs(fake, StandingKind.OnWishlist, null);
        const [first] = dataRows(tableOf("Wishlist"));
        if (!first) throw new Error("a row");
        expect(within(first).queryByRole("button", { name: /Status of/ })).toBeNull();
        await userEvent.click(
            within(first).getByRole("button", { name: words.rowMenu.moreName("Hollow Knight: Silksong") }),
        );
        const menu = screen.getByRole("menu", { name: words.rowMenu.more });
        const move = within(menu).getByRole("group", { name: words.rowMenu.moveTo });
        expect(within(move).getByText(words.rowMenu.leavesWishlist)).toBeTruthy();
        expect(itemNames(menu)).toEqual([
            "Playing",
            "Completed",
            "Backlog",
            "Paused",
            "Dropped",
            "Co-op nights2",
            "Favorites8",
            words.rowMenu.newList,
            words.rowMenu.removeFromWishlist,
        ]);
        expect(within(menu).queryAllByRole("menuitemradio", { checked: true })).toHaveLength(0);
        await userEvent.click(within(menu).getByRole("menuitemradio", { name: "Backlog" }));
        expect(picker.pickStatus.mock.calls[0]?.[0]?.name).toBe("Backlog");
        expect(screen.queryByRole("menu"), "a status closes the menu").toBeNull();
        await userEvent.click(
            within(first).getByRole("button", { name: words.rowMenu.moreName("Hollow Knight: Silksong") }),
        );
        await userEvent.click(screen.getByRole("menuitem", { name: words.rowMenu.removeFromWishlist }));
        expect(picker.removeFromWishlist).toHaveBeenCalledTimes(1);
    });

    it("on a list, starts More with Remove from the list, then the status, the lists, and the remove for where it stands", async () => {
        const cards: Cards = [
            libraryCard(1, { title: "Hades", standing: StandingKind.InCollection, status: { name: "Completed" } }),
        ];
        const fake = listApp(libraryListView({ results: resultsOf(cards, LibrarySortKey.Added) }));
        await renderApp(`/lists/${LIST_ID}`, fake);
        const picker = readsAs(fake, StandingKind.InCollection, "Completed", [LIST_ID]);
        const [first] = dataRows(tableOf("Co-op nights"));
        if (!first) throw new Error("a row");
        expect(within(first).queryByRole("button", { name: /Status of/ }), "status is plain text here").toBeNull();
        const more = within(first).getByRole("button", { name: words.rowMenu.moreName("Hades") });
        await userEvent.click(more);
        const menu = screen.getByRole("menu", { name: words.rowMenu.more });
        expect(itemNames(menu)).toEqual([
            words.rowMenu.removeFromList("Co-op nights"),
            "Playing",
            "Completed",
            "Backlog",
            "Paused",
            "Dropped",
            "Co-op nights2",
            "Favorites8",
            words.rowMenu.newList,
            words.rowMenu.removeFromCollection,
        ]);
        const yours = within(menu).getByRole("group", { name: words.rowMenu.yourStatus });
        expect(within(yours).getByRole("menuitemradio", { name: "Completed" }).getAttribute("aria-checked")).toBe(
            "true",
        );
        await userEvent.click(
            within(menu).getByRole("menuitem", { name: words.rowMenu.removeFromList("Co-op nights") }),
        );
        expect(picker.toggleList).toHaveBeenCalledWith(LIST_ID);
        expect(screen.queryByRole("menu")).toBeNull();
    });

    it("on a list, leaves out Remove from the list once the game is off it, and the remove for a game not in the library", async () => {
        const fake = listApp(libraryListView());
        await renderApp(`/lists/${LIST_ID}`, fake);
        readsAs(fake, StandingKind.NotInLibrary, null);
        const [first] = dataRows(tableOf("Co-op nights"));
        if (!first) throw new Error("a row");
        await userEvent.click(within(first).getByRole("button", { name: /^More actions for/ }));
        const menu = screen.getByRole("menu", { name: words.rowMenu.more });
        expect(itemNames(menu)).toEqual([
            "Playing",
            "Completed",
            "Backlog",
            "Paused",
            "Dropped",
            "Co-op nights2",
            "Favorites8",
            words.rowMenu.newList,
        ]);
    });

    it("says when the game could not be read, with Try again in the menu", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const picker = readsAs(fake, StandingKind.InCollection, "Playing");
        picker.open.mockImplementation(() => picker.state.set(pickerView({ kind: PickerKind.Failed })));
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        await userEvent.click(within(first).getByRole("button", { name: words.rowMenu.moreName("Hades") }));
        const menu = screen.getByRole("menu");
        expect(within(menu).getByRole("alert").textContent).toBe(words.rowMenu.failed);
        await userEvent.click(within(menu).getByRole("menuitem", { name: words.rowMenu.retry }));
        expect(picker.retry).toHaveBeenCalledTimes(1);
    });

    it("hangs the pill's menu 6px under it, lined up on the left, More's on the right, and opens upward near the bottom", async () => {
        vi.spyOn(HTMLElement.prototype, "offsetWidth", "get").mockReturnValue(296);
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        readsAs(fake, StandingKind.InCollection, "Completed");
        const [first, second] = dataRows(tableOf("All games"));
        if (!first || !second) throw new Error("two rows");
        const pill = within(second).getByRole("button", { name: words.table.pillName("Celeste", "Completed") });
        const more = within(second).getByRole("button", { name: words.rowMenu.moreName("Celeste") });
        const firstPill = within(first).getByRole("button", { name: words.table.pillName("Hades", "Playing") });
        vi.spyOn(pill, "getBoundingClientRect").mockReturnValue(rect(400, 500) as DOMRect);
        vi.spyOn(more, "getBoundingClientRect").mockReturnValue(rect(400, 900) as DOMRect);
        vi.spyOn(firstPill, "getBoundingClientRect").mockReturnValue(rect(700, 500) as DOMRect);
        await userEvent.click(pill);
        let menu = screen.getByRole("menu");
        // The pill's bottom is 36 under its top, and six pixels of gap.
        expect(menu.style.top).toBe("442px");
        expect(menu.style.left).toBe("500px");
        await userEvent.keyboard("{Escape}");
        await userEvent.click(more);
        menu = screen.getByRole("menu");
        expect(menu.style.top).toBe("442px");
        expect(menu.style.left, "right edges lined up: 1018 less 296").toBe("722px");
        await userEvent.keyboard("{Escape}");
        await userEvent.click(firstPill);
        menu = screen.getByRole("menu");
        // 300 tall, and 150 under the button: it opens upward, its bottom 6 above the pill's top.
        expect(menu.style.top).toBe("394px");
        expect(menu.style.maxHeight).toBe("");
    });

    it("keeps the link, the pill, and the more button in that tab order, none inside another", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        const stops = within(first).getAllByRole("link").concat(within(first).getAllByRole("button"));
        expect(stops.map((stop) => stop.tagName)).toEqual(["A", "BUTTON", "BUTTON"]);
        expect(
            within(first)
                .queryAllByRole("button")
                .some((button) => button.closest("a")),
        ).toBe(false);
        (stops[0] as HTMLElement).focus();
        await userEvent.tab();
        expect(document.activeElement).toBe(stops[1]);
        await userEvent.tab();
        expect(document.activeElement).toBe(stops[2]);
    });

    it("shows on a touch screen at a computer's width, and opens its menu there", async () => {
        media.precisePointer = false;
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        await userEvent.click(within(first).getByRole("button", { name: words.table.pillName("Hades", "Playing") }));
        expect(fake.libraries[0]?.picker.open).toHaveBeenCalledWith(1);
        expect(screen.getByRole("menu")).toBeTruthy();
    });

    it("gives way to the picker's sheet, for the same game, when the window turns into a phone's", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        await userEvent.click(within(first).getByRole("button", { name: words.table.pillName("Hades", "Playing") }));
        act(() => media.set({ desktop: false }));
        expect(screen.queryByRole("menu")).toBeNull();
        expect(screen.getByRole("dialog")).toBeTruthy();
        expect(fake.libraries[0]?.picker.open).toHaveBeenCalledTimes(1);
    });
});

describe("The grid view is as it was (criterion 18)", () => {
    it("shows cards in a list with no table, and a list named by the page's heading", async () => {
        await renderApp(
            "/library/playing",
            sectionApp(libraryView({ results: resultsOf(collection) }, LibrarySection.Playing), LibraryViewKind.Grid),
        );
        expect(screen.queryByRole("table")).toBeNull();
        const list = screen.getByRole("list", { name: "Playing" });
        expect(list.classList.contains("bd-lib-grid")).toBe(true);
        expect(list.classList.contains("bd-lib-grid--rows")).toBe(false);
        expect(within(list).getAllByRole("listitem")).toHaveLength(2);
        expect(within(list).queryByText("Dec 14")).toBeNull();
    });
});

describe("The list view on a phone (criteria 19 to 21)", () => {
    beforeEach(() => {
        media.desktop = false;
    });

    /** The meta line of the nth row, as text. */
    function meta(rowIndex: number): HTMLElement {
        const items = within(screen.getByRole("list", { name: /./ })).getAllByRole("listitem");
        const line = items[rowIndex]?.querySelector(".bd-card__meta");
        if (!line) throw new Error("a meta line");
        return line as HTMLElement;
    }

    it("says the status and when it was added, 'Playing · Added Dec 14', with the status icon", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        expect(meta(0).textContent).toBe("Playing · Added Dec 14");
        expect(meta(0).querySelector("svg")).toBeTruthy();
        expect(meta(1).textContent).toBe("Completed · Added Dec 12");
    });

    it("says the release and then when it was added on the wishlist, with no icon", async () => {
        const cards = [
            libraryCard(1, {
                title: "Hades II",
                standing: StandingKind.OnWishlist,
                status: null,
                releaseKind: ReleaseKind.Day,
                releaseText: "Nov 19, 2026",
            }),
        ];
        await renderApp(
            "/library/wishlist",
            sectionApp(libraryView({ results: resultsOf(cards, LibrarySortKey.Release) }, LibrarySection.Wishlist)),
        );
        expect(meta(0).textContent).toBe("Nov 19, 2026 · Added Dec 14");
        expect(meta(0).querySelector("svg")).toBeNull();
    });

    it("says where a game stands on a list, with the list's date", async () => {
        const cards = [
            libraryCard(1, { title: "Hades", addedShortText: "Dec 1, 2025" }),
            libraryCard(2, { title: "Celeste", standing: StandingKind.OnWishlist, status: null }),
            libraryCard(3, { title: "Tunic", standing: StandingKind.NotInLibrary, status: null }),
        ];
        await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView({ results: resultsOf(cards) })));
        expect(meta(0).textContent).toBe("Playing · Added Dec 1, 2025");
        expect(meta(1).textContent).toBe(`${words.onWishlist} · Added Dec 14`);
        expect(meta(2).textContent).toBe(`${words.notInLibrary} · Added Dec 14`);
        expect(meta(2).querySelector("svg")).toBeNull();
    });

    it("says nothing about a date a row has lost, and no dangling separator", async () => {
        const cards = [libraryCard(1, { title: "Hades", addedText: null, addedShortText: null })];
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(cards) })));
        expect(meta(0).textContent).toBe("Playing");
        expect(meta(0).textContent).not.toContain("Added");
    });

    it("puts the status icon before the status and not before a release, when a wishlist game moves to the collection", async () => {
        const cards = [
            libraryCard(1, { title: "Hades II", releaseKind: ReleaseKind.Day, releaseText: "Nov 19, 2026" }),
        ];
        await renderApp(
            "/library/wishlist",
            sectionApp(libraryView({ results: resultsOf(cards, LibrarySortKey.Release) }, LibrarySection.Wishlist)),
        );
        expect(meta(0).textContent).toBe("Nov 19, 2026 · Playing · Added Dec 14");
        const icon = meta(0).querySelector("svg");
        expect(icon?.previousSibling?.textContent, "the release comes before the icon").toBe("Nov 19, 2026 · ");
        expect(icon?.nextSibling?.textContent, "the status comes after it").toBe("Playing");
    });

    it("keeps the date in one piece, a part of its own, and names the list by the page's heading", async () => {
        await renderApp(
            "/library/playing",
            sectionApp(libraryView({ results: resultsOf(collection) }, LibrarySection.Playing)),
        );
        const list = screen.getByRole("list", { name: "Playing" });
        expect(list.classList.contains("bd-lib-grid--rows"), "the phone's rows, not the grid's cards").toBe(true);
        const date = meta(0).querySelector(".bd-lib-meta__date");
        expect(date?.textContent).toBe("Added Dec 14");
        expect(date?.children).toHaveLength(0);
        // A screen reader hears the words with the status, since nothing in the line is hidden from it but the icon.
        expect(meta(0).closest("[aria-hidden='true']")).toBeNull();
        expect(
            [...meta(0).querySelectorAll("[aria-hidden]")].every((node) => node.tagName.toLowerCase() === "svg"),
        ).toBe(true);
    });

    it("has no table, and the more button, as before, in the page for a screen reader", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        expect(screen.queryByRole("table")).toBeNull();
        expect(screen.getAllByRole("button", { name: words.rowMenu.moreName("Hades") })).toHaveLength(1);
        expect(screen.queryByRole("button", { name: /Status of/ })).toBeNull();
    });
});

describe("The placeholders while the library loads (criterion 22)", () => {
    const loading = libraryResults({ phase: LoadStatus.Loading });

    it("fill a table of twelve rows on a computer, under its header, and are hidden from a screen reader", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: loading })));
        const table = tableOf("All games");
        const rows = within(table).getAllByRole("row", { hidden: true });
        expect(rows).toHaveLength(13);
        expect(within(table).getAllByRole("columnheader")).toHaveLength(4);
        const placeholders = rows.slice(1);
        for (const row of placeholders) expect(row.getAttribute("aria-hidden")).toBe("true");
        // A pill's bar on the shelves, and a text bar on the wishlist and on lists, then the date's bar.
        expect(placeholders[0]?.querySelector(".bd-lib-skel--pill")).toBeTruthy();
        expect(placeholders[0]?.querySelector(".bd-lib-skel--date")).toBeTruthy();
        expect(screen.getByText(words.loading).getAttribute("role")).toBe("status");
    });

    it("have the loaded rows' classes on their cells, so a layout that places those places these", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: loading })));
        const rows = within(tableOf("All games")).getAllByRole("row", { hidden: true });
        const loadedClasses = ["bd-lib-row__game", "bd-lib-row__second", "bd-lib-row__added", "bd-lib-row__actions"];
        for (const row of rows.slice(1)) {
            expect([...row.children].map((cell) => cell.className.split(" ")[0])).toEqual(loadedClasses);
        }
    });

    it("have a text bar where the wishlist and a list have plain text", async () => {
        await renderApp("/library/wishlist", sectionApp(libraryView({ results: loading }, LibrarySection.Wishlist)));
        const rows = within(tableOf("Wishlist")).getAllByRole("row", { hidden: true });
        expect(rows[1]?.querySelector(".bd-lib-skel--pill")).toBeNull();
        expect(rows[1]?.querySelector(".bd-lib-skel--text")).toBeTruthy();
        cleanup();
        await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView({ results: loading })));
        const listRows = within(tableOf("Co-op nights")).getAllByRole("row", { hidden: true });
        expect(listRows[1]?.querySelector(".bd-lib-skel--text")).toBeTruthy();
    });

    it("fill a phone's list with twelve rows, hidden from a screen reader", async () => {
        media.desktop = false;
        await renderApp("/library", sectionApp(libraryView({ results: loading })));
        const holder = document.querySelector(".bd-lib-skeleton-rows") as HTMLElement;
        expect(holder.getAttribute("aria-hidden")).toBe("true");
        expect(holder.querySelectorAll(".bd-lib-skel-row")).toHaveLength(12);
        expect(screen.queryByRole("table")).toBeNull();
        expect(screen.getByText(words.loading).getAttribute("role")).toBe("status");
    });

    it("still fill the grid of covers when the view is the grid", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: loading }), LibraryViewKind.Grid));
        expect(document.querySelector(".bd-grid--covers")).toBeTruthy();
        expect(document.querySelector(".bd-lib-skel-row")).toBeNull();
    });
});
