// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readdirSync, readFileSync } from "node:fs";
import { join, relative, resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { DESKTOP_QUERY } from "../components/shell/useMediaQuery";

const app = resolve(import.meta.dirname, "..");
const read = (path: string) => readFileSync(resolve(app, path), "utf8");

/** Every source of the app outside its tests, the design catalogue and the generated words. */
function sources(directory = app): string[] {
    return readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
        const path = join(directory, entry.name);
        if (entry.isDirectory()) {
            return ["test", "testing", "generated", "design"].includes(entry.name) ? [] : sources(path);
        }
        return /\.(css|ts|tsx)$/.test(entry.name) && !/\.(test|stories)\./.test(entry.name) ? [path] : [];
    });
}

/** The width conditions of every media query and `sizes` list in the sources, with the file they are in. */
function widthConditions(): Array<{ file: string; condition: string }> {
    return sources().flatMap((path) =>
        [...readFileSync(path, "utf8").matchAll(/\(\s*(?:min-|max-)?width\s*(?:[<>]=?|:)\s*[\d.]+[a-z]*\s*\)/g)].map(
            (match) => ({ file: relative(app, path), condition: match[0] }),
        ),
    );
}

describe("Screen classes", () => {
    it("switch between the phone and the wide layout at 37.5em, 600px at the default text size", () => {
        expect(DESKTOP_QUERY).toBe("(min-width: 37.5em)");
        expect(read("components/ui/CoverCard.tsx")).toContain('"(width < 37.5em)"');
        expect(read("testing/pictures.ts")).toContain('"(width < 37.5em)"');
    });

    it("are in em in the shared styles and the shell, so larger text gets the phone layout, and none says 48em", () => {
        const shared = widthConditions().filter(
            ({ file }) => file.startsWith("styles") || file.startsWith("components/shell"),
        );
        expect(shared.length).toBeGreaterThan(10);
        expect(shared.filter(({ condition }) => /px/.test(condition))).toEqual([]);
        const old = sources().filter((path) => /48em|47\.99em/.test(readFileSync(path, "utf8")));
        // The one exception is the changelog's release picker, which stacks above the release under 768 px as it always
        // has and keeps its column beside it from there (decided in the review of phase 0).
        expect(old.map((path) => relative(app, path))).toEqual(["components/about/about.css"]);
        const about = readFileSync(resolve(app, "components/about/about.css"), "utf8");
        expect(about.match(/48em/g)).toHaveLength(1);
        expect(about).toContain("@media (width < 48em) {\n    .bd-changelog {");
    });

    it("step the gutter 16, 24, 32 and 40, set only in the tokens", () => {
        const tokens = read("styles/tokens.css");
        expect(tokens).toMatch(/--bd-gutter: 16px;/);
        expect(tokens).toMatch(/@media \(width >= 37\.5em\) \{\s*:root \{\s*--bd-gutter: 24px;/);
        expect(tokens).toMatch(/@media \(width >= 56\.25em\) \{\s*:root \{\s*--bd-gutter: 32px;/);
        expect(tokens).toMatch(/@media \(width >= 80em\) \{\s*:root \{\s*--bd-gutter: 40px;/);
        const setElsewhere = sources()
            .filter((path) => !path.endsWith("tokens.css"))
            .filter((path) => /--bd-gutter\s*:/.test(readFileSync(path, "utf8")));
        expect(setElsewhere.map((path) => relative(app, path))).toEqual([]);
    });

    it("keep the column at 1360px, which with the gutter is 1280px of content from 1440px", () => {
        expect(read("styles/tokens.css")).toContain("--bd-page-width: 1360px;");
    });

    it("step the titles by class: a feature title 28, 32, 40 and 48, a working title 28, 32, 32 and 32", () => {
        const tokens = read("styles/tokens.css");
        expect(tokens).toMatch(/--bd-title-feature: 1\.75rem;\s*--bd-title-working: 1\.75rem;/);
        expect(tokens).toMatch(
            /@media \(width >= 37\.5em\) \{[^}]*--bd-title-feature: 2rem;\s*--bd-title-working: 2rem;/,
        );
        expect(tokens).toMatch(/@media \(width >= 56\.25em\) \{[^}]*--bd-title-feature: 2\.5rem;\s*\}/);
        expect(tokens).toMatch(/@media \(width >= 80em\) \{[^}]*--bd-title-feature: 3rem;/);
        expect(read("styles/ui.css")).toMatch(
            /\.bd-title \{\s*font-size: var\(--bd-title-working\);[^}]*letter-spacing: -0\.03em;/,
        );
        expect(read("components/detail/detail.css")).toMatch(
            /\.bd-detail-title \{\s*font-size: var\(--bd-title-feature\);[^}]*letter-spacing: -0\.03em;/,
        );
    });
});

describe("The page's scroll padding", () => {
    // On a phone the bottom bar published its height for the toast, and Tab scrolled the focused control behind it.
    it("keeps a focused control clear of a phone's bottom bar, and of nothing where there is none", () => {
        expect(
            /\nhtml \{[^}]*scroll-padding-bottom: var\(--bd-bottom-nav-height, 0px\);/.test(read("styles/base.css")),
        ).toBe(true);
    });

    // The bar's own links sit inside that padding, so focusing one scrolled the page under it.
    it("leaves the page still when a link of the bar itself is focused", () => {
        expect(read("styles/shell.css")).toMatch(
            /\.bd-bottom-nav__link \{[^}]*scroll-margin-bottom: calc\(-1 \* var\(--bd-bottom-nav-height, 0px\)\);/,
        );
    });
});
