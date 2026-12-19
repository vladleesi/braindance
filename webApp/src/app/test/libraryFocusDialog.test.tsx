// SPDX-License-Identifier: MPL-2.0

import { act, cleanup, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { LibrarySection } from "braindance";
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

// A window with no room for the popover turns it into a centred dialog, which is another Modal with its own focus
// return. Where that choice is made is out of scope here, so the placement hook says "no room" as soon as it can.
vi.mock("../components/library/usePopoverPlacement", async (importOriginal) => {
    const actual = await importOriginal<typeof import("../components/library/usePopoverPlacement")>();
    const { useEffect } = await import("react");
    return {
        ...actual,
        usePopoverPlacement: (...args: Parameters<typeof actual.usePopoverPlacement>) => {
            const placement = actual.usePopoverPlacement(...args);
            const onNeedsDialog = args[3].onNeedsDialog;
            useEffect(() => onNeedsDialog(), []);
            return placement;
        },
    };
});

function tableOf(name: string) {
    return screen.getByRole("table", { name });
}

beforeEach(() => {
    media.desktop = true;
    media.precisePointer = true;
});

afterEach(() => {
    cleanup();
    media.reset();
});

describe("Focus after the picker as a centred dialog closes (pitfall 18)", () => {
    it("goes to the same game's visible button in the table when the view changed under it", async () => {
        // The table's rows open their own menus, so the picker's dialog opens from a card of the grid here.
        const fake = sectionApp(libraryView({ results: resultsOf(collection) }), LibraryViewKind.Grid);
        await renderApp("/library", fake);
        const quick = screen.getByRole("button", { name: words.quickLabel("Hades") });
        await userEvent.click(quick);
        const dialog = await screen.findByRole("dialog");
        expect(dialog.classList.contains("bd-picker--dialog"), "the dialog variant").toBe(true);
        act(() => fake.libraryChoice.state.set(LibraryViewKind.List));
        expect(quick.isConnected, "the grid is gone").toBe(false);
        const [first] = within(tableOf("All games"))
            .getAllByRole("row")
            .filter((row) => within(row).queryAllByRole("columnheader").length === 0);
        if (!first) throw new Error("a row");
        const pill = within(first).getByRole("button", { name: words.table.pillName("Hades", "Playing") });
        // The fold hides the pill's cell, so a browser's focus() does nothing on it.
        (pill.closest('[role="cell"]') as HTMLElement).style.display = "none";
        await userEvent.keyboard("{Escape}");
        await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
        expect(document.activeElement).toBe(
            within(first).getByRole("button", { name: words.rowMenu.moreName("Hades") }),
        );
    });
});
