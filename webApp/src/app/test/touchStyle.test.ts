// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readdirSync, readFileSync } from "node:fs";
import { join, resolve } from "node:path";
import { describe, expect, it } from "vitest";

const app = resolve(import.meta.dirname, "..");

function files(extension: string, folder = app): string[] {
    return readdirSync(folder, { withFileTypes: true }).flatMap((entry) => {
        const path = join(folder, entry.name);
        if (entry.isDirectory())
            return ["test", "testing", "generated"].includes(entry.name) ? [] : files(extension, path);
        return entry.name.endsWith(extension) && !entry.name.includes(".stories.") ? [path] : [];
    });
}

const css = files(".css")
    .map((path) => readFileSync(path, "utf8"))
    .join("\n")
    .replace(/\/\*[\s\S]*?\*\//g, "");
const sources = files(".tsx").map((path) => readFileSync(path, "utf8"));

/** The bodies of the rules with a selector that ends in the class [name], in any state, at any width. */
const bodies = (name: string) =>
    [...css.matchAll(/([^{}]+)\{([^{}]*)\}/g)]
        .filter(([, selectors]) =>
            selectors?.split(",").some((selector) => new RegExp(`\\.${name}(?![\\w-])[^ >]*$`).test(selector.trim())),
        )
        .map(([, , body]) => body ?? "");

/** The first class of every text field in the app's source. */
const textFields = new Set(
    sources.flatMap((source) =>
        [...source.matchAll(/<(?:input|textarea)\b[\s\S]*?\/>/g)]
            .map(([field]) => field)
            .filter((field) => !/type="(?:radio|checkbox)"/.test(field) && !field.includes("bd-visually-hidden"))
            .map((field) => /bd-[\w-]+/.exec(field)?.[0] ?? `no class in ${field}`),
    ),
);

/** Every class that stands beside `bd-numeral` on an element. */
const numerals = new Set(
    sources.flatMap((source) =>
        [...source.matchAll(/["'`]([^"'`\n]*\bbd-numeral\b[^"'`\n]*)["'`]/g)].flatMap(([, names]) =>
            (names?.match(/bd-[\w-]+/g) ?? []).filter((name) => name !== "bd-numeral"),
        ),
    ),
);

// Safari on iPhone enlarges the page when a field with text under 16px is tapped, and leaves it so on every next page.
describe("Text fields on a touch screen", () => {
    it("have a least text size, which is 16px there and nothing with a mouse", () => {
        expect(css).toMatch(/@media \(pointer: coarse\) \{\s*:root \{\s*--bd-field-text-min: 16px;/);
        expect(css).toMatch(/:root[^{]*\{[^}]*--bd-field-text-min: 0px;/);
    });

    it("all use it for every size they set", () => {
        expect([...textFields].sort()).toEqual([
            "bd-field__input",
            "bd-lib-search__input",
            "bd-list-form__description",
            "bd-picker__input",
            "bd-search__input",
            "bd-switcher__input",
        ]);
        for (const name of textFields) {
            // The last size of a rule is the one that counts: `font: inherit` may stand before it.
            const sizes = bodies(name).flatMap(
                (body) => [...body.matchAll(/(?:^|[;\s])font(?:-size)?: ([^;]+);/g)].at(-1)?.[1] ?? [],
            );
            expect(sizes.length, name).toBeGreaterThan(0);
            for (const size of sizes) expect(size, name).toContain("var(--bd-field-text-min)");
        }
    });
});

// The italic digits lean past their box, and Safari cuts a see-through element at its box: "2" lost its right edge.
describe("The italic numerals", () => {
    it("are made quieter with a colour, never with opacity", () => {
        expect(numerals.size).toBeGreaterThan(10);
        for (const name of numerals) {
            for (const body of bodies(name)) expect(body, name).not.toMatch(/(?:^|[;\s])opacity:/);
        }
    });
});

// A dimmed thumbnail looked unavailable, and Safari keeps `:hover` on what a finger only scrolled past.
describe("The media strip's thumbnails", () => {
    it("are never dimmed, and only a mouse gets a hovered look", () => {
        for (const body of bodies("bd-thumb")) expect(body).not.toMatch(/(?:^|[;\s])opacity:/);
        const thumbs = [...css.matchAll(/([^{}]*\.bd-thumb[^{}]*)\{([^{}]*)\}/g)];
        expect(thumbs.length).toBeGreaterThan(3);
        for (const [, selector, body] of thumbs) expect(body, selector).not.toMatch(/(?:^|[;\s])opacity:/);
        const mouse = [...css.matchAll(/@media \(hover: hover\) \{((?:[^{}]*\{[^{}]*\})*)\s*\}/g)].map(
            ([, body]) => body,
        );
        const hovers = css.split(".bd-thumb:hover").length - 1;
        expect(hovers).toBeGreaterThan(0);
        expect(mouse.join("").split(".bd-thumb:hover").length - 1).toBe(hovers);
    });
});
