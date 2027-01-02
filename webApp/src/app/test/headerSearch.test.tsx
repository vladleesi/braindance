// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, fireEvent, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { SearchPhase } from "braindance";
import { describe, expect, it } from "vitest";
import { preloadPage } from "../router/pages";
import { strings } from "../strings";
import { type FakeApp, fakeApp, searchView } from "../testing/fakes";
import { media } from "../testing/media";
import { findPage, nextPopState, renderApp } from "../testing/render";

// The state table of the header's search. W is a window of 1024 px or more, where the field is always there. Under
// 1024 px: C0 is closed (a round button), C1 open and empty, C2 open with text, and R open on Discover's results.

const field = () => screen.queryByRole("searchbox", { name: strings.searchPlaceholder }) as HTMLInputElement | null;
const findButton = () => screen.queryByRole("button", { name: strings.searchPlaceholder });
const mainNav = () => screen.queryByRole("navigation", { name: strings.mainNavigation });
// Discover's own empty state has a "Clear search" button too, so the header's buttons are found within the banner.
const inHeader = () => within(screen.getByRole("banner"));
const closeButton = () => inHeader().queryByRole("button", { name: strings.discover.closeSearch });
const clearButton = () => inHeader().queryByRole("button", { name: strings.searchClear });
const alphaTag = () => screen.queryByRole("link", { name: new RegExp(`^${strings.alphaLabel}`) });

/** Kotlin's search for [text] in [phase], with one result when it has any. */
const searched = (text: string, phase: SearchPhase) => searchView(text, phase);

async function renderCompact(path = "/", fake: FakeApp = fakeApp()) {
    media.compactHeader = true;
    return renderApp(path, fake);
}

/** The compact header with its field open and empty: C1. */
async function openField(path = "/", fake: FakeApp = fakeApp()) {
    const rendered = await renderCompact(path, fake);
    await userEvent.click(findButton() as HTMLElement);
    return rendered;
}

/** The compact header on Discover with results showing: R. */
async function showResults(fake: FakeApp = fakeApp()) {
    fake.search.set(searched("blade", SearchPhase.Results));
    const rendered = await renderCompact("/discover", fake);
    return { ...rendered, fake };
}

/** As Kotlin does: a search that is submitted starts loading its text. */
function submitStartsLoading(fake: FakeApp) {
    fake.searchCalls.submit.mockImplementation(() =>
        fake.search.set(searched(fake.search.get().text, SearchPhase.Loading)),
    );
}

describe("The compact header's search, closed (C0)", () => {
    it("is a round button named Search games in place of the field, before the bell, with all five links", async () => {
        await renderCompact();
        const button = findButton() as HTMLElement;
        expect(button.getAttribute("aria-expanded")).toBe("false");
        expect(field()).toBeNull();
        const links = within(mainNav() as HTMLElement).getAllByRole("link");
        expect(links.map((link) => link.textContent)).toEqual(Object.values(strings.navigation));
        const bell = screen.getByRole("button", { name: strings.notifications });
        expect(button.compareDocumentPosition(bell) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
        expect(alphaTag()).toBeTruthy();
    });

    it("keeps the wide header's field when the window is 1024 px or more, and no round button", async () => {
        await renderApp("/");
        expect(field()).toBeTruthy();
        expect(findButton()).toBeNull();
    });

    it("opens from the button as C1 with focus in the field, and the links, tag and button give way", async () => {
        await renderCompact();
        await userEvent.click(findButton() as HTMLElement);
        expect(document.activeElement).toBe(field());
        expect(field()?.value).toBe("");
        expect(mainNav()).toBeNull();
        expect(alphaTag()).toBeNull();
        expect(findButton()).toBeNull();
        expect(closeButton()).toBeTruthy();
        expect(clearButton()).toBeNull();
    });

    it("opens as C2 when the shared search holds text", async () => {
        const fake = fakeApp();
        fake.search.set(searchView("zelda"));
        await renderCompact("/", fake);
        await userEvent.click(findButton() as HTMLElement);
        expect(field()?.value).toBe("zelda");
        expect(clearButton()).toBeTruthy();
        expect(closeButton()).toBeNull();
    });

    it("takes / as the button does, and the first letter typed after it lands in the field", async () => {
        await renderCompact();
        await userEvent.keyboard("/wit");
        expect(document.activeElement).toBe(field());
        expect(field()?.value).toBe("wit");
    });

    it("takes Ctrl+K and ⌘K by opening, focusing and selecting the stored text", async () => {
        for (const modifier of [{ ctrlKey: true }, { metaKey: true }]) {
            const fake = fakeApp();
            fake.search.set(searchView("zelda"));
            const { unmount } = await renderCompact("/", fake);
            const notCancelled = fireEvent.keyDown(document.body, { key: "k", ...modifier });
            expect(notCancelled).toBe(false);
            expect(document.activeElement).toBe(field());
            expect([field()?.selectionStart, field()?.selectionEnd]).toEqual([0, 5]);
            unmount();
        }
    });
});

describe("The compact header's search, open (C1, C2)", () => {
    it("takes / as focus, and Ctrl+K as focus with the text selected, once focus is elsewhere in C2", async () => {
        const fake = fakeApp();
        fake.search.set(searchView("zelda"));
        await openField("/", fake);
        await userEvent.click(document.body);
        expect(field()).toBeTruthy();
        await userEvent.keyboard("/");
        expect(document.activeElement).toBe(field());
        expect(field()?.value).toBe("zelda");
        await userEvent.click(document.body);
        fireEvent.keyDown(document.body, { key: "k", ctrlKey: true });
        expect(document.activeElement).toBe(field());
        expect([field()?.selectionStart, field()?.selectionEnd]).toEqual([0, 5]);
    });

    it("goes to C2 when text is typed, and back to C1 when it is emptied", async () => {
        const fake = fakeApp();
        await openField("/", fake);
        await userEvent.type(field() as HTMLElement, "ab");
        expect(fake.searchCalls.setText).toHaveBeenLastCalledWith("ab");
        expect(clearButton()).toBeTruthy();
        await userEvent.keyboard("{Backspace}{Backspace}");
        expect(closeButton()).toBeTruthy();
        expect(clearButton()).toBeNull();
        expect(document.activeElement).toBe(field());
    });

    it("does nothing on Enter when empty: nothing is submitted and the field stays open on its page", async () => {
        const fake = fakeApp();
        await openField("/", fake);
        await userEvent.keyboard("{Enter}");
        expect(fake.searchCalls.submit).not.toHaveBeenCalled();
        expect(window.location.pathname).toBe("/");
        expect(field()).toBeTruthy();
    });

    it("submits on Enter with text, opens Discover, and stays open for the results (R)", async () => {
        const fake = fakeApp();
        submitStartsLoading(fake);
        await openField("/", fake);
        await userEvent.type(field() as HTMLElement, "blade{Enter}");
        expect(fake.searchCalls.submit).toHaveBeenCalledTimes(1);
        expect(window.location.pathname).toBe("/discover");
        expect(field()?.value).toBe("blade");
        expect(document.activeElement).toBe(field());
        expect(mainNav()).toBeNull();
    });

    it("keeps the same field open when Kotlin shows the results after the page has already changed", async () => {
        const fake = fakeApp();
        // Kotlin's flows deliver the new state a moment after the call, not in it.
        fake.searchCalls.submit.mockImplementation(() => {
            setTimeout(() => act(() => fake.search.set(searched("blade", SearchPhase.Loading))), 20);
        });
        const { router } = await openField("/", fake);
        const typed = field();
        await preloadPage(router.pageAt("/discover"));
        await userEvent.type(field() as HTMLElement, "blade{Enter}");
        await screen.findByRole("heading", { level: 1 });
        await act(() => new Promise((resolve) => setTimeout(resolve, 60)));
        expect(window.location.pathname).toBe("/discover");
        // The same field the whole time: it was never put away and brought back.
        expect(field()).toBe(typed);
        expect(field()?.value).toBe("blade");
        expect(mainNav()).toBeNull();
    });

    it("clears the text with its button and keeps focus, going from C2 to C1", async () => {
        const fake = fakeApp();
        await openField("/", fake);
        await userEvent.type(field() as HTMLElement, "ab");
        await userEvent.click(clearButton() as HTMLElement);
        expect(fake.searchCalls.setText).toHaveBeenLastCalledWith("");
        expect(field()?.value).toBe("");
        expect(document.activeElement).toBe(field());
        expect(closeButton()).toBeTruthy();
    });

    it("closes with its button once empty, as C0 with focus on the round button", async () => {
        await openField();
        await userEvent.click(closeButton() as HTMLElement);
        expect(field()).toBeNull();
        expect(document.activeElement).toBe(findButton());
        expect(mainNav()).toBeTruthy();
    });

    it("closes on Escape from C1, and from C2 after clearing the text, with focus on the round button", async () => {
        const fake = fakeApp();
        await openField("/", fake);
        await userEvent.keyboard("{Escape}");
        expect(field()).toBeNull();
        expect(document.activeElement).toBe(findButton());

        await userEvent.click(findButton() as HTMLElement);
        await userEvent.type(field() as HTMLElement, "ab");
        await userEvent.keyboard("{Escape}");
        expect(fake.searchCalls.setText).toHaveBeenLastCalledWith("");
        expect(field()).toBeNull();
        expect(document.activeElement).toBe(findButton());
    });

    it("closes when focus leaves an empty field, and does not pull focus back", async () => {
        await openField();
        const other = document.createElement("button");
        document.body.append(other);
        act(() => other.focus());
        expect(field()).toBeNull();
        expect(document.activeElement).toBe(other);
        other.remove();
    });

    it("stays open with text when focus leaves, and a press on its own buttons is not leaving", async () => {
        await openField();
        await userEvent.type(field() as HTMLElement, "ab");
        await userEvent.click(document.body);
        expect(field()?.value).toBe("ab");

        await userEvent.click(field() as HTMLElement);
        await userEvent.click(clearButton() as HTMLElement);
        expect(document.activeElement).toBe(field());
        // Tabbing to the Close button is within the field too.
        await userEvent.tab();
        expect(document.activeElement).toBe(closeButton());
        expect(field()).toBeTruthy();
    });

    it("keeps the hidden links out of the tab order: skip link, logo, field, Clear, bell, account", async () => {
        const fake = fakeApp();
        fake.search.set(searchView("zelda"));
        await openField("/", fake);
        const skip = screen.getByRole("link", { name: strings.skipToContent });
        skip.focus();
        const order: string[] = [];
        for (let step = 0; step < 6; step++) {
            const element = document.activeElement as HTMLElement;
            order.push(element.getAttribute("aria-label") ?? element.textContent ?? "");
            await userEvent.tab();
        }
        expect(order).toEqual([
            strings.skipToContent,
            strings.homeLink,
            strings.searchPlaceholder,
            strings.searchClear,
            strings.notifications,
            strings.account,
        ]);
    });
});

describe("The compact header's search on Discover's results (R)", () => {
    it("is open whenever the page shows results, with the field's text", async () => {
        await showResults();
        expect(field()?.value).toBe("blade");
        expect(clearButton()).toBeTruthy();
        expect(mainNav()).toBeNull();
    });

    it("stays open when the search settles or fails, and clears with its button into C1 with focus", async () => {
        const { fake } = await showResults();
        act(() => fake.search.set(searched("blade", SearchPhase.Failed)));
        expect(field()).toBeTruthy();
        act(() => fake.search.set(searched("blade", SearchPhase.Empty)));
        expect(field()).toBeTruthy();
        await userEvent.click(clearButton() as HTMLElement);
        expect(field()?.value).toBe("");
        expect(document.activeElement).toBe(field());
        expect(closeButton()).toBeTruthy();
    });

    it("closes on Escape after clearing, with focus on the round button", async () => {
        const { fake } = await showResults();
        await userEvent.click(field() as HTMLElement);
        await userEvent.keyboard("{Escape}");
        expect(fake.searchCalls.setText).toHaveBeenLastCalledWith("");
        expect(field()).toBeNull();
        expect(document.activeElement).toBe(findButton());
    });

    it("stays open when focus leaves", async () => {
        await showResults();
        await userEvent.click(field() as HTMLElement);
        await userEvent.click(document.body);
        expect(field()).toBeTruthy();
    });

    it("goes to C1 and not C0 when typing empties the field", async () => {
        const fake = fakeApp();
        fake.searchCalls.setText.mockImplementation((text: string) =>
            fake.search.set(text ? searched(text, SearchPhase.Results) : searchView("")),
        );
        await showResults(fake);
        await userEvent.clear(field() as HTMLElement);
        expect(field()?.value).toBe("");
        expect(closeButton()).toBeTruthy();
        expect(document.activeElement).toBe(field());
    });
});

describe("A page change under the compact header", () => {
    it("puts an empty field away", async () => {
        const { router } = await openField();
        act(() => router.navigate("/releases"));
        await findPage(strings.pages.Releases);
        expect(field()).toBeNull();
        expect(findButton()).toBeTruthy();
    });

    it("puts a field with text away and keeps its text", async () => {
        const fake = fakeApp();
        const { router } = await openField("/", fake);
        await userEvent.type(field() as HTMLElement, "ab");
        act(() => router.navigate("/releases"));
        await findPage(strings.pages.Releases);
        expect(field()).toBeNull();
        expect(fake.search.get().text).toBe("ab");
        await userEvent.click(findButton() as HTMLElement);
        expect(field()?.value).toBe("ab");
    });

    it("opens the field for a page that shows results, also on Back", async () => {
        const fake = fakeApp();
        const { router } = await renderCompact("/", fake);
        act(() => fake.search.set(searched("blade", SearchPhase.Results)));
        expect(field()).toBeNull();
        await preloadPage(router.pageAt("/discover"));
        act(() => router.navigate("/discover"));
        await screen.findByRole("heading", { level: 1 });
        expect(field()?.value).toBe("blade");
        act(() => router.navigate("/releases"));
        await findPage(strings.pages.Releases);
        // The search still holds results, but Releases does not show them.
        expect(field()).toBeNull();
        const back = nextPopState();
        act(() => window.history.back());
        await back;
        await screen.findByRole("searchbox", { name: strings.searchPlaceholder });
    });

    it("leaves the button alone when a search settles on another page", async () => {
        const fake = fakeApp();
        await renderCompact("/", fake);
        act(() => fake.search.set(searched("blade", SearchPhase.Loading)));
        act(() => fake.search.set(searched("blade", SearchPhase.Results)));
        expect(field()).toBeNull();
        expect(findButton()).toBeTruthy();
    });
});

describe("The window changing size under the header", () => {
    it("keeps the field and its focus when it grows to 1024 px or more, from C1 and from C2", async () => {
        await openField();
        act(() => media.set({ compactHeader: false }));
        expect(document.activeElement).toBe(field());
        expect(mainNav()).toBeTruthy();
        expect(findButton()).toBeNull();

        act(() => media.set({ compactHeader: true }));
        await userEvent.type(field() as HTMLElement, "ab");
        act(() => media.set({ compactHeader: false }));
        expect(document.activeElement).toBe(field());
        expect(field()?.value).toBe("ab");
    });

    it("forgets an open field on growing, so shrinking again starts at C0 unless the field has focus", async () => {
        await openField();
        act(() => media.set({ compactHeader: false }));
        (document.activeElement as HTMLElement).blur();
        act(() => media.set({ compactHeader: true }));
        expect(field()).toBeNull();
        expect(findButton()).toBeTruthy();
    });

    it("keeps a focused field open when it shrinks under 1024 px, with its text", async () => {
        await renderApp("/");
        await userEvent.type(field() as HTMLElement, "ab");
        act(() => media.set({ compactHeader: true }));
        expect(field()?.value).toBe("ab");
        expect(document.activeElement).toBe(field());
        expect(mainNav()).toBeNull();
    });

    it("closes an unfocused field when it shrinks, and keeps it open on a results page", async () => {
        const { unmount } = await renderApp("/");
        act(() => media.set({ compactHeader: true }));
        expect(field()).toBeNull();
        expect(findButton()).toBeTruthy();
        unmount();
        act(() => media.set({ compactHeader: false }));

        const fake = fakeApp();
        fake.search.set(searched("blade", SearchPhase.Results));
        await renderApp("/discover", fake);
        act(() => media.set({ compactHeader: true }));
        expect(field()?.value).toBe("blade");
    });

    it("keeps the text in the shared search under 600 px, where the phone header has its own field", async () => {
        const fake = fakeApp();
        fake.search.set(searchView("blade"));
        media.desktop = false;
        await renderApp("/", fake);
        expect(field()?.value).toBe("blade");
    });
});

describe("The wide header's search (W)", () => {
    it("takes / without selecting, and Ctrl+K with the text selected", async () => {
        const fake = fakeApp();
        fake.search.set(searchView("zelda"));
        await renderApp("/", fake);
        await userEvent.keyboard("/");
        expect(document.activeElement).toBe(field());
        expect(field()?.selectionStart).toBe(field()?.selectionEnd);
        (document.activeElement as HTMLElement).blur();
        fireEvent.keyDown(document.body, { key: "k", metaKey: true });
        expect([field()?.selectionStart, field()?.selectionEnd]).toEqual([0, 5]);
    });

    it("still goes to Discover on Enter with an empty field, and shows the key hint, not Close", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        expect(closeButton()).toBeNull();
        await userEvent.click(field() as HTMLElement);
        await userEvent.keyboard("{Enter}");
        expect(fake.searchCalls.submit).toHaveBeenCalledTimes(1);
        expect(window.location.pathname).toBe("/discover");
    });

    it("clears and keeps focus on its button, and clears and leaves on Escape", async () => {
        await renderApp("/");
        await userEvent.type(field() as HTMLElement, "ab");
        await userEvent.click(clearButton() as HTMLElement);
        expect(document.activeElement).toBe(field());
        await userEvent.type(field() as HTMLElement, "cd");
        await userEvent.keyboard("{Escape}");
        expect(field()?.value).toBe("");
        expect(document.activeElement).not.toBe(field());
        expect(field()).toBeTruthy();
    });

    it("stays when focus leaves it", async () => {
        await renderApp("/");
        await userEvent.click(field() as HTMLElement);
        await userEvent.click(document.body);
        expect(field()).toBeTruthy();
    });
});

describe("Focus leaving the field through its X", () => {
    it("puts an empty compact field away when Tab runs past Close search", async () => {
        await renderCompact("/");
        await userEvent.keyboard("/");
        expect(field()).toBeTruthy();
        await userEvent.tab();
        expect(document.activeElement).toBe(closeButton());
        await userEvent.tab();
        expect(field(), "focus left the whole field").toBeNull();
        expect(findButton()).toBeTruthy();
        expect(mainNav()).toBeTruthy();
    });

    it("keeps the field while focus moves between the input and its X", async () => {
        await openField();
        await userEvent.tab();
        await userEvent.tab({ shift: true });
        expect(document.activeElement).toBe(field());
        expect(field()).toBeTruthy();
    });

    it("gives C0 for a wide field whose focus left through Clear search before the window shrank", async () => {
        await renderApp("/");
        await userEvent.type(field() as HTMLElement, "ab");
        await userEvent.tab();
        expect(document.activeElement).toBe(clearButton());
        await userEvent.tab();
        act(() => media.set({ compactHeader: true }));
        expect(field()).toBeNull();
        expect(findButton()).toBeTruthy();
    });

    it("never lets a press on the X take the focus from the input", async () => {
        await openField();
        await userEvent.type(field() as HTMLElement, "ab");
        const notCancelled = fireEvent.mouseDown(clearButton() as HTMLElement);
        expect(notCancelled, "the press is cancelled, so the input keeps focus").toBe(false);
    });
});

describe("Discover's own Clear search", () => {
    it("puts the compact field away and gives the focus to the page's title", async () => {
        const fake = fakeApp();
        fake.search.set(searched("zzzz", SearchPhase.Empty));
        await renderCompact("/discover", fake);
        expect(field()?.value).toBe("zzzz");
        const clear = within(screen.getByRole("main")).getByRole("button", { name: strings.discover.clearSearch });
        clear.focus();
        await userEvent.click(clear);
        act(() => fake.search.set(searched("", SearchPhase.Idle)));
        expect(field()).toBeNull();
        expect(findButton()).toBeTruthy();
        expect(document.activeElement).toBe(screen.getByRole("heading", { level: 1 }));
    });

    // Phase 1 review: in the wide layout the pressed button left with the results, and the focus fell to the body.
    it("gives focus to the page's title in the wide layout too, where the header's field is always there", async () => {
        const fake = fakeApp();
        fake.search.set(searched("zzzz", SearchPhase.Empty));
        await renderApp("/discover", fake);
        const clear = within(screen.getByRole("main")).getByRole("button", { name: strings.discover.clearSearch });
        clear.focus();
        await userEvent.click(clear);
        expect(fake.searchCalls.clear).toHaveBeenCalledOnce();
        act(() => fake.search.set(searched("", SearchPhase.Idle)));
        expect(
            within(screen.getByRole("main")).queryByRole("button", { name: strings.discover.clearSearch }),
        ).toBeNull();
        expect(document.activeElement).toBe(screen.getByRole("heading", { level: 1 }));
    });

    it("leaves a field alone that has the focus when its own text is cleared", async () => {
        const fake = fakeApp();
        fake.search.set(searched("zzzz", SearchPhase.Empty));
        await renderCompact("/discover", fake);
        (field() as HTMLElement).focus();
        act(() => fake.search.set(searched("", SearchPhase.Idle)));
        expect(field()).toBeTruthy();
        expect(document.activeElement).toBe(field());
    });
});

describe("An input method's composition in the field", () => {
    it("does not search on the Enter that commits it", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        const input = field() as HTMLElement;
        await userEvent.type(input, "ab");
        fake.searchCalls.submit.mockClear();
        fireEvent.keyDown(input, { key: "Enter", isComposing: true });
        // Safari ends the composition before it reports the Enter that confirmed it, and only the key code still says so.
        fireEvent.keyDown(input, { key: "Enter", keyCode: 229 });
        expect(fake.searchCalls.submit).not.toHaveBeenCalled();
        fireEvent.keyDown(input, { key: "Enter" });
        expect(fake.searchCalls.submit).toHaveBeenCalledOnce();
    });

    it("neither clears nor closes the field on the Escape that cancels it", async () => {
        const fake = fakeApp();
        await openField("/", fake);
        const input = field() as HTMLElement;
        await userEvent.type(input, "ab");
        fake.searchCalls.setText.mockClear();
        fireEvent.keyDown(input, { key: "Escape", isComposing: true });
        expect(fake.searchCalls.setText).not.toHaveBeenCalled();
        expect(field()?.value).toBe("ab");
        expect(field()).toBeTruthy();
        fireEvent.keyDown(input, { key: "Escape" });
        expect(field()).toBeNull();
    });
});

describe("The search shortcuts while something else owns the keyboard", () => {
    it("do nothing while a dialog is open, wide or compact", async () => {
        for (const compactHeader of [false, true]) {
            media.compactHeader = compactHeader;
            const { unmount } = await renderApp("/");
            const dialog = document.createElement("div");
            dialog.setAttribute("role", "dialog");
            document.body.append(dialog);
            await userEvent.keyboard("/");
            expect(document.activeElement).not.toBe(field());
            const notCancelled = fireEvent.keyDown(document.body, { key: "k", ctrlKey: true });
            expect(notCancelled).toBe(true);
            expect(field() === null || document.activeElement !== field()).toBe(true);
            dialog.remove();
            unmount();
        }
    });

    it("do nothing in the minimal header, which has no search", async () => {
        for (const compactHeader of [false, true]) {
            media.compactHeader = compactHeader;
            const { unmount } = await renderApp("/sign-in");
            expect(field()).toBeNull();
            expect(findButton()).toBeNull();
            await userEvent.keyboard("/");
            const notCancelled = fireEvent.keyDown(document.body, { key: "k", ctrlKey: true });
            expect(notCancelled).toBe(true);
            expect(field()).toBeNull();
            unmount();
        }
    });
});
