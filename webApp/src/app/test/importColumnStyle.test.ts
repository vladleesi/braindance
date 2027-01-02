// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { describe, expect, it } from "vitest";
import { cssAt } from "../testing/cssAt";

const css = cssAt("components/import/import.css");

describe("the import's column", () => {
    it.each([".bd-import-choices", ".bd-import-group"])("keeps %s on its edges, without a fieldset's margin", (set) => {
        for (const width of [390, 1180]) expect(css(width, set, "margin")).toBe("0");
    });
});
