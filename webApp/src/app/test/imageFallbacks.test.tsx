// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readdirSync, readFileSync } from "node:fs";
import { join, relative, resolve } from "node:path";
import { fireEvent, render, screen, within } from "@testing-library/react";
import { DetailPhase, MediaKind } from "braindance";
import { describe, expect, it, vi } from "vitest";
import { gameStrings } from "../components/detail/detailStrings";
import { MediaStill } from "../components/media/MediaStill";
import { FallbackImage } from "../components/ui/FallbackImage";
import { type FakeApp, fakeApp, gamePage, gameView, igdbCover, mediaItem } from "../testing/fakes";
import { renderApp } from "../testing/render";

const app = resolve(import.meta.dirname, "..");

/** Every TSX file of the app outside its tests and stories. */
function sources(directory = app): string[] {
    return readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
        const path = join(directory, entry.name);
        if (entry.isDirectory()) return entry.name === "test" || entry.name === "testing" ? [] : sources(path);
        return entry.name.endsWith(".tsx") && !entry.name.endsWith(".stories.tsx") ? [path] : [];
    });
}

/**
 * The files that may draw an `<img>` themselves. The first four handle a picture that fails. The others draw only the
 * site's own files, which are built into it. The development note draws BD's still pose itself, since importing
 * `Mascot` into Home splits the shared code out of the first download. The planned pages' panel draws BD's scan strip,
 * which `Mascot` has no pose for.
 */
const ALLOWED = {
    handled: ["ui/CoverCard.tsx", "ui/FallbackImage.tsx", "media/MediaStill.tsx", "detail/GameHero.tsx"],
    bundled: ["shell/Logo.tsx", "ui/Mascot.tsx", "browse/DevelopmentNote.tsx", "browse/PlannedPanel.tsx"],
};

/** Fails the picture [image] as often as a browser would before its fallback shows: once, and once more. */
function failTwice(find: () => Element | null) {
    for (let attempt = 0; attempt < 2; attempt++) {
        const image = find();
        expect(image, `the picture, try ${attempt + 1}`).toBeTruthy();
        fireEvent.error(image as Element);
    }
}

function startGame(fake: FakeApp, overrides: Parameters<typeof gamePage>[1]) {
    const opened = fake.app as unknown as { openGame: (id: number) => { state: { set(value: unknown): void } } };
    const original = opened.openGame;
    opened.openGame = vi.fn((id: number) => {
        const holder = original(id);
        holder.state.set(gameView(DetailPhase.Ready, gamePage("Witcher", overrides)));
        return holder;
    });
}

describe("Pictures that cannot be shown", () => {
    it("are drawn only through components that put something in their place", () => {
        const allowed = [...ALLOWED.handled, ...ALLOWED.bundled].map((path) => join("components", path));
        const bare = sources()
            .map((path) => relative(app, path))
            .filter((path) => !allowed.includes(path))
            .filter((path) => /<img\b/.test(readFileSync(resolve(app, path), "utf8")));
        expect(bare).toEqual([]);
        for (const path of ALLOWED.handled) {
            expect(readFileSync(resolve(app, "components", path), "utf8"), path).toMatch(/onError=/);
        }
    });

    it("are asked for once more, then give their place to the fallback, and a new picture starts again", () => {
        const { rerender } = render(
            <FallbackImage src="https://images.test/a.jpg" alt="Art" fallback={<span data-testid="plate" />} />,
        );
        fireEvent.error(screen.getByRole("img", { name: "Art" }));
        expect(screen.getByRole("img", { name: "Art" }), "asked for again").toBeTruthy();
        expect(screen.queryByTestId("plate")).toBeNull();
        fireEvent.error(screen.getByRole("img", { name: "Art" }));
        expect(screen.queryByRole("img", { name: "Art" })).toBeNull();
        expect(screen.getByTestId("plate")).toBeTruthy();

        rerender(<FallbackImage src="https://images.test/b.jpg" alt="Art" fallback={<span data-testid="plate" />} />);
        expect(screen.getByRole("img", { name: "Art" }).getAttribute("src")).toBe("https://images.test/b.jpg");
    });

    it("on the game page: a related cover, a missing one, and a gallery thumbnail show the plate in their box", async () => {
        const fake = fakeApp();
        const related = [
            {
                category: { name: "Extras" },
                games: [
                    {
                        id: 100,
                        title: "Blood and Wine",
                        kind: { name: "DLC" },
                        year: 2016,
                        cover: igdbCover("bw"),
                        path: "/games/100",
                    },
                    {
                        id: 101,
                        title: "Hearts of Stone",
                        kind: { name: "DLC" },
                        year: 2015,
                        cover: null,
                        path: "/games/101",
                    },
                ],
            },
        ];
        startGame(fake, { related, media: [mediaItem(1), mediaItem(2)] });
        await renderApp("/games/42", fake);

        const rows = within(screen.getByRole("region", { name: gameStrings.related })).getAllByRole("link");
        failTwice(() => (rows[0] as HTMLElement).querySelector("img"));
        for (const row of rows) {
            const plate = row.querySelector("svg.bd-plate");
            expect(plate?.getAttribute("class"), "the plate takes the cover's box").toBe(
                "bd-plate bd-related-row__cover",
            );
            expect(row.querySelector("img")).toBeNull();
        }

        const thumb = document.querySelector(".bd-thumb") as HTMLElement;
        failTwice(() => thumb.querySelector("img"));
        expect(thumb.querySelector("svg.bd-plate")).toBeTruthy();
    });

    it("in a game's hero: key art gives way to the page's own colour, and the cover stays the cover", async () => {
        const fake = fakeApp();
        startGame(fake, { backdrop: igdbCover("art"), cover: igdbCover("cover") });
        await renderApp("/games/42", fake);
        const hero = document.querySelector(".bd-game-hero") as HTMLElement;
        expect(hero.closest(".bd-game-page--picture")).toBeTruthy();
        failTwice(() => hero.querySelector(".bd-game-hero__art"));
        expect(hero.closest(".bd-game-page--picture")).toBeNull();
        // The cover does not stand in for the key art: the hero has one picture, the cover.
        expect(hero.querySelector(".bd-game-hero__art")).toBeNull();
        expect(hero.querySelectorAll("img")).toHaveLength(1);
        expect(screen.getByRole("heading", { level: 1 })).toBeTruthy();
    });

    it("in the gallery's large frame: a still without its preview shows the wide plate, named as the still was", () => {
        render(<MediaStill item={mediaItem(3)} sizes="100vw" alt="Screenshot 3" width={1280} height={720} />);
        failTwice(() => screen.queryByRole("img", { name: "Screenshot 3" }));
        const plate = screen.getByRole("img", { name: "Screenshot 3" });
        expect(plate.tagName.toLowerCase()).toBe("svg");
        expect(plate.getAttribute("class")).toBe("bd-plate");
    });

    it("in the gallery's large frame: a video falls back from its HD poster to the preview first", () => {
        const video = mediaItem(4, MediaKind.Video);
        render(<MediaStill item={video} sizes="100vw" alt="Trailer" width={1280} height={720} />);
        fireEvent.error(screen.getByRole("img", { name: "Trailer" }));
        expect(screen.getByRole("img", { name: "Trailer" }).getAttribute("src")).toBe(video.preview.src);
    });
});
