// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { DetailPhase, ErrorKind, LoadStatus } from "braindance";
import { describe, expect, it, vi } from "vitest";
import { aboutStrings as text } from "../components/about/aboutStrings";
// Owner 2026-12-25 (the design changes on Home, About and Page not found): the poster headline as each page's one h1,
// the last scene and its button, and the new page not found beside the error pages that stay as they were.
import { homeStrings } from "../components/browse/heroModel";
import { strings } from "../strings";
import { type FakeApp, fakeApp, game, gameView, homeView, igdbCover, sessionView, shelf } from "../testing/fakes";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

/** Home's banner replaces its placeholder once the sections answer, and the real headline is the one to check. */
function showHome(fake: FakeApp) {
    act(() =>
        fake.homes[0]?.state.set({
            ...homeView(LoadStatus.Ready),
            popular: shelf(LoadStatus.Ready, [game(1, "Grand Theft Auto VI", null, null, igdbCover("c1"))]),
        } as never),
    );
    expect(document.querySelector(".bd-poster")).not.toBeNull();
}

const SENTENCES = [
    ["Home", "/", homeStrings.title, homeStrings.titleLines],
    ["About", "/about", text.heroTitleLines.join(" "), text.heroTitleLines],
] as const;

describe("The poster headline", () => {
    for (const [name, path, sentence] of SENTENCES) {
        for (const desktop of [true, false]) {
            it(`is ${name}'s one h1 and reads as one sentence, ${desktop ? "on a computer" : "on a phone"}`, async () => {
                media.desktop = desktop;
                const fake = fakeApp();
                await renderApp(path, fake);
                if (fake.homes[0]) showHome(fake);
                const headings = screen.getAllByRole("heading", { level: 1 });
                expect(headings.map((heading) => heading.textContent)).toEqual([sentence]);
                expect(screen.getByRole("heading", { level: 1, name: sentence })).toBeTruthy();
            });
        }
    }

    it("breaks each page's lines by hand without changing the words the apps share", () => {
        expect(homeStrings.titleLines.join(" ")).toBe(homeStrings.title);
    });

    it("gives the last line the echo and no other line", async () => {
        await renderApp("/about");
        const heading = screen.getByRole("heading", { level: 1 });
        const lines = [...heading.querySelectorAll(".bd-poster__line")];
        expect(lines.map((line) => line.classList.contains("bd-poster__echo"))).toEqual([false, false, true]);
    });

    it("leaves the phone's About bar as plain text, so the page has no second h1", async () => {
        media.desktop = false;
        await renderApp("/about");
        const bar = document.querySelector(".bd-page-bar__title");
        expect(bar?.textContent).toBe(text.tabAbout);
        expect(bar?.tagName).toBe("SPAN");
        // The other tabs still name themselves with their bar's h1.
        await renderApp("/roadmap");
        expect(screen.getByRole("heading", { level: 1, name: text.tabRoadmap })).toBeTruthy();
    });
});

/** What a last scene says and links to, which is the same on every page that has one. */
function sceneOf(scene: HTMLElement) {
    return {
        words: scene.textContent,
        links: [...scene.querySelectorAll("a")].map((link) => link.getAttribute("href")),
        bd: scene.querySelector(".bd-mascot")?.getAttribute("src"),
    };
}

describe("The last scene", () => {
    const words = strings.lastScene;

    for (const [name, path, page] of [
        ["Home", "/", ".bd-home"],
        ["About", "/about", ".bd-info"],
    ] as const) {
        for (const desktop of [true, false]) {
            it(`closes ${name} with the same words, one button to Discover and BD on the card, ${desktop ? "on a computer" : "on a phone"}`, async () => {
                media.desktop = desktop;
                const fake = fakeApp();
                const { container } = await renderApp(path, fake);
                if (fake.homes[0]) showHome(fake);
                const scene = screen.getByRole("region", { name: words.label });
                expect(container.querySelector(page)?.lastElementChild).toBe(scene);
                expect(scene.querySelector(".bd-last-scene__word")?.textContent).toBe(words.word);
                expect(scene.querySelector(".bd-last-scene__word")?.getAttribute("aria-hidden")).toBe("true");
                expect(within(scene).getByText(words.title)).toBeTruthy();
                expect(within(scene).getByText(words.text)).toBeTruthy();
                const links = within(scene).getAllByRole("link");
                expect(links.map((link) => [link.textContent, link.getAttribute("href")])).toEqual([
                    [words.explore, "/discover"],
                ]);
                const bd = scene.querySelector(".bd-last-scene__card > .bd-mascot");
                expect(bd?.getAttribute("alt")).toBe("");
                expect(bd?.getAttribute("src")).toContain("still");
            });
        }
    }

    it("says the same on both pages and asks nothing of who is signed in", async () => {
        const home = await renderApp("/");
        const homeScene = sceneOf(screen.getByRole("region", { name: words.label }));
        home.unmount();
        const fake = fakeApp();
        fake.session.set(sessionView({ signedIn: true, label: "Ann" }));
        await renderApp("/about", fake);
        expect(sceneOf(screen.getByRole("region", { name: words.label }))).toEqual(homeScene);
    });

    it("is on no other page", async () => {
        for (const path of ["/discover", "/links", "/changelog", "/roadmap", "/releases"]) {
            const { unmount } = await renderApp(path);
            expect(screen.queryByRole("region", { name: words.label }), path).toBeNull();
            unmount();
        }
    });
});

describe("About's ending", () => {
    it("has no small print: the FAQ answer holds the credit and the sentence about not being affiliated", async () => {
        const fake = fakeApp();
        const { container } = await renderApp("/about", fake);
        expect(container.querySelector(".bd-about-credits")).toBeNull();
        expect(container.textContent).not.toContain("Game titles, cover art and trademarks belong");
        const question = screen.getByRole("button", { name: "Where does the game and giveaway data come from?" });
        await userEvent.click(question);
        const answer = document.getElementById(question.getAttribute("aria-controls") ?? "");
        expect(answer?.hidden).toBe(false);
        expect(answer?.textContent?.replaceAll(` (${strings.opensInNewTab})`, "")).toBe(
            "Game data is powered by IGDB, and giveaways come from GamerPower. " +
                "Braindance isn’t affiliated with or endorsed by IGDB, Twitch or GamerPower.",
        );
        const [igdb, gamerPower] = within(answer as HTMLElement).getAllByRole("link");
        expect(igdb?.getAttribute("href")).toBe(fake.app.links.igdb);
        expect(gamerPower?.getAttribute("href")).toBe(fake.app.links.gamerPower);
    });

    it("keeps BD out of About's top, so the last scene's is the page's only one", async () => {
        const { container } = await renderApp("/about");
        expect(container.querySelectorAll(".bd-mascot")).toHaveLength(1);
    });
});

describe("Page not found", () => {
    it("says it rage-quit, with the added sentence, the giant 404 behind it that screen readers skip, and the ways on", async () => {
        await renderApp("/nope");
        expect(screen.getByRole("heading", { level: 1, name: "This page rage-quit." })).toBeTruthy();
        expect(
            screen.getByText("It was here a moment ago. Probably. The link may be broken, or the page may have moved."),
        ).toBeTruthy();
        expect(screen.getByText("Error 404")).toBeTruthy();
        const big = document.querySelector(".bd-status__big");
        expect(big?.textContent).toBe("404");
        expect(big?.getAttribute("aria-hidden")).toBe("true");
        expect(screen.getByRole("link", { name: strings.status.goHome }).getAttribute("href")).toBe("/");
        await waitFor(() => expect(document.title).toBe(`${strings.pageNotFound} | Braindance`));
    });

    it("leaves the other error pages as they were, with no giant word", async () => {
        const fake = fakeApp();
        const open = fake.app.openGame as unknown as (id: number) => { state: { set(value: unknown): void } };
        fake.app.openGame = vi.fn((id: number) => {
            const holder = open(id);
            holder.state.set(gameView(DetailPhase.Failed, null, { error: ErrorKind.Server }));
            return holder;
        }) as never;
        await renderApp("/games/42", fake);
        expect(screen.getByRole("heading", { level: 1, name: strings.status.somethingWentWrong })).toBeTruthy();
        expect(screen.getByText(strings.status.serverError)).toBeTruthy();
        expect(document.querySelector(".bd-status__big")).toBeNull();
        expect(document.body.textContent).not.toContain("rage-quit");
    });
});
