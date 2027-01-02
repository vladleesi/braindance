// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
// Owner 2026-12-25: Home's page file shows the headline before the code arrives (webApp/home-frame.html). The app then
// draws the same banner in its place, so any difference would show as a jump.
import { homeStrings } from "../components/browse/heroModel";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

const source = readFileSync(resolve(import.meta.dirname, "../../../home-frame.html"), "utf8");
const markup = source.slice(source.lastIndexOf("-->") + 3).trim();
const frame = new DOMParser().parseFromString(markup, "text/html").body;
const frameHero = frame.querySelector(".bd-hero");

describe("Home's banner in the page file", () => {
    it("is the banner the app draws while it loads, on a computer and on a phone", async () => {
        for (const desktop of [true, false]) {
            media.desktop = desktop;
            const { unmount } = await renderApp("/");
            const drawn = screen.getByRole("region", { name: homeStrings.heroLabel });
            const words = drawn.querySelector(".bd-hero__text")?.cloneNode(true);
            // React writes one text as several pieces, which a page file has as one.
            words?.normalize();
            const frameWords = frameHero?.querySelector(".bd-hero__text") ?? null;
            expect(frameWords?.textContent).toBe(words?.textContent);
            expect(words?.isEqualNode(frameWords), "the same elements and attributes").toBe(true);
            expect(drawn.querySelectorAll(".bd-hero__cover-item")).toHaveLength(
                frameHero?.querySelectorAll(".bd-hero__cover-item").length ?? 0,
            );
            unmount();
        }
    });

    it("sits in the app's own frame, and names nothing the content policy would refuse", () => {
        expect(frame.querySelector(".bd-app > main.bd-main > .bd-page.bd-home > .bd-hero")).toBe(frameHero);
        expect(frame.querySelectorAll("h1")).toHaveLength(1);
        expect(frame.querySelectorAll("script, style, [style], img")).toHaveLength(0);
        expect(markup).not.toMatch(/\son[a-z]+=/);
    });
});
