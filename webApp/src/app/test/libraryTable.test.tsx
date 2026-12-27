// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { LibrarySection, LoadStatus, MoreKind, ReleaseKind } from "braindance";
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
        expect(pill.getAttribute("aria-haspopup"), "it opens the picker").toBe("dialog");
        expect(pill.getAttribute("aria-expanded")).toBe("false");
        expect(pill.getAttribute("aria-label"), "its name holds the words it shows").toContain(pill.textContent);
        expect(cells[2]?.textContent).toBe("Dec 14, 2026");
        const more = within(cells[3] as HTMLElement).getByRole("button", { name: words.row.moreName("Hades") });
        expect(more.getAttribute("aria-haspopup")).toBe("dialog");
        expect(more.getAttribute("title")).toBe(words.row.more);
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

    it("opens the design's list of sorts from the pill, the current one chosen and focused, and closes on a choice", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const sort = screen.getByRole("button", { name: new RegExp(`^${words.sortLabel}`) });
        expect(sort.getAttribute("aria-haspopup")).toBe("listbox");
        expect(sort.querySelector(".bd-lib-sort__value")?.textContent).toBe(words.sortRecent);
        await userEvent.click(sort);
        const list = screen.getByRole("listbox", { name: words.sortBy });
        expect(sort.getAttribute("aria-expanded")).toBe("true");
        expect(
            within(list)
                .getAllByRole("option")
                .map((option) => option.textContent),
        ).toEqual([words.sortRecent, words.sortName, words.sortRelease]);
        const recent = within(list).getByRole("option", { name: words.sortRecent });
        expect(recent.getAttribute("aria-selected")).toBe("true");
        expect(recent.querySelector("svg"), "the check of the chosen one").toBeTruthy();
        expect(document.activeElement).toBe(recent);
        await userEvent.keyboard("{ArrowDown}");
        expect(document.activeElement).toBe(within(list).getByRole("option", { name: words.sortName }));
        await userEvent.keyboard("{ArrowUp}{ArrowUp}");
        expect(document.activeElement, "round to the last").toBe(
            within(list).getByRole("option", { name: words.sortRelease }),
        );
        await userEvent.keyboard("{Enter}");
        expect(fake.libraries[0]?.setSort.mock.calls[0]?.[0]).toBe(LibrarySortKey.Release);
        expect(screen.queryByRole("listbox")).toBeNull();
        expect(document.activeElement).toBe(sort);

        await userEvent.click(sort);
        await userEvent.keyboard("{Escape}");
        expect(screen.queryByRole("listbox")).toBeNull();
        expect(document.activeElement).toBe(sort);
        await userEvent.click(sort);
        await userEvent.click(screen.getByRole("option", { name: words.sortRecent }));
        expect(fake.libraries[0]?.setSort, "the sort already chosen sorts nothing again").toHaveBeenCalledTimes(1);
        expect(screen.queryByRole("listbox")).toBeNull();
    });

    it("opens the sorts as a sheet on a phone, Sort by with Close, and closes on a choice", async () => {
        media.desktop = false;
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const sort = screen.getByRole("button", { name: new RegExp(`^${words.sortLabel}`) });
        expect(sort.getAttribute("aria-haspopup")).toBe("dialog");
        await userEvent.click(sort);
        const sheet = screen.getByRole("dialog", { name: words.sortBy });
        const recent = within(sheet).getByRole("radio", { name: words.sortRecent });
        expect((recent as HTMLInputElement).checked).toBe(true);
        expect(document.activeElement).toBe(recent);
        await userEvent.click(within(sheet).getByRole("radio", { name: words.sortName }));
        expect(fake.libraries[0]?.setSort.mock.calls[0]?.[0]).toBe(LibrarySortKey.Name);
        expect(screen.queryByRole("dialog")).toBeNull();
        await userEvent.click(sort);
        await userEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: words.form.close }));
        expect(screen.queryByRole("dialog")).toBeNull();
        await waitFor(() => expect(document.activeElement).toBe(sort));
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
        expect(screen.getByRole("button", { name: new RegExp(`^${words.sortLabel}`) })).toBeTruthy();
    });
});

describe("The row's two buttons open the one picker (owner design 2026-12-20: two controls, one picker)", () => {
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
    function readsAs(
        fake: FakeApp,
        standing: unknown,
        status: string | null,
        ticked: string[] = [],
        extra: Record<string, unknown> = {},
    ) {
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
                    ...extra,
                }),
            ),
        );
        return picker;
    }

    /** The names of the statuses a picker shows, in order. */
    function statusNames(picker: HTMLElement) {
        return within(picker)
            .queryAllByRole("radio")
            .map((radio) => radio.closest("label")?.querySelector(".bd-picker__option-name")?.textContent);
    }

    function hadesPill(row: HTMLElement) {
        return within(row).getByRole("button", { name: words.table.pillName("Hades", "Playing") });
    }

    it("opens the picker's statuses alone from the pill, ready at once, with the current one checked and focused", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const picker = readsAs(fake, StandingKind.InCollection, "Playing");
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        const pill = hadesPill(first);
        expect(pill.getAttribute("aria-haspopup")).toBe("dialog");
        await userEvent.click(pill);
        // The row knows where the game stands, so the picker needs no read before the statuses can be used.
        expect(picker.open).toHaveBeenCalledWith(
            1,
            StandingKind.InCollection,
            expect.objectContaining({ name: "Playing" }),
        );
        const part = screen.getByRole("dialog", { name: words.picker.status });
        expect(part.classList.contains("bd-picker--status")).toBe(true);
        expect(statusNames(part)).toEqual(["Playing", "Completed", "Backlog", "Paused", "Dropped"]);
        const playing = within(part).getByRole("radio", { name: "Playing" });
        expect((playing as HTMLInputElement).checked).toBe(true);
        expect(document.activeElement).toBe(playing);
        expect(within(part).queryByRole("checkbox"), "no lists in the pill's part").toBeNull();
        expect(within(part).queryByRole("button", { name: words.picker.done }), "and no footer").toBeNull();
        expect(part.querySelector(".bd-picker__option-hint"), "and no hints").toBeNull();
        expect(pill.getAttribute("aria-expanded"), "pressed while open").toBe("true");
        expect(first.classList.contains("is-open"), "the row keeps its tint").toBe(true);
    });

    it("saves a picked status and closes, and closes on the current one, with the focus back on the pill", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const picker = readsAs(fake, StandingKind.InCollection, "Playing");
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        const pill = hadesPill(first);
        await userEvent.click(pill);
        await userEvent.click(screen.getByRole("radio", { name: "Completed" }));
        expect(picker.pickStatus).toHaveBeenCalledTimes(1);
        expect(picker.pickStatus.mock.calls[0]?.[0]?.name).toBe("Completed");
        expect(screen.queryByRole("dialog")).toBeNull();
        expect(picker.close).toHaveBeenCalled();
        await waitFor(() => expect(document.activeElement).toBe(pill));
        expect(pill.getAttribute("aria-expanded")).toBe("false");

        await userEvent.click(pill);
        await userEvent.click(screen.getByRole("radio", { name: "Playing" }));
        expect(screen.queryByRole("dialog"), "the current status closes it too").toBeNull();
        expect(picker.pickStatus, "and saves nothing").toHaveBeenCalledTimes(1);
    });

    it("moves the status with the arrows without closing, decides with Enter, and closes on Escape", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const picker = readsAs(fake, StandingKind.InCollection, "Playing");
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        const pill = hadesPill(first);
        await userEvent.click(pill);
        await userEvent.keyboard("{ArrowDown}");
        expect(document.activeElement).toBe(screen.getByRole("radio", { name: "Completed" }));
        expect(screen.getByRole("dialog"), "an arrow is no decision").toBeTruthy();
        await userEvent.keyboard("{Enter}");
        expect(screen.queryByRole("dialog")).toBeNull();
        expect(picker.pickStatus.mock.calls.at(-1)?.[0]?.name).toBe("Completed");
        await userEvent.click(pill);
        await userEvent.keyboard("{Escape}");
        expect(screen.queryByRole("dialog")).toBeNull();
        await waitFor(() => expect(document.activeElement).toBe(pill));
    });

    it("closes when its button is pressed again or another opens, so only one picker is open", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        readsAs(fake, StandingKind.InCollection, "Playing");
        const [first, second] = dataRows(tableOf("All games"));
        if (!first || !second) throw new Error("two rows");
        const pill = hadesPill(first);
        await userEvent.click(pill);
        expect(screen.getAllByRole("dialog")).toHaveLength(1);
        await userEvent.click(pill);
        expect(screen.queryByRole("dialog")).toBeNull();
        await userEvent.click(pill);
        await userEvent.click(within(second).getByRole("button", { name: words.row.moreName("Celeste") }));
        expect(screen.getAllByRole("dialog")).toHaveLength(1);
        expect(screen.getByRole("dialog", { name: words.picker.title("Celeste", true) })).toBeTruthy();
        expect(pill.getAttribute("aria-expanded")).toBe("false");
        expect(first.classList.contains("is-open")).toBe(false);
        expect(second.classList.contains("is-open")).toBe(true);
    });

    it("opens the picker without its statuses from More where the pill has them, with the lists and the footer", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const picker = readsAs(fake, StandingKind.InCollection, "Playing", [LIST_ID]);
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        const more = within(first).getByRole("button", { name: words.row.moreName("Hades") });
        expect(more.getAttribute("aria-haspopup")).toBe("dialog");
        await userEvent.click(more);
        const part = screen.getByRole("dialog", { name: words.picker.title("Hades", true) });
        expect(within(part).queryAllByRole("radio"), "the pill has the status").toHaveLength(0);
        expect(within(part).getByRole("group", { name: words.picker.lists })).toBeTruthy();
        expect(
            within(part)
                .getAllByRole("checkbox")
                .map((box) => (box as HTMLInputElement).checked),
        ).toEqual([true, false]);
        expect(within(part).getByRole("button", { name: words.picker.newList })).toBeTruthy();
        expect(more.getAttribute("aria-expanded")).toBe("true");

        await userEvent.click(within(part).getByRole("checkbox", { name: /Favorites/ }));
        expect(picker.toggleList).toHaveBeenCalledWith("fav");
        expect(screen.getByRole("dialog"), "a tick leaves the picker open").toBeTruthy();
        await userEvent.click(within(part).getByRole("button", { name: words.picker.removeFromCollection }));
        expect(picker.removeFromCollection).toHaveBeenCalledTimes(1);
    });

    it("keeps the lists' room with their names while their ticks are read, and ticks nothing until then", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const picker = readsAs(fake, StandingKind.InCollection, "Playing", [], { listsKnown: false });
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        await userEvent.click(within(first).getByRole("button", { name: words.row.moreName("Hades") }));
        const part = screen.getByRole("dialog");
        const boxes = within(part).getAllByRole("checkbox");
        expect(boxes, "both lists are there").toHaveLength(2);
        expect(boxes.every((box) => (box as HTMLInputElement).disabled)).toBe(true);
        await userEvent.click(boxes[1] as HTMLElement);
        expect(picker.toggleList).not.toHaveBeenCalled();
        expect(
            within(part).getByRole("button", { name: words.picker.removeFromCollection }),
            "removal does not wait for the lists",
        ).toHaveProperty("disabled", false);
        act(() => picker.state.set(pickerView({ standing: StandingKind.InCollection, status: { name: "Playing" } })));
        expect((within(part).getAllByRole("checkbox")[0] as HTMLInputElement).disabled).toBe(false);
    });

    it("on the wishlist, has no pill, and More opens the whole picker with the note and Remove from wishlist", async () => {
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
            within(first).getByRole("button", { name: words.row.moreName("Hollow Knight: Silksong") }),
        );
        const whole = screen.getByRole("dialog");
        expect(within(whole).getByText(words.picker.wishlistNote)).toBeTruthy();
        expect(statusNames(whole)).toEqual(["Playing", "Completed", "Backlog", "Paused", "Dropped"]);
        expect(within(whole).getAllByRole("checkbox")).toHaveLength(2);
        await userEvent.click(within(whole).getByRole("radio", { name: /^Backlog/ }));
        expect(picker.pickStatus.mock.calls[0]?.[0]?.name).toBe("Backlog");
        expect(screen.getByRole("dialog"), "the whole picker stays open, as everywhere, until Done").toBeTruthy();
        await userEvent.click(within(whole).getByRole("button", { name: words.picker.removeFromWishlist }));
        expect(picker.removeFromWishlist).toHaveBeenCalledTimes(1);
    });

    it("on a list, starts the whole picker with Remove from the list, which works before the lists are read", async () => {
        const cards: Cards = [
            libraryCard(1, { title: "Hades", standing: StandingKind.InCollection, status: { name: "Completed" } }),
        ];
        const fake = listApp(libraryListView({ results: resultsOf(cards, LibrarySortKey.Added) }));
        await renderApp(`/lists/${LIST_ID}`, fake);
        const picker = readsAs(fake, StandingKind.InCollection, "Completed", [], { listsKnown: false });
        const [first] = dataRows(tableOf("Co-op nights"));
        if (!first) throw new Error("a row");
        expect(within(first).queryByRole("button", { name: /Status of/ }), "status is plain text here").toBeNull();
        await userEvent.click(within(first).getByRole("button", { name: words.row.moreName("Hades") }));
        const whole = screen.getByRole("dialog");
        const remove = within(whole).getByRole("button", { name: words.picker.removeFromList("Co-op nights") });
        expect(whole.querySelector("button, input"), "it comes first").toBe(remove);
        expect(statusNames(whole)).toHaveLength(5);
        expect((within(whole).getByRole("radio", { name: /^Completed/ }) as HTMLInputElement).checked).toBe(true);
        await userEvent.click(remove);
        expect(picker.removeFromList).toHaveBeenCalledWith(LIST_ID);
        expect(picker.toggleList, "not a tick, which waits for the lists").not.toHaveBeenCalled();
        expect(screen.queryByRole("dialog")).toBeNull();
    });

    it("on a list, leaves out Remove from the list once it is read that the game is off it", async () => {
        const fake = listApp(libraryListView());
        await renderApp(`/lists/${LIST_ID}`, fake);
        readsAs(fake, StandingKind.NotInLibrary, null);
        const [first] = dataRows(tableOf("Co-op nights"));
        if (!first) throw new Error("a row");
        await userEvent.click(within(first).getByRole("button", { name: /^More actions for/ }));
        const whole = screen.getByRole("dialog");
        expect(within(whole).queryByRole("button", { name: /^Remove from Co-op nights/ })).toBeNull();
        expect(within(whole).queryByRole("button", { name: words.picker.removeFromCollection })).toBeNull();
        expect(within(whole).getByText(words.picker.saved)).toBeTruthy();
    });

    it("says when the game could not be read, with Try again in the picker", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const picker = readsAs(fake, StandingKind.InCollection, "Playing");
        picker.open.mockImplementation(() => picker.state.set(pickerView({ kind: PickerKind.Failed })));
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        await userEvent.click(within(first).getByRole("button", { name: words.row.moreName("Hades") }));
        const whole = screen.getByRole("dialog");
        expect(within(whole).getByRole("alert").textContent).toContain(words.picker.failed);
        await userEvent.click(within(whole).getByRole("button", { name: words.picker.retry }));
        expect(picker.retry).toHaveBeenCalledTimes(1);
    });

    it("starts reading the game when the pointer rests on a button or the focus reaches it, and not in passing", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const picker = fake.libraries[0]?.picker;
        const [first] = dataRows(tableOf("All games"));
        if (!first || !picker) throw new Error("a row");
        vi.useFakeTimers({ toFake: ["setTimeout", "clearTimeout"] });
        try {
            const more = within(first).getByRole("button", { name: words.row.moreName("Hades") });
            fireEvent.pointerEnter(more);
            fireEvent.pointerLeave(more);
            act(() => vi.advanceTimersByTime(200));
            expect(picker.prefetch, "a pointer passing by reads nothing").not.toHaveBeenCalled();
            fireEvent.pointerEnter(more);
            act(() => vi.advanceTimersByTime(80));
            expect(picker.prefetch).toHaveBeenCalledWith(1);
            act(() => hadesPill(first).focus());
            expect(picker.prefetch).toHaveBeenCalledTimes(2);
        } finally {
            vi.useRealTimers();
        }
    });

    it("hangs the pill's part 6px under it, lined up on the left, More's on the right, and opens upward near the bottom", async () => {
        vi.spyOn(HTMLElement.prototype, "offsetWidth", "get").mockReturnValue(340);
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        readsAs(fake, StandingKind.InCollection, "Completed");
        const [first, second] = dataRows(tableOf("All games"));
        if (!first || !second) throw new Error("two rows");
        const pill = within(second).getByRole("button", { name: words.table.pillName("Celeste", "Completed") });
        const more = within(second).getByRole("button", { name: words.row.moreName("Celeste") });
        const firstPill = hadesPill(first);
        vi.spyOn(pill, "getBoundingClientRect").mockReturnValue(rect(400, 500) as DOMRect);
        vi.spyOn(more, "getBoundingClientRect").mockReturnValue(rect(400, 900) as DOMRect);
        vi.spyOn(firstPill, "getBoundingClientRect").mockReturnValue(rect(700, 500) as DOMRect);
        await userEvent.click(pill);
        let shown = screen.getByRole("dialog");
        // The pill's bottom is 36 under its top, and six pixels of gap.
        expect(shown.style.top).toBe("442px");
        expect(shown.style.left).toBe("500px");
        await userEvent.keyboard("{Escape}");
        await userEvent.click(more);
        shown = screen.getByRole("dialog");
        expect(shown.style.top).toBe("442px");
        expect(shown.style.left, "right edges lined up: 1018 less 340").toBe("678px");
        await userEvent.keyboard("{Escape}");
        await userEvent.click(firstPill);
        shown = screen.getByRole("dialog");
        // 300 tall, and 150 under the button: it opens upward, its bottom 6 above the pill's top.
        expect(shown.style.top).toBe("394px");
        expect(shown.style.maxHeight).toBe("");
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

    it("shows on a touch screen at a computer's width, and opens its picker there", async () => {
        media.precisePointer = false;
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        await userEvent.click(hadesPill(first));
        expect(fake.libraries[0]?.picker.open.mock.calls[0]?.[0]).toBe(1);
        expect(screen.getByRole("dialog")).toBeTruthy();
    });

    it("gives way to the picker's sheet, for the same game, when the window turns into a phone's", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        await userEvent.click(hadesPill(first));
        act(() => media.set({ desktop: false }));
        expect(document.querySelector(".bd-picker--row")).toBeNull();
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
        expect(screen.getAllByRole("button", { name: words.row.moreName("Hades") })).toHaveLength(1);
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

    it("fill the library's own grid with twelve covers, each with the design's two lines, when the view is the grid", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: loading }), LibraryViewKind.Grid));
        // The library's grid, the one the games come in, so the columns and gaps do not change when they arrive.
        const grid = document.querySelector("ul.bd-lib-grid") as HTMLElement;
        expect(grid.getAttribute("aria-hidden")).toBe("true");
        const cards = grid.querySelectorAll(":scope > .bd-lib-grid__item > .bd-lib-skel-card");
        expect(cards).toHaveLength(12);
        expect(
            cards[0]?.querySelectorAll(".bd-lib-skel--card-cover, .bd-lib-skel--card-title, .bd-lib-skel--meta"),
        ).toHaveLength(3);
        expect(document.querySelector(".bd-lib-skel-row")).toBeNull();
    });

    it("hold the places of the next page's first games while it loads: six covers, or four rows", async () => {
        const more = { ...resultsOf(collection), more: MoreKind.Loading };
        await renderApp("/library", sectionApp(libraryView({ results: more }), LibraryViewKind.Grid));
        const grid = document.querySelector("ul.bd-lib-grid") as HTMLElement;
        expect(grid.querySelectorAll(":scope > [aria-hidden='true'] > .bd-lib-skel-card")).toHaveLength(6);
        cleanup();
        await renderApp("/library", sectionApp(libraryView({ results: more })));
        const table = tableOf("All games");
        expect(table.querySelectorAll("[role='row'][aria-hidden='true']")).toHaveLength(4);
        expect(within(table).getAllByRole("row").length, "the header and the two games, the placeholders hidden").toBe(
            3,
        );
    });

    it("leave no placeholders after the games once the next page has come", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) }), LibraryViewKind.Grid));
        expect(document.querySelector(".bd-lib-skel-card")).toBeNull();
    });
});
