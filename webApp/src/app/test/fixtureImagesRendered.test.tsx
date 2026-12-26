// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Every place a page draws an image goes through images.ts, so a fixtures build draws samples there and any other
// build draws Kotlin's addresses as they are.
import { render } from "@testing-library/react";
import { DetailPhase, ImageSize, type MediaItem, MediaKind } from "braindance";
import { afterEach, describe, expect, it, vi } from "vitest";
import { MediaThumb } from "../components/detail/GameSections";
import { MediaStill } from "../components/media/MediaStill";
import { CoverPicture } from "../components/ui/CoverCard";
import { FIXTURES_ORIGIN } from "../fixtures/fixtureImages";
import { fakeApp, gamePage, gameView, image, mediaItem } from "../testing/fakes";
import { renderApp } from "../testing/render";

/** [item] with some of its fields replaced. */
const withFields = (item: MediaItem, fields: Record<string, unknown>) => ({ ...item, ...fields }) as MediaItem;

const SAMPLE = `${FIXTURES_ORIGIN}/igdb/image/upload/t_720p/cover-5.webp`;
const DRAWN = "data:image/svg+xml,";

afterEach(() => vi.unstubAllEnvs());

describe("Images in a fixtures build", () => {
    const pictures = () => {
        const cover = image(SAMPLE, [
            [ImageSize.CoverBig, SAMPLE.replace("t_720p", "t_cover_big")],
            [ImageSize.CoverP720, SAMPLE],
        ]);
        const video = withFields(mediaItem(1, MediaKind.Video), {
            thumb: "https://i.ytimg.com/vi/fx000042v01/mqdefault.jpg",
        });
        const shot = withFields(mediaItem(2), {
            thumb: `${FIXTURES_ORIGIN}/igdb/image/upload/t_screenshot_med/shot-2.webp`,
            preview: image(`${FIXTURES_ORIGIN}/igdb/image/upload/t_720p/shot-2.webp`, [
                [ImageSize.ScreenshotP720, `${FIXTURES_ORIGIN}/igdb/image/upload/t_720p/shot-2.webp`],
            ]),
        });
        return { cover, video, shot };
    };

    const draw = () => {
        const { cover, video, shot } = pictures();
        return render(
            <>
                <CoverPicture image={cover} sizes="100px" alt="" />
                <MediaStill
                    item={withFields(video, { hdPoster: "https://i.ytimg.com/vi/fx000042v01/maxresdefault.jpg" })}
                    sizes="100vw"
                    alt=""
                    width={16}
                    height={9}
                />
                <MediaStill item={shot} sizes="100vw" alt="" width={16} height={9} />
                <MediaThumb item={video} current={false} onClick={() => {}} />
                <MediaThumb item={shot} current={false} onClick={() => {}} />
            </>,
        ).container;
    };

    it("draws a sample for every image and offers no size list for a sample", () => {
        vi.stubEnv("VITE_API_BASE_URL", FIXTURES_ORIGIN);
        const shown = [...draw().querySelectorAll("img")];

        expect(shown).toHaveLength(5);
        for (const element of shown) {
            expect(element.getAttribute("src")?.startsWith(DRAWN), String(element.getAttribute("src"))).toBe(true);
            expect(element.hasAttribute("srcset"), String(element.getAttribute("src"))).toBe(false);
        }
        expect(draw().querySelectorAll("source")).toHaveLength(0);
    });

    it("draws Kotlin's addresses, with their size lists, in any other build", () => {
        const shown = [...draw().querySelectorAll("img")];

        expect(shown).toHaveLength(5);
        expect(shown.some((element) => element.getAttribute("src")?.startsWith("data:"))).toBe(false);
        expect(shown[0]?.getAttribute("srcset")).toBe(
            `${SAMPLE.replace("t_720p", "t_cover_big")} 264w, ${SAMPLE} 540w`,
        );
    });

    describe("a game hero's key art", () => {
        const art = () => image(SAMPLE, [[ImageSize.ScreenshotBig, SAMPLE]]);

        async function openGameWithArt() {
            const fake = fakeApp();
            const open = fake.app.openGame;
            fake.app.openGame = vi.fn((id: number) => {
                const holder = open(id) as unknown as { state: { set(value: unknown): void } };
                holder.state.set(gameView(DetailPhase.Ready, gamePage("Hades", { backdrop: art() })));
                return holder as never;
            }) as typeof fake.app.openGame;
            await renderApp("/games/42", fake);
            return document.querySelector(".bd-game-hero__art") as HTMLImageElement;
        }

        it("draws a sample in a fixtures build, with no size list, and never fetches the address itself", async () => {
            vi.stubEnv("VITE_API_BASE_URL", FIXTURES_ORIGIN);
            const picture = await openGameWithArt();
            expect(picture.getAttribute("src")?.startsWith(DRAWN), String(picture.getAttribute("src"))).toBe(true);
            expect(picture.hasAttribute("srcset")).toBe(false);
        });

        it("draws Kotlin's address, with its size list, in any other build", async () => {
            const picture = await openGameWithArt();
            expect(picture.getAttribute("src")).toBe(SAMPLE);
            expect(picture.getAttribute("srcset")).toBe(`${SAMPLE} 889w`);
        });
    });
});
