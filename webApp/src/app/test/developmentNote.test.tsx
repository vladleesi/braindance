// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The WebHome boards' note under the banner: the app is still being built, and the Android alpha is open. It can be
// closed, and it stays closed until the build's stage changes. The rules are in the phase 2 spec, P2.9 to P2.12.
import { act, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { LoadStatus } from "braindance";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createPreferences } from "../bridge/preferences";
import { developmentNoteStrings, developmentStage } from "../components/browse/developmentNoteStrings";
import { strings } from "../strings";
import { fakeApp, game, homeView, igdbCover, shelf } from "../testing/fakes";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

const KEY = "braindance.developmentNoteHidden";
const noteName = developmentNoteStrings.label;

/** Home with the browser's own storage behind its preferences, as the page has it, not a fake of it. */
async function showHome({ phone = false, stored }: { phone?: boolean; stored?: string } = {}) {
    media.desktop = !phone;
    if (stored !== undefined) window.localStorage.setItem(KEY, stored);
    const fake = fakeApp();
    fake.preferences = createPreferences();
    const view = await renderApp("/", fake);
    return { ...view, fake };
}

/**
 * Counts how often a subtree holding an aside is put into the page. React builds a subtree away from the page and then
 * inserts its root, so a note that was drawn and removed again would pass through one of these two calls.
 */
function countNoteInsertions(): () => number {
    let count = 0;
    for (const method of ["insertBefore", "appendChild"] as const) {
        const original = Node.prototype[method] as (this: Node, ...args: unknown[]) => Node;
        vi.spyOn(Node.prototype, method).mockImplementation(function (this: Node, ...args: unknown[]) {
            const node = args[0];
            if (node instanceof Element && (node.matches("aside") || node.querySelector("aside"))) count += 1;
            return original.apply(this, args);
        } as never);
    }
    return () => count;
}

const note = () => screen.queryByRole("complementary", { name: noteName });

beforeEach(() => window.localStorage.clear());
afterEach(() => vi.restoreAllMocks());

describe("The development note", () => {
    it("shows under the banner with BD, both messages, and the three ways on, as the board says", async () => {
        await showHome();
        const element = note();
        if (!element) throw new Error("no development note");
        expect(element.tagName).toBe("ASIDE");
        expect(within(element).getByText(developmentNoteStrings.tag)).toBeTruthy();
        expect(within(element).getByRole("heading", { level: 2, name: developmentNoteStrings.title })).toBeTruthy();
        expect(within(element).getByText(developmentNoteStrings.text)).toBeTruthy();
        expect(within(element).getByText(developmentNoteStrings.alphaStrap)).toBeTruthy();
        expect(
            within(element).getByRole("heading", { level: 3, name: developmentNoteStrings.alphaTitle }),
        ).toBeTruthy();
        expect(within(element).getByText(developmentNoteStrings.alphaText)).toBeTruthy();
        expect(within(element).getByRole("link", { name: developmentNoteStrings.roadmap }).getAttribute("href")).toBe(
            "/roadmap",
        );
        expect(within(element).getByRole("link", { name: strings.whatsNew }).getAttribute("href")).toBe("/changelog");
        const join = within(element).getByRole("link", { name: new RegExp(developmentNoteStrings.join) });
        expect(join.getAttribute("href")).toBe("https://discord.example");
        expect(join.getAttribute("target")).toBe("_blank");
        expect(join.getAttribute("rel")).toContain("noopener");
        const mascot = element.querySelector("img");
        expect(mascot?.getAttribute("alt"), "BD is decoration beside words").toBe("");
        expect(mascot?.getAttribute("src")).toContain("still");
        expect([mascot?.width, mascot?.height], "the box before the file loads").toEqual([112, 112]);
        expect(element.querySelectorAll("img")).toHaveLength(1);
    });

    it("keeps its alpha button an outline link inside the alpha block, which the stylesheet lays out", async () => {
        await showHome();
        const element = note() as HTMLElement;
        const join = within(element).getByRole("link", { name: new RegExp(developmentNoteStrings.join) });
        expect(join.classList.contains("bd-button--outline")).toBe(true);
        expect(join.classList.contains("bd-button--primary"), "the page's one sliced button is Explore games").toBe(
            false,
        );
        expect(join.classList.contains("bd-dev-note__join")).toBe(true);
        expect(join.closest(".bd-dev-note__alpha")?.parentElement).toBe(element);
        expect(element.querySelector(".bd-dev-note__alpha .bd-dev-note__strap")?.textContent).toBe(
            developmentNoteStrings.alphaStrap,
        );
    });

    it("sits right after the banner and before the first shelf, never inside a section", async () => {
        await showHome();
        const element = note();
        expect(element?.previousElementSibling?.matches(".bd-hero, .bd-hero-placeholder")).toBe(true);
        expect(element?.nextElementSibling?.matches("section")).toBe(true);
        expect(element?.closest("section")).toBeNull();
    });

    it("names its close button and its tooltip alike, and asks for the words the board has on phones", async () => {
        await showHome({ phone: true });
        const element = note();
        if (!element) throw new Error("no development note");
        const close = within(element).getByRole("button", { name: developmentNoteStrings.hide });
        expect(close.getAttribute("title")).toBe(developmentNoteStrings.hide);
        expect(within(element).getByText(developmentNoteStrings.textShort)).toBeTruthy();
        expect(within(element).getByText(developmentNoteStrings.alphaTextShort)).toBeTruthy();
        expect(within(element).queryByText(developmentNoteStrings.text)).toBeNull();
    });

    it("shows at once while Home loads, fails or is offline, and is not part of Home's loading line", async () => {
        const { fake } = await showHome();
        expect(note(), "while the sections load").toBeTruthy();
        const home = fake.homes[fake.homes.length - 1];
        act(() =>
            home?.state.set({
                ...homeView(LoadStatus.Failed),
                popular: shelf(LoadStatus.Failed),
                anticipated: shelf(LoadStatus.Failed),
            } as never),
        );
        expect(note(), "after every section failed").toBeTruthy();
        expect(screen.getAllByRole("complementary", { name: noteName })).toHaveLength(1);
    });

    it("keeps its place when the covers arrive, so nothing under it moves", async () => {
        const { fake } = await showHome();
        const before = note();
        act(() =>
            fake.homes[fake.homes.length - 1]?.state.set({
                ...homeView(LoadStatus.Ready),
                popular: shelf(LoadStatus.Ready, [game(1, "Alpha", null, null, igdbCover("c1"))]),
            } as never),
        );
        expect(note(), "the same element, not drawn again").toBe(before);
    });

    describe("closing it", () => {
        it("hides it at once and remembers the stage, and nothing else", async () => {
            await showHome();
            await userEvent.click(screen.getByRole("button", { name: developmentNoteStrings.hide }));
            expect(note()).toBeNull();
            expect(window.localStorage.getItem(KEY)).toBe(developmentStage);
            expect(Object.keys(window.localStorage)).toEqual([KEY]);
        });

        it("moves focus to the page's heading without scrolling", async () => {
            await showHome();
            const focus = vi.spyOn(HTMLElement.prototype, "focus");
            const close = screen.getByRole("button", { name: developmentNoteStrings.hide });
            close.focus();
            focus.mockClear();
            await userEvent.click(close);
            const heading = screen.getByRole("heading", { level: 1, name: strings.home.title });
            expect(document.activeElement).toBe(heading);
            const onHeading = focus.mock.instances.indexOf(heading);
            expect(focus.mock.calls[onHeading]?.[0]).toEqual({ preventScroll: true });
            expect(window.scrollTo).not.toHaveBeenCalled();
        });

        it("moves focus to the banner's heading too once the covers have arrived", async () => {
            const { fake } = await showHome();
            act(() =>
                fake.homes[fake.homes.length - 1]?.state.set({
                    ...homeView(LoadStatus.Ready),
                    popular: shelf(LoadStatus.Ready, [game(1, "Alpha", null, null, igdbCover("c1"))]),
                } as never),
            );
            await userEvent.click(screen.getByRole("button", { name: developmentNoteStrings.hide }));
            expect(document.activeElement).toBe(screen.getByRole("heading", { level: 1, name: strings.home.title }));
        });

        it("ends on the real heading when it was closed while the banner was still a placeholder", async () => {
            const { fake } = await showHome();
            expect(screen.getByRole("heading", { level: 1 }).classList.contains("bd-hero__title")).toBe(false);
            await userEvent.click(screen.getByRole("button", { name: developmentNoteStrings.hide }));
            act(() =>
                fake.homes[fake.homes.length - 1]?.state.set({
                    ...homeView(LoadStatus.Ready),
                    popular: shelf(LoadStatus.Ready, [game(1, "Alpha", null, null, igdbCover("c1"))]),
                } as never),
            );
            const heading = screen.getByRole("heading", { level: 1, name: strings.home.title });
            expect(heading.classList.contains("bd-hero__title")).toBe(true);
            expect(document.activeElement).toBe(heading);
        });

        it("does not take focus back from where someone moved it while the banner loaded", async () => {
            const { fake } = await showHome();
            await userEvent.click(screen.getByRole("button", { name: developmentNoteStrings.hide }));
            const field = document.createElement("input");
            document.body.append(field);
            field.focus();
            act(() =>
                fake.homes[fake.homes.length - 1]?.state.set({
                    ...homeView(LoadStatus.Ready),
                    popular: shelf(LoadStatus.Ready, [game(1, "Alpha", null, null, igdbCover("c1"))]),
                } as never),
            );
            expect(document.activeElement).toBe(field);
            field.remove();
        });

        it("closes by keyboard, with Space", async () => {
            await showHome();
            const close = screen.getByRole("button", { name: developmentNoteStrings.hide });
            close.focus();
            await userEvent.keyboard(" ");
            expect(note()).toBeNull();
            expect(document.activeElement).toBe(screen.getByRole("heading", { level: 1 }));
        });

        it("does nothing worse when pressed twice in one tick", async () => {
            await showHome();
            const close = screen.getByRole("button", { name: developmentNoteStrings.hide });
            act(() => {
                close.click();
                close.click();
            });
            expect(note()).toBeNull();
            expect(window.localStorage.getItem(KEY)).toBe(developmentStage);
        });

        it("keeps the whole page where it is: no other section is added, removed or reordered", async () => {
            await showHome();
            const page = note()?.parentElement;
            const others = [...(page?.children ?? [])].filter((child) => child !== note());
            await userEvent.click(screen.getByRole("button", { name: developmentNoteStrings.hide }));
            expect([...(page?.children ?? [])]).toEqual(others);
        });
    });

    describe("on the next visit", () => {
        it("stays closed from the first frame: the note is never put into the page, even briefly", async () => {
            window.localStorage.setItem(KEY, developmentStage);
            const insertions = countNoteInsertions();
            await showHome();
            expect(insertions(), "drawn once and removed would flash").toBe(0);
            expect(note()).toBeNull();
        });

        it("counts an insertion when the note is open, so the probe above can see one", async () => {
            const insertions = countNoteInsertions();
            await showHome();
            expect(insertions()).toBeGreaterThan(0);
        });

        it("comes back after a reload when the stored word is not this build's stage", async () => {
            for (const stored of ["ios-beta", "", "true", "<script>", "android alpha", "x".repeat(40)]) {
                window.localStorage.clear();
                const { unmount } = await showHome({ stored });
                expect(note(), `stored ${JSON.stringify(stored)}`).toBeTruthy();
                unmount();
            }
        });

        it("shows again once, with a new stage's words, and closing it replaces the old word", async () => {
            const { unmount } = await showHome({ stored: "ios-beta" });
            expect(note()).toBeTruthy();
            await userEvent.click(screen.getByRole("button", { name: developmentNoteStrings.hide }));
            expect(window.localStorage.getItem(KEY)).toBe(developmentStage);
            unmount();
            await showHome();
            expect(note()).toBeNull();
        });

        it("is shown again after a reload when the browser refused to remember", async () => {
            vi.spyOn(Storage.prototype, "setItem").mockImplementation(() => {
                throw new DOMException("blocked", "SecurityError");
            });
            const { unmount } = await showHome();
            await userEvent.click(screen.getByRole("button", { name: developmentNoteStrings.hide }));
            expect(note(), "closed for the page").toBeNull();
            unmount();
            vi.restoreAllMocks();
            await showHome();
            expect(note(), "a reload brings it back").toBeTruthy();
        });

        it("copes with a store that cannot even be read", async () => {
            vi.spyOn(Storage.prototype, "getItem").mockImplementation(() => {
                throw new DOMException("blocked", "SecurityError");
            });
            await showHome();
            expect(note()).toBeTruthy();
            await userEvent.click(screen.getByRole("button", { name: developmentNoteStrings.hide }));
            expect(note()).toBeNull();
        });

        it("copes with a full store, closing it for the page and writing nothing", async () => {
            vi.spyOn(Storage.prototype, "setItem").mockImplementation(() => {
                throw new DOMException("full", "QuotaExceededError");
            });
            await showHome();
            await userEvent.click(screen.getByRole("button", { name: developmentNoteStrings.hide }));
            expect(note()).toBeNull();
            expect(Object.keys(window.localStorage)).toEqual([]);
        });
    });

    describe("in two tabs", () => {
        it("leaves a tab that is already open as it is, as the theme does, until it loads again", async () => {
            await showHome();
            // The other tab closes the note: it writes the same key.
            createPreferences().developmentNote.hide(developmentStage);
            act(() => {
                window.dispatchEvent(new StorageEvent("storage", { key: KEY, newValue: developmentStage }));
            });
            expect(note(), "no live sync").toBeTruthy();
            await userEvent.click(screen.getByRole("button", { name: developmentNoteStrings.hide }));
            expect(note(), "its own close still works").toBeNull();
        });

        it("starts closed in a tab opened after the other tab closed it", async () => {
            createPreferences().developmentNote.hide(developmentStage);
            await showHome();
            expect(note()).toBeNull();
        });
    });

    describe("while signing in or out, or on another device", () => {
        it("does not change when the account changes", async () => {
            const { fake } = await showHome();
            act(() => fake.session.set({ ...fake.session.get(), signedIn: true, label: "Ann" } as never));
            expect(note(), "shown stays shown").toBeTruthy();
            await userEvent.click(screen.getByRole("button", { name: developmentNoteStrings.hide }));
            act(() => fake.session.set({ ...fake.session.get(), signedIn: false, label: null } as never));
            expect(note(), "hidden stays hidden").toBeNull();
            expect(Object.keys(window.localStorage), "nothing about the account is kept").toEqual([KEY]);
        });
    });
});
