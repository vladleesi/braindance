// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, cleanup, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { DetailPhase } from "braindance";
import { describe, expect, it, vi } from "vitest";
import { libraryStrings } from "../components/library/libraryStrings";
import { strings } from "../strings";
import { type FakeApp, fakeApp, gamePage, gameView } from "../testing/fakes";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

const words = libraryStrings.hero;

/** Opens game 42 as the page [overrides] describe it, as one Kotlin had already loaded. */
async function openGame(overrides: Parameters<typeof gamePage>[1] = {}, name = "Phantom Blade Zero") {
    const fake: FakeApp = fakeApp();
    const open = fake.app.openGame;
    fake.app.openGame = vi.fn((id: number) => {
        const holder = open(id) as unknown as { state: { set(value: unknown): void } };
        holder.state.set(gameView(DetailPhase.Ready, gamePage(name, overrides)));
        return holder as never;
    }) as typeof fake.app.openGame;
    await renderApp("/games/42", fake);
    return fake;
}

describe("A game's hero", () => {
    describe("the date and developer", () => {
        it("shows them in one line and says them as a sentence to a screen reader", async () => {
            await openGame();
            const strap = document.querySelector(".bd-game-strap") as HTMLElement;
            const visible = strap.querySelector(".bd-game-strap__text") as HTMLElement;
            expect(visible.textContent).toBe("Oct 29, 2026 / S-Game");
            expect(visible.getAttribute("aria-hidden")).toBe("true");
            expect(strap.querySelector(".bd-visually-hidden")?.textContent).toBe(
                words.releasedDeveloped("Oct 29, 2026", "S-Game"),
            );
        });

        it("shows a date alone, a developer alone, and no line at all for neither", async () => {
            await openGame({ developer: null });
            expect(document.querySelector(".bd-game-strap__text")?.textContent).toBe("Oct 29, 2026");
            expect(document.querySelector(".bd-game-strap .bd-visually-hidden")?.textContent).toBe(
                words.released("Oct 29, 2026"),
            );
            cleanup();
            await openGame({ releaseDate: null });
            expect(document.querySelector(".bd-game-strap__text")?.textContent).toBe("S-Game");
            expect(document.querySelector(".bd-game-strap .bd-visually-hidden")?.textContent).toBe(
                words.developedBy("S-Game"),
            );
            cleanup();
            await openGame({ releaseDate: null, developer: null });
            expect(document.querySelector(".bd-game-strap")).toBeNull();
        });
    });

    describe("the title", () => {
        it("keeps the whole name for the tooltip and steps down past forty characters", async () => {
            const long = "The Lord of the Rings: The Battle for Middle-earth II - The Rise of the Witch-king";
            await openGame({}, long);
            const heading = screen.getByRole("heading", { level: 1, name: long });
            expect(heading.title).toBe(long);
            expect(heading.className).toContain("bd-game-title--long");
        });

        it("steps down at the forty-first character, not before and not long after", async () => {
            await openGame({}, "x".repeat(41));
            expect(screen.getByRole("heading", { level: 1 }).className).toContain("bd-game-title--long");
        });

        it("keeps the usual size for a name of forty characters or fewer", async () => {
            await openGame({}, "x".repeat(40));
            expect(screen.getByRole("heading", { level: 1 }).className).not.toContain("bd-game-title--long");
        });
    });

    describe("the trail", () => {
        it("sits above the title without the game's own name, which stays for screen readers as the current page", async () => {
            await openGame();
            const trail = screen.getByRole("navigation", { name: strings.breadcrumb });
            expect(within(trail).getByRole("link", { name: strings.navigation.home })).toBeTruthy();
            const current = trail.querySelector('[aria-current="page"]') as HTMLElement;
            expect(current.textContent).toBe("Phantom Blade Zero");
            expect(current.className).toContain("bd-visually-hidden");
            // No slash is left hanging after the last visible link.
            expect(trail.querySelectorAll(".bd-breadcrumb__separator")).toHaveLength(0);
            expect(document.querySelector(".bd-game-hero__headline")?.contains(trail)).toBe(true);
        });

        it("is left out on a phone, which has Back in the top bar", async () => {
            media.desktop = false;
            await openGame();
            expect(screen.queryByRole("navigation", { name: strings.breadcrumb })).toBeNull();
            expect(screen.getByRole("link", { name: strings.back })).toBeTruthy();
        });
    });

    describe("the platforms", () => {
        const many = ["PC", "PlayStation 5", "Xbox Series X|S", "PlayStation 4", "Xbox One"];

        it("shows three by name after a visually hidden label, then +2 more, which opens the rest in place", async () => {
            await openGame({ platformNames: many });
            const line = document.querySelector(".bd-game-platforms") as HTMLElement;
            expect(line.querySelector(".bd-visually-hidden")?.textContent).toBe(`${strings.detail.platforms}: `);
            expect(line.textContent).toContain("PC, PlayStation 5, Xbox Series X|S");
            expect(line.textContent).not.toContain("PlayStation 4");
            const more = within(line).getByRole("button", { name: words.morePlatforms(2) });
            expect(more.textContent).toBe(words.more(2));
            await userEvent.click(more);
            expect(line.textContent).toContain("PC, PlayStation 5, Xbox Series X|S, PlayStation 4, Xbox One");
            const less = within(line).getByRole("button", { name: words.less });
            expect(less.getAttribute("aria-expanded")).toBe("true");
            expect(document.activeElement).toBe(less);
        });

        it("starts closed again for another edition, even with the same names", async () => {
            const fake = await openGame({ platformNames: many });
            const line = () => document.querySelector(".bd-game-platforms") as HTMLElement;
            await userEvent.click(within(line()).getByRole("button", { name: words.morePlatforms(2) }));
            expect(line().textContent).toContain("Xbox One");
            act(() =>
                fake.games[0]?.state.set(
                    gameView(DetailPhase.Ready, gamePage("Phantom Blade Zero", { platformNames: many, releaseId: 43 })),
                ),
            );
            expect(line().textContent).not.toContain("Xbox One");
            expect(within(line()).getByRole("button", { name: words.morePlatforms(2) })).toBeTruthy();
        });

        it("shows three or fewer as plain text with no pill", async () => {
            await openGame({ platformNames: many.slice(0, 3) });
            expect(document.querySelector(".bd-game-platforms")?.querySelector("button")).toBeNull();
        });
    });

    describe("the tags", () => {
        it("draws a status such as Early access as an outline tag over the title, read as text", async () => {
            await openGame({
                badges: [{ kind: { name: "Status" }, status: { name: "EarlyAccess" }, score: null }],
            });
            const tag = document.querySelector(".bd-game-tags .bd-tag") as HTMLElement;
            expect(tag.className).toContain("bd-tag--outline");
            expect(tag.textContent).toBe(strings.game.badges.EarlyAccess);
            expect(tag.closest("[aria-hidden]")).toBeNull();
            const heading = screen.getByRole("heading", { level: 1 });
            expect(tag.compareDocumentPosition(heading) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
        });

        it("draws every genre as an outline tag, and keeps the old chip's class out of the page", async () => {
            await openGame({
                genres: [
                    { id: 1, name: "Role-playing (RPG)" },
                    { id: 2, name: "Adventure" },
                ],
            });
            const genres = [...document.querySelectorAll(".bd-game-genres .bd-tag")] as HTMLElement[];
            expect(genres.map((tag) => tag.textContent)).toEqual(["Role-playing (RPG)", "Adventure"]);
            for (const tag of genres) expect(tag.className).toContain("bd-tag--outline");
            expect(document.querySelector(".bd-game-genre, .bd-game-tag")).toBeNull();
        });
    });

    describe("the scores", () => {
        const score = (kind: string, value: number | null) => ({ kind: { name: kind }, score: value, status: null });

        it("go under the cover on a computer and at the end of the hero on a phone", async () => {
            await openGame();
            expect(document.querySelector(".bd-game-hero__side .bd-game-scores")).toBeTruthy();
            expect(document.querySelectorAll(".bd-game-score")).toHaveLength(2);
            cleanup();
            media.desktop = false;
            await openGame();
            expect(document.querySelector(".bd-game-hero__side .bd-game-scores")).toBeNull();
            expect(document.querySelector(".bd-game-hero__info .bd-game-scores")).toBeTruthy();
        });

        it("are italic numerals, and one score shows alone", async () => {
            await openGame({ badges: [score("UserScore", 89)] });
            const scores = [...document.querySelectorAll(".bd-game-score")];
            expect(scores).toHaveLength(1);
            expect(scores[0]?.querySelector(".bd-numeral")?.textContent).toBe("89");
            expect(scores[0]?.textContent).toContain(strings.game.playerScore);
        });

        it("leave no gap under the cover when none is known", async () => {
            await openGame({ badges: [score("CriticScore", null), score("UserScore", null)] });
            expect(document.querySelector(".bd-game-scores")).toBeNull();
            expect(document.querySelector(".bd-game-hero__side")?.children).toHaveLength(1);
        });
    });

    describe("the body", () => {
        it("puts Share last in the row on a computer, with no top bar", async () => {
            await openGame();
            const pills = [
                ...document.querySelectorAll(
                    ".bd-game-row__pills > a, .bd-game-row__pills > button, .bd-game-row__pills .bd-share button",
                ),
            ];
            expect(pills.at(-1)?.getAttribute("aria-label")).toBe(strings.detail.shareThis("Phantom Blade Zero"));
            expect(document.querySelector(".bd-game-top")).toBeNull();
        });

        it("keeps the sections in the design's order: overview, media, rail on a phone, storyline, related, similar", async () => {
            media.desktop = false;
            await openGame({ summary: "A swordsman has sixty-six days to live.", storyline: "Sixty-six days." });
            const headings = [...document.querySelectorAll(".bd-detail-main h2")].map((heading) => heading.textContent);
            expect(headings.slice(0, 2)).toEqual([strings.game.overview, strings.game.media]);
            expect(headings.indexOf(strings.game.whereToBuy)).toBeGreaterThan(headings.indexOf(strings.game.media));
            expect(headings.indexOf(strings.game.storyline)).toBeGreaterThan(headings.indexOf(strings.game.about));
        });

        it("keeps the rail beside the main column on a computer, in the order where to buy, time to beat, about", async () => {
            await openGame();
            const headings = [...document.querySelectorAll(".bd-detail-aside h2")].map(
                (heading) => heading.textContent,
            );
            expect(headings).toEqual([strings.game.whereToBuy, strings.game.timeToBeat, strings.game.about]);
            expect(document.querySelector(".bd-detail-main .bd-rail-card")).toBeNull();
        });
    });
});

describe("The page body's labels and numbers", () => {
    it("draws the facts the overview leads with as outline tags in a list", async () => {
        await openGame({
            highlights: [
                { kind: { name: "MainStory" }, hours: 38, name: null, playStyle: null },
                { kind: { name: "Mode" }, hours: null, name: "Open world", playStyle: null },
            ],
        });
        const list = document.querySelector(".bd-highlights") as HTMLElement;
        expect(list.tagName).toBe("UL");
        const items = [...list.querySelectorAll("li")];
        expect(items.map((item) => item.textContent)).toEqual([strings.game.mainStory(38), "Open world"]);
        for (const item of items) expect(item.querySelector(".bd-tag--outline")).toBeTruthy();
        expect(document.querySelector(".bd-highlight")).toBeNull();
    });

    it("marks a video's still with an Ink YouTube tag that screen readers skip, and a screenshot with none", async () => {
        await openGame();
        const tag = document.querySelector(".bd-media-preview .bd-media-source") as HTMLElement;
        expect(tag.className).toContain("bd-tag--ink");
        expect(tag.textContent).toBe(strings.media.youTube);
        expect(tag.getAttribute("aria-hidden")).toBe("true");
        // The second item is a screenshot.
        await userEvent.click(screen.getByRole("button", { name: strings.media.screenshot(1, 2) }));
        expect(document.querySelector(".bd-media-source")).toBeNull();
    });

    it("sets the hours as italic numerals", async () => {
        await openGame();
        const hours = document.querySelector(".bd-play-time__value") as HTMLElement;
        expect(hours.className).toContain("bd-numeral");
        expect(hours.textContent).toBe(strings.game.hours("18"));
    });
});

describe("The rail", () => {
    /** Gives every element the height [rail] and the window of [windowHeight] make, as jsdom has no layout. */
    function layout(rail: number, windowHeight: number) {
        Object.defineProperty(window, "innerHeight", { value: windowHeight, configurable: true });
        vi.spyOn(HTMLElement.prototype, "offsetHeight", "get").mockImplementation(function (this: HTMLElement) {
            return this.classList.contains("bd-detail-aside") ? rail : 0;
        });
        document.documentElement.style.setProperty("--bd-sticky-top", "73px");
    }

    const railTop = () =>
        (document.querySelector(".bd-detail-aside") as HTMLElement).style.getPropertyValue("--bd-rail-top");

    it("sticks under the header when the whole of it fits the window", async () => {
        layout(500, 768);
        await openGame();
        // 73px of header and the 24px gap.
        expect(railTop()).toBe("97px");
        vi.restoreAllMocks();
        Object.defineProperty(window, "innerHeight", { value: 768, configurable: true });
    });

    it("stays with its end in view when it is taller than the window, and follows the window's size", async () => {
        layout(900, 768);
        await openGame();
        // 768 - 900 - 24: the rail scrolls until its end is 24px above the window's bottom edge, then stays.
        expect(railTop()).toBe("-156px");
        act(() => {
            Object.defineProperty(window, "innerHeight", { value: 1200, configurable: true });
            window.dispatchEvent(new Event("resize"));
        });
        expect(railTop()).toBe("97px");
        vi.restoreAllMocks();
        Object.defineProperty(window, "innerHeight", { value: 768, configurable: true });
    });
});
