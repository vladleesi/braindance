// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, fireEvent, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { ErrorKind, SearchPhase } from "braindance";
import { afterEach, describe, expect, it } from "vitest";
import { strings } from "../strings";
import { fakeApp, game, searchView } from "../testing/fakes";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

afterEach(() => {
    media.reset();
});

const discoverHeading = () => screen.getByRole("heading", { level: 1, name: strings.pages.Discover });
const resultsHeading = (query: string) =>
    screen.getByRole("heading", { level: 1, name: strings.discover.resultsFor(query) });

/** Every field on the page that holds the search text: the header's on a computer, the page's own on a phone. */
const fields = () => screen.getAllByRole("searchbox", { name: strings.searchPlaceholder }) as HTMLInputElement[];

/** The three ways out of the results, which draw their own words in each layout. */
const ways = {
    "the way back in the running head": () =>
        within(screen.getByRole("navigation", { name: strings.breadcrumb })).getByRole("link", {
            name: strings.navigation.discover,
        }),
    "Clear search in the empty panel": () =>
        within(document.querySelector(".bd-panel") as HTMLElement).getByRole("button", {
            name: strings.discover.clearSearch,
        }),
    "Close search in the phone's bar": () => screen.getByRole("button", { name: strings.discover.closeSearch }),
};

describe("Leaving the search results", () => {
    // Each case lists the ways the layout draws.
    const cases: Array<{ layout: string; desktop: boolean; leave: Array<keyof typeof ways> }> = [
        {
            layout: "on a computer",
            desktop: true,
            leave: ["the way back in the running head", "Clear search in the empty panel"],
        },
        {
            layout: "on a phone",
            desktop: false,
            leave: ["the way back in the running head", "Close search in the phone's bar"],
        },
    ];

    for (const { layout, desktop, leave } of cases) {
        for (const name of leave) {
            it(`puts focus on the h1, empties the field and adds no history entry from ${name} ${layout}`, async () => {
                media.desktop = desktop;
                const fake = fakeApp();
                await renderApp("/discover", fake);
                act(() => fake.search.set(searchView("zzzq", SearchPhase.Empty)));
                expect(resultsHeading("zzzq")).toBeTruthy();
                const length = window.history.length;

                await userEvent.click(ways[name]());

                expect(fake.searchCalls.clear).toHaveBeenCalledTimes(1);
                await waitFor(() => expect(document.activeElement).toBe(discoverHeading()));
                for (const field of fields()) expect(field.value).toBe("");
                expect(window.history.length).toBe(length);
                expect(window.location.pathname).toBe("/discover");
                // Only the link is a page change, so it alone starts the page again from the top.
                if (name === "the way back in the running head") expect(window.scrollTo).toHaveBeenCalledWith(0, 0);
            });
        }
    }

    it("keeps the results when the way back is opened in a new tab or window", async () => {
        const fake = fakeApp();
        await renderApp("/discover", fake);
        act(() => fake.search.set(searchView("zzzq", SearchPhase.Empty)));
        const link = ways["the way back in the running head"]();
        for (const modifier of [
            { ctrlKey: true },
            { metaKey: true },
            { shiftKey: true },
            { altKey: true },
            { button: 1 },
        ]) {
            fireEvent.click(link, modifier);
        }
        expect(fake.searchCalls.clear).not.toHaveBeenCalled();
        expect(resultsHeading("zzzq")).toBeTruthy();
        expect(link.getAttribute("href")).toBe("/discover");
    });

    it("leads from a search that failed and one that found games the same way", async () => {
        const fake = fakeApp();
        await renderApp("/discover", fake);
        for (const view of [
            searchView("the", SearchPhase.Results, [game(1)], { complete: true }),
            searchView("the", SearchPhase.Failed, [], { error: ErrorKind.Network }),
            searchView("the", SearchPhase.Loading),
        ]) {
            act(() => fake.search.set(view));
            expect(ways["the way back in the running head"]().getAttribute("href")).toBe("/discover");
        }
    });
});

describe("The phone's search field", () => {
    it("stays the same field from the first letter through every phase and back", async () => {
        media.desktop = false;
        const fake = fakeApp();
        await renderApp("/discover", fake);
        const field = screen.getByRole("searchbox", { name: strings.searchPlaceholder });
        await userEvent.type(field, "t");
        expect(document.activeElement).toBe(field);
        for (const view of [
            searchView("t", SearchPhase.Loading),
            searchView("t", SearchPhase.Results, [game(1)], { complete: true }),
            searchView("t", SearchPhase.Empty),
            searchView("t", SearchPhase.Failed, [], { error: ErrorKind.Server }),
            searchView("t", SearchPhase.Idle),
        ]) {
            act(() => fake.search.set(view));
            expect(screen.getByRole("searchbox", { name: strings.searchPlaceholder })).toBe(field);
            expect(document.activeElement).toBe(field);
        }
    });
});
