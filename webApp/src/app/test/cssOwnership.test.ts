// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readdirSync, readFileSync } from "node:fs";
import { join, relative, resolve } from "node:path";
import { describe, expect, it } from "vitest";

const app = resolve(import.meta.dirname, "..");

/** Every stylesheet under src/app, with its path relative to it. */
function stylesheets(folder = app): string[] {
    return readdirSync(folder, { withFileTypes: true }).flatMap((entry) => {
        const path = join(folder, entry.name);
        if (entry.isDirectory()) return stylesheets(path);
        return entry.name.endsWith(".css") ? [path] : [];
    });
}

/**
 * The classes a sheet styles on their own: rules whose selector is the bare class, with only its own states, such as
 * `.bd-highlight {` or `.bd-highlight:hover {`. A selector that adds context, such as `.bd-header .bd-icon-button`,
 * `.bd-modal__panel.bd-picker`, or `.bd-main:has(...)`, styles the class only there, and a page may do that in its own
 * sheet.
 */
function rootClasses(sheet: string): Set<string> {
    const classes = new Set<string>();
    for (const match of sheet.matchAll(/^\s*(\.bd-[\w-]+)(?:::?(?!has\b)[\w-]+(?:\([^)]*\))?)*\s*[{,]/gm)) {
        const name = match[1];
        if (name) classes.add(name);
    }
    return classes;
}

describe("stylesheet ownership", () => {
    // Pages load their stylesheets with their code, so a class two sheets both style changes look depending on which
    // page was opened first. The game page's pill-shaped .bd-highlight once turned the Changelog's highlight cards into
    // ovals after a visit to a game.
    it("gives every class one stylesheet that styles it", () => {
        const owners = new Map<string, string[]>();
        for (const path of stylesheets()) {
            for (const name of rootClasses(readFileSync(path, "utf8"))) {
                owners.set(name, [...(owners.get(name) ?? []), relative(app, path)]);
            }
        }
        const shared = [...owners]
            .filter(([, sheets]) => sheets.length > 1)
            .map(([name, sheets]) => `${name}: ${sheets.join(", ")}`);
        expect(shared).toEqual([]);
    });
});
