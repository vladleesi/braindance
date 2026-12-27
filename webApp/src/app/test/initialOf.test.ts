// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { describe, expect, it } from "vitest";
import { initialOf } from "../components/shell/initialOf";

/** The one character the avatar shows for a label, with the browser's grapheme segmenter and without it. */
describe("The avatar's initial", () => {
    const cases: Array<[string | null, string | null]> = [
        ["ann@example.com", "A"],
        ["Émile", "É"],
        ["émile", "É"],
        // A letter that grows when capitalized stays as it is.
        ["ßarah", "ß"],
        ["_ann", "A"],
        ["+1 player", "1"],
        ["山田", "山"],
        ["🎮 Gamer", "G"],
        // A joined emoji has no letter or digit anywhere.
        ["👩‍💻", null],
        ["", null],
        ["   ", null],
        [null, null],
    ];

    it("is found by the browser's segmenter", () => {
        expect(typeof Intl.Segmenter, "the test runtime has Intl.Segmenter").toBe("function");
        for (const [label, expected] of cases) expect(initialOf(label), `with segmenter: ${label}`).toBe(expected);
    });

    it("is the first letter or digit without a segmenter", () => {
        for (const [label, expected] of cases) {
            expect(
                initialOf(label, () => null),
                `without segmenter: ${label}`,
            ).toBe(expected);
        }
    });

    it("keeps an accent that is a mark with its letter", () => {
        const decomposed = "émile";
        expect(initialOf(decomposed)).toBe("É".normalize("NFD"));
        expect(initialOf(decomposed, () => null)).toBe("É".normalize("NFD"));
    });

    it("takes a letter beyond the basic plane as one initial", () => {
        // Mathematical script capital A, two UTF-16 units.
        expect(initialOf("𝒜 name")).toBe("𝒜");
        expect(initialOf("𝒜 name", () => null)).toBe("𝒜");
    });

    it("skips an emoji and finds a letter after it", () => {
        expect(initialOf("🎮")).toBeNull();
        expect(initialOf("🎮🎮 x")).toBe("X");
    });
});
