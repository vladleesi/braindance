// SPDX-License-Identifier: MPL-2.0

import { act, cleanup, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { LibrarySection, LoadStatus } from "braindance";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { LibraryViewKind } from "../bridge/preferences";
import { libraryStrings } from "../components/library/libraryStrings";
import { type FakeApp, fakeApp } from "../testing/fakes";
import { LibrarySortKey, libraryCard, libraryResults, libraryView } from "../testing/libraryFakes";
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

/**
 * What a row's button has open: its menu on a computer, or the picker's sheet on a phone. A menu that is open when the
 * layout turns into a phone's gives way to the sheet, for the same game.
 */
function shownPanel(): HTMLElement | null {
    return screen.queryByRole("menu") ?? screen.queryByRole("dialog");
}

async function panelShown(): Promise<HTMLElement> {
    await waitFor(() => expect(shownPanel()).not.toBeNull());
    return shownPanel() as HTMLElement;
}

beforeEach(() => {
    media.desktop = true;
    media.precisePointer = true;
});

afterEach(() => {
    cleanup();
    media.reset();
});

describe("Focus when the picker's button has left the page (pitfall 18)", () => {
    it("goes to the same game's button on a phone row when the table gives way to phone rows", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        const pill = within(first).getByRole("button", { name: words.table.pillName("Hades", "Playing") });
        await userEvent.click(pill);
        await panelShown();
        act(() => media.set({ desktop: false }));
        expect(pill.isConnected, "the table is gone").toBe(false);
        await userEvent.keyboard("{Escape}");
        await waitFor(() => expect(shownPanel()).toBeNull());
        const control = screen.getByRole("button", { name: words.rowMenu.moreName("Hades") });
        expect(document.activeElement).toBe(control);
    });

    it("goes to the table when a reload took the game's row away, and never to the body", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        await userEvent.click(within(first).getByRole("button", { name: words.table.pillName("Hades", "Playing") }));
        await panelShown();
        act(() => fake.libraries[0]?.state.set(libraryView({ results: resultsOf(collection.slice(1)) })));
        expect(screen.queryByRole("button", { name: words.table.pillName("Hades", "Playing") })).toBeNull();
        await userEvent.keyboard("{Escape}");
        await waitFor(() => expect(shownPanel()).toBeNull());
        expect(document.activeElement).toBe(tableOf("All games"));
    });

    it("goes to the list of cards in the grid, when a reload took the game's card away", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }), LibraryViewKind.Grid);
        await renderApp("/library", fake);
        await userEvent.click(screen.getByRole("button", { name: words.quickLabel("Hades") }));
        await screen.findByRole("dialog");
        act(() => fake.libraries[0]?.state.set(libraryView({ results: resultsOf(collection.slice(1)) })));
        await userEvent.keyboard("{Escape}");
        await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
        expect(document.activeElement).toBe(screen.getByRole("list", { name: "All games" }));
    });

    it("goes to the page's main area when there is no table or list left to take it", async () => {
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }));
        await renderApp("/library", fake);
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        await userEvent.click(within(first).getByRole("button", { name: words.table.pillName("Hades", "Playing") }));
        await panelShown();
        act(() => fake.libraries[0]?.state.set(libraryView({ results: libraryResults({ phase: LoadStatus.Empty }) })));
        await userEvent.keyboard("{Escape}");
        await waitFor(() => expect(shownPanel()).toBeNull());
        expect(document.activeElement).toBe(document.getElementById("main"));
    });

    it("still returns to the button that opened the picker while it is there", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        const more = within(first).getByRole("button", { name: words.rowMenu.moreName("Hades") });
        await userEvent.click(more);
        await panelShown();
        await userEvent.keyboard("{Escape}");
        await waitFor(() => expect(document.activeElement).toBe(more));
    });

    // jsdom lays nothing out, so a control the fold hides is hidden here the way the style sheet does it: its cell is
    // `display: none`. A browser's `focus()` does nothing on such a control, and jsdom's does, so the page has to look.
    const hide = (element: HTMLElement) => {
        (element.closest('[role="cell"]') as HTMLElement).style.display = "none";
    };

    it("goes to the same game's other button when the fold hides the pill that opened the picker", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        const pill = within(first).getByRole("button", { name: words.table.pillName("Hades", "Playing") });
        await userEvent.click(pill);
        await panelShown();
        hide(pill);
        await userEvent.keyboard("{Escape}");
        await waitFor(() => expect(shownPanel()).toBeNull());
        expect(document.activeElement).toBe(
            within(first).getByRole("button", { name: words.rowMenu.moreName("Hades") }),
        );
    });

    it("goes to the same game's visible button, not a hidden one that comes first, when the table folds under the sheet", async () => {
        media.desktop = false;
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        await userEvent.click(screen.getByRole("button", { name: words.rowMenu.moreName("Hades") }));
        await panelShown();
        act(() => media.set({ desktop: true }));
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        hide(within(first).getByRole("button", { name: words.table.pillName("Hades", "Playing") }));
        await userEvent.keyboard("{Escape}");
        await waitFor(() => expect(shownPanel()).toBeNull());
        expect(document.activeElement).toBe(
            within(first).getByRole("button", { name: words.rowMenu.moreName("Hades") }),
        );
    });

    it("treats an opener that is connected but not rendered as gone, for the dialog too", async () => {
        media.desktop = false;
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        const opener = screen.getByRole("button", { name: words.rowMenu.moreName("Hades") });
        await userEvent.click(opener);
        const dialog = await panelShown();
        opener.style.display = "none";
        // A browser's focus() does nothing on it, so the page must not rely on that: it does not try.
        const focus = vi.spyOn(opener, "focus");
        await userEvent.click(within(dialog).getByRole("button", { name: words.picker.done }));
        await waitFor(() => expect(shownPanel()).toBeNull());
        expect(focus).not.toHaveBeenCalled();
        expect(document.activeElement).toBe(screen.getByRole("list", { name: "All games" }));
    });

    it("skips a same-game button a finger cannot see, which is there at opacity 0, and goes to the list", async () => {
        const original = window.matchMedia;
        vi.stubGlobal("matchMedia", (query: string) =>
            query.includes("pointer: coarse") ? { ...original(query), matches: true } : original(query),
        );
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        await userEvent.click(within(first).getByRole("button", { name: words.table.pillName("Hades", "Playing") }));
        await panelShown();
        act(() => media.set({ desktop: false }));
        const phoneButton = screen.getByRole("button", { name: words.rowMenu.moreName("Hades") });
        phoneButton.style.opacity = "0";
        await userEvent.keyboard("{Escape}");
        await waitFor(() => expect(shownPanel()).toBeNull());
        expect(document.activeElement).toBe(screen.getByRole("list", { name: "All games" }));
    });

    it("goes on down the chain when a button will not take focus", async () => {
        await renderApp("/library", sectionApp(libraryView({ results: resultsOf(collection) })));
        const [first] = dataRows(tableOf("All games"));
        if (!first) throw new Error("a row");
        const pill = within(first).getByRole("button", { name: words.table.pillName("Hades", "Playing") });
        const more = within(first).getByRole("button", { name: words.rowMenu.moreName("Hades") });
        await userEvent.click(pill);
        await panelShown();
        hide(pill);
        vi.spyOn(more, "focus").mockImplementation(() => undefined);
        await userEvent.keyboard("{Escape}");
        await waitFor(() => expect(shownPanel()).toBeNull());
        expect(document.activeElement).toBe(tableOf("All games"));
    });

    it("gives focus back to the button that opened a list dialog, through Modal's own return", async () => {
        const fake = sectionApp(libraryView({}, LibrarySection.Lists), LibraryViewKind.Grid);
        await renderApp("/library/lists", fake);
        const opener = screen.getAllByRole("button", { name: words.newList })[0] as HTMLElement;
        await userEvent.click(opener);
        await screen.findByRole("dialog");
        await userEvent.keyboard("{Escape}");
        await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
        expect(document.activeElement).toBe(opener);
    });
});
