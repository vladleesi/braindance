// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { cleanup, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { type BraindanceWeb, startBraindance, WebConfig } from "braindance";
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from "vitest";
import { createVisitCounting, type VisitCounting } from "../analytics/visitCounting";
import { createPreferences } from "../bridge/preferences";
import { savedDay, cookieBoxStrings as words } from "../components/cookies/cookieBoxStrings";
import { Router } from "../router/router";
import { strings } from "../strings";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

const ID = "G-E2E0000000";
const KEY = "braindance.analyticsChoice";
const today = () => new Date().toISOString().slice(0, 10);
const allowed = (on = today()) => `allow-${on}-2`;
const denied = (on = today()) => `deny-${on}-2`;

let kotlin: BraindanceWeb;
beforeAll(() => {
    kotlin = startBraindance(new WebConfig("", "", false, "0.41.0", null, false));
});

/** The page's counting over a real store and the compiled rules, with Google's part never loaded. */
function counting(stored: string | null = null): VisitCounting {
    if (stored) window.localStorage.setItem(KEY, stored);
    const page = createVisitCounting({
        measurementId: ID,
        analytics: {
            isAllowed: (word) => kotlin.analytics.isAllowed(word),
            answeredOn: (word) => kotlin.analytics.answeredOn(word),
            choiceToStore: (isAllowed) => kotlin.analytics.choiceToStore(isAllowed),
            page: (page) => kotlin.analytics.page(page),
            start: () => {},
            stop: () => {},
        },
        choice: createPreferences(new EventTarget()).analyticsChoice,
        pages: new Router({ resolve: () => null, canonicalPath: () => "/" }, window, "/"),
        entry: { search: "", referrer: "", ownOrigins: [] },
        origin: window.location.origin,
        load: () => new Promise(() => {}),
    });
    if (!page) throw new Error("counting is off");
    return page;
}

const askBox = () => screen.findByRole("dialog", { name: words.titleAsk });

describe("The cookie box", () => {
    // The box loads its code on first use. Loaded before, no test waits for it on a busy machine.
    beforeAll(() => vi.importActual("../components/cookies/CookieBox"));
    beforeEach(() => window.localStorage.clear());
    afterEach(() => cleanup());

    describe("in a build that does not count", () => {
        it("draws no box, no footer link, and no Settings row", async () => {
            await renderApp("/");
            expect(screen.queryByRole("dialog")).toBeNull();
            expect(screen.queryByRole("button", { name: strings.cookieSettings })).toBeNull();
            cleanup();
            media.desktop = false;
            await renderApp("/settings");
            expect(screen.queryByRole("button", { name: strings.cookieSettings })).toBeNull();
        });
    });

    describe("the first question", () => {
        it("appears after the first content as a dialog that is not modal, named by its title and described by its text", async () => {
            await renderApp("/", undefined, "/", counting());
            const dialog = await askBox();

            expect(dialog.getAttribute("aria-modal")).toBe("false");
            const description = document.getElementById(dialog.getAttribute("aria-describedby") ?? "");
            expect(description?.textContent).toBe(`${words.why} ${words.whyKeep}`);
            expect(within(dialog).getByRole("heading", { level: 2, name: words.titleAsk })).toBeTruthy();
            expect(within(dialog).getByText(words.strapAsk)).toBeTruthy();
        });

        it("has two answers of the same kind, No thanks first, and no close button", async () => {
            await renderApp("/", undefined, "/", counting());
            const dialog = await askBox();

            const buttons = within(dialog).getAllByRole("button");
            expect(buttons.map((button) => button.textContent)).toEqual([
                words.whatGetsStored,
                words.noThanks,
                words.allow,
            ]);
            const [no, yes] = [buttons[1], buttons[2]];
            expect(no?.className).toBe(yes?.className);
            expect(within(dialog).queryByRole("button", { name: words.close })).toBeNull();
            expect(
                within(dialog)
                    .getByRole("link", { name: new RegExp(words.privacyPolicy) })
                    .getAttribute("href"),
            ).toBe("https://example.com/privacy");
        });

        it("comes after the header and before the page in the document, so the keyboard reaches it early", async () => {
            await renderApp("/", undefined, "/", counting());
            const dialog = await askBox();

            const main = document.getElementById("main") as HTMLElement;
            const header = document.querySelector("header") as HTMLElement;
            expect(header.compareDocumentPosition(dialog) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
            expect(dialog.compareDocumentPosition(main) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
            const skip = screen.getByRole("link", { name: strings.skipToContent });
            expect(skip.compareDocumentPosition(dialog) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
        });

        it("never takes the focus, and leaving it alone, or pressing Escape, answers nothing", async () => {
            const user = userEvent.setup();
            const page = counting();
            await renderApp("/", undefined, "/", page);
            const dialog = await askBox();

            expect(dialog.contains(document.activeElement)).toBe(false);
            await user.keyboard("{Escape}");
            await user.tab();
            await user.click(document.body);

            expect(screen.getByRole("dialog")).toBe(dialog);
            expect(window.localStorage.getItem(KEY)).toBeNull();
            expect(page.view.get()).toMatchObject({ phase: "asking", box: "ask" });
        });

        it("stays while the visitor moves through the app, and shows on a page without a tab bar too", async () => {
            const page = counting();
            await renderApp("/", undefined, "/", page);
            await askBox();
            cleanup();
            media.desktop = false;
            await renderApp("/sign-in", undefined, "/", page);
            expect(await askBox()).toBeTruthy();
        });

        it("holds the screen's one BD while it asks: a still BD in the box, and a class on the page root", async () => {
            await renderApp("/", undefined, "/", counting());
            const dialog = await askBox();

            expect(dialog.querySelector(".bd-cookie__bd img.bd-mascot")).toBeTruthy();
            await waitFor(() =>
                expect(document.querySelector(".bd-app")?.classList.contains("bd-app--one-bd")).toBe(true),
            );
            await userEvent.setup().click(within(dialog).getByRole("button", { name: words.noThanks }));
            await waitFor(() => expect(document.querySelector(".bd-app--one-bd")).toBeNull());
        });

        it("opens What gets stored in place, with every line, and closes it again", async () => {
            const user = userEvent.setup();
            await renderApp("/", undefined, "/", counting());
            const dialog = await askBox();
            const toggle = within(dialog).getByRole("button", { name: words.whatGetsStored });
            expect(toggle.getAttribute("aria-expanded")).toBe("false");

            await user.click(toggle);

            expect(toggle.getAttribute("aria-expanded")).toBe("true");
            const details = document.getElementById(toggle.getAttribute("aria-controls") ?? "");
            expect(details).toBeTruthy();
            for (const text of [
                words.analyticsHeading,
                words.neededHeading,
                words.optional,
                words.alwaysOn,
                words.showsText,
                words.doesNotText,
                words.settingsText,
                words.signInText,
                words.thisAnswerText,
            ]) {
                expect(within(details as HTMLElement).getByText(text), text).toBeTruthy();
            }
            expect(details?.textContent).toContain("Kept up to 13 months.");
            expect(within(details as HTMLElement).getByText("_ga")).toBeTruthy();
            await user.click(toggle);
            expect(document.getElementById(toggle.getAttribute("aria-controls") ?? "")).toBeNull();
        });
    });

    describe("answering", () => {
        it("Allow stores the answer, closes the box, and says so with an Undo", async () => {
            const user = userEvent.setup();
            const page = counting();
            await renderApp("/", undefined, "/", page);
            const dialog = await askBox();

            await user.click(within(dialog).getByRole("button", { name: words.allow }));

            expect(window.localStorage.getItem(KEY)).toBe(allowed());
            expect(screen.queryByRole("dialog")).toBeNull();
            expect(page.view.get()).toMatchObject({ phase: "starting" });
            expect(await screen.findByText(words.thanksOn)).toBeTruthy();
            expect(screen.getByRole("button", { name: words.undo })).toBeTruthy();
        });

        it("Undo takes the answer back at once: the page is switched off and the answer is a No", async () => {
            const user = userEvent.setup();
            const page = counting();
            await renderApp("/", undefined, "/", page);
            await user.click(within(await askBox()).getByRole("button", { name: words.allow }));

            await user.click(await screen.findByRole("button", { name: words.undo }));

            expect(window.localStorage.getItem(KEY)).toBe(denied());
            expect(page.view.get()).toMatchObject({ phase: "stopped" });
            expect((window as unknown as Record<string, unknown>)[`ga-disable-${ID}`]).toBe(true);
        });

        it("No thanks stores the answer, closes the box, and says Analytics stays off, with no Undo", async () => {
            const user = userEvent.setup();
            await renderApp("/", undefined, "/", counting());

            await user.click(within(await askBox()).getByRole("button", { name: words.noThanks }));

            expect(window.localStorage.getItem(KEY)).toBe(denied());
            expect(screen.queryByRole("dialog")).toBeNull();
            expect(await screen.findByText(words.staysOff)).toBeTruthy();
            expect(screen.queryByRole("button", { name: words.undo })).toBeNull();
        });

        it("moves the focus to the page when it was in the box, and to nowhere else", async () => {
            const user = userEvent.setup();
            await renderApp("/", undefined, "/", counting());
            const dialog = await askBox();
            const no = within(dialog).getByRole("button", { name: words.noThanks });
            no.focus();

            await user.keyboard("{Enter}");

            await waitFor(() => expect(document.activeElement).toBe(document.getElementById("main")));
        });
    });

    describe("Cookie settings", () => {
        it("has its link in the footer's legal links right after the privacy policy", async () => {
            await renderApp("/", undefined, "/", counting(allowed()));
            const legal = screen.getByRole("navigation", { name: strings.footerLegal });
            const names = within(legal)
                .getAllByRole("link")
                .map((link) => link.textContent);
            expect(names[0]).toContain(strings.privacyPolicy);
            const labels = [...legal.children].map((child) => child.textContent ?? "");
            expect(labels[1]).toContain(strings.cookieSettings);
            expect(labels[0]).toContain(strings.privacyPolicy);
        });

        it("opens the saved Allow with its day, takes the focus, and shows Turn off and Keep on, no BD, and a Close button", async () => {
            const user = userEvent.setup();
            await renderApp("/", undefined, "/", counting(allowed("2026-12-11")));
            expect(screen.queryByRole("dialog")).toBeNull();

            await user.click(screen.getByRole("button", { name: strings.cookieSettings }));

            const dialog = await screen.findByRole("dialog", { name: words.titleOn });
            expect(within(dialog).getByText(words.allowedOn(savedDay("2026-12-11")))).toBeTruthy();
            expect(savedDay("2026-12-11")).toBe("Dec 11, 2026");
            expect(within(dialog).getByText(strings.cookieSettings)).toBeTruthy();
            expect(
                within(dialog)
                    .getAllByRole("button")
                    .map((button) => button.getAttribute("aria-label") ?? button.textContent),
            ).toEqual([words.close, words.whatGetsStored, words.turnOff, words.keepOn]);
            expect(dialog.querySelector("img")).toBeNull();
            await waitFor(() => expect(document.activeElement).toBe(dialog));
            expect(document.querySelector(".bd-app--one-bd")).toBeNull();
        });

        it("opens the saved No, with Keep off at the left and Allow analytics at the right", async () => {
            const user = userEvent.setup();
            await renderApp("/", undefined, "/", counting(denied("2026-12-11")));

            await user.click(screen.getByRole("button", { name: strings.cookieSettings }));

            const dialog = await screen.findByRole("dialog", { name: words.titleOff });
            expect(within(dialog).getByText(words.deniedOn("Dec 11, 2026"))).toBeTruthy();
            const buttons = within(dialog).getAllByRole("button");
            expect(buttons.slice(-2).map((button) => button.textContent)).toEqual([words.keepOff, words.allow]);
        });

        it("closes with its button or Escape, keeps the answer, and gives the focus back to the control that opened it", async () => {
            const user = userEvent.setup();
            const page = counting(allowed());
            await renderApp("/", undefined, "/", page);
            const opener = screen.getByRole("button", { name: strings.cookieSettings });

            for (const close of ["button", "escape"] as const) {
                opener.focus();
                await user.click(opener);
                const dialog = await screen.findByRole("dialog", { name: words.titleOn });
                await waitFor(() => expect(document.activeElement).toBe(dialog));
                if (close === "button") await user.click(within(dialog).getByRole("button", { name: words.close }));
                else await user.keyboard("{Escape}");

                await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
                expect(document.activeElement, close).toBe(opener);
                expect(window.localStorage.getItem(KEY), close).toBe(allowed());
            }
        });

        it("turns analytics off from the saved Allow: a No, the toast, and the focus back to the opener", async () => {
            const user = userEvent.setup();
            const page = counting(allowed());
            await renderApp("/", undefined, "/", page);
            const opener = screen.getByRole("button", { name: strings.cookieSettings });
            await user.click(opener);

            await user.click(within(await screen.findByRole("dialog")).getByRole("button", { name: words.turnOff }));

            expect(window.localStorage.getItem(KEY)).toBe(denied());
            expect(page.view.get()).toMatchObject({ phase: "stopped", box: null });
            expect(await screen.findByText(words.staysOff)).toBeTruthy();
            await waitFor(() => expect(document.activeElement).toBe(opener));
        });

        it("turns analytics on from the saved No, with the same toast as the first question", async () => {
            const user = userEvent.setup();
            const page = counting(denied());
            await renderApp("/", undefined, "/", page);
            await user.click(screen.getByRole("button", { name: strings.cookieSettings }));

            await user.click(within(await screen.findByRole("dialog")).getByRole("button", { name: words.allow }));

            expect(window.localStorage.getItem(KEY)).toBe(allowed());
            expect(page.view.get()).toMatchObject({ phase: "starting" });
            expect(await screen.findByText(words.thanksOn)).toBeTruthy();
        });

        it("keeps the saved answer, as it was, with Keep off and with Keep on", async () => {
            const user = userEvent.setup();
            const off = counting(denied("2026-12-11"));
            await renderApp("/", undefined, "/", off);
            await user.click(screen.getByRole("button", { name: strings.cookieSettings }));
            await user.click(within(await screen.findByRole("dialog")).getByRole("button", { name: words.keepOff }));

            expect(window.localStorage.getItem(KEY), "Keep off is a No, never an Allow").toBe(denied());
            expect(off.view.get()).toMatchObject({ phase: "denied", box: null });
            expect(await screen.findByText(words.staysOff)).toBeTruthy();
            cleanup();
            window.localStorage.clear();

            const on = counting(allowed("2026-12-11"));
            await renderApp("/", undefined, "/", on);
            await user.click(screen.getByRole("button", { name: strings.cookieSettings }));
            await user.click(within(await screen.findByRole("dialog")).getByRole("button", { name: words.keepOn }));

            expect(window.localStorage.getItem(KEY), "Keep on is an Allow").toBe(allowed());
            expect(on.view.get().phase).toMatch(/starting|counting/);
        });

        it("does not close on Escape when it is the first question, which has no way out but an answer", async () => {
            const user = userEvent.setup();
            await renderApp("/", undefined, "/", counting());
            const dialog = await askBox();
            within(dialog).getByRole("button", { name: words.whatGetsStored }).focus();

            await user.keyboard("{Escape}");

            expect(screen.getByRole("dialog")).toBe(dialog);
        });

        it("takes the focus again when the link is pressed while the question is open", async () => {
            const user = userEvent.setup();
            await renderApp("/", undefined, "/", counting());
            const dialog = await askBox();

            await user.click(screen.getByRole("button", { name: strings.cookieSettings }));

            await waitFor(() => expect(document.activeElement).toBe(dialog));
        });
    });

    describe("on a phone", () => {
        beforeEach(() => {
            media.desktop = false;
        });

        it("has a Cookie settings row in the About group of Settings, after the privacy policy, that opens the box", async () => {
            const user = userEvent.setup();
            await renderApp("/settings", undefined, "/", counting(allowed()));
            const row = await screen.findByRole("button", { name: strings.cookieSettings });
            const privacy = screen.getByRole("link", { name: new RegExp(strings.privacyPolicy) });
            expect(privacy.compareDocumentPosition(row) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
            expect(row.closest(".bd-settings__list")).toBe(privacy.closest(".bd-settings__list"));
            expect(row.querySelector(".bd-settings__chevron")).toBeTruthy();

            await user.click(row);

            expect(await screen.findByRole("dialog", { name: words.titleOn })).toBeTruthy();
        });

        it("clears the tab bar when the page has one, and the edge when it has none", async () => {
            await renderApp("/", undefined, "/", counting());
            expect((await askBox()).classList.contains("bd-cookie--above-tabs")).toBe(true);
            cleanup();
            await renderApp("/sign-in", undefined, "/", counting());
            expect((await askBox()).classList.contains("bd-cookie--above-tabs")).toBe(false);
        });
    });

    describe("when its code does not load", () => {
        it("leaves the page working with counting off, and tries again the next time Cookie settings is pressed", async () => {
            vi.resetModules();
            const user = userEvent.setup();
            const page = counting(allowed());
            // The box's chunk is the one module that fails to load, once.
            vi.doMock("../components/cookies/CookieBox", () => {
                throw new Error("Failed to fetch dynamically imported module");
            });
            vi.spyOn(console, "error").mockImplementation(() => {});
            const { renderApp: renderWithFailingBox } = await import("../testing/render");
            await renderWithFailingBox("/", undefined, "/", page);

            await user.click(screen.getByRole("button", { name: strings.cookieSettings }));

            await waitFor(() => expect(page.view.get().requests).toBe(1));
            expect(screen.queryByRole("dialog")).toBeNull();
            expect(screen.getByRole("heading", { level: 1 })).toBeTruthy();
            vi.doUnmock("../components/cookies/CookieBox");
        });
    });
});
