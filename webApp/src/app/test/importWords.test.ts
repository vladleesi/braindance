// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readdirSync, readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";

const app = resolve(import.meta.dirname, "..");
const folder = resolve(app, "components/import");
const sources = [...readdirSync(folder).map((name) => resolve(folder, name)), resolve(app, "pages/ImportPage.tsx")].map(
    (path) => readFileSync(path, "utf8"),
);

// The design update of 2026-12-30: a game the import does not add is "left out", and no screen names a database's id.
describe("The words of the import", () => {
    it.each([/skip/i, /IGDB id/i])("never say %s", (word) => {
        for (const source of sources) expect(source).not.toMatch(word);
    });
});
