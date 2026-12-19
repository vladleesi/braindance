// SPDX-License-Identifier: MPL-2.0

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";

const detail = readFileSync(resolve(import.meta.dirname, "../components/detail/detail.css"), "utf8");

describe("The detail hero's buttons", () => {
    it("draws the primary and the in-collection button in Ink's inverse colours, since the hero is Ink in both themes", () => {
        const found = detail.match(
            /\n\.bd-detail-hero \.bd-button--primary,\n\.bd-detail-hero \.bd-button--inverse \{([^}]*)\}/,
        );
        expect(found, "one rule for both buttons").toBeTruthy();
        expect(found?.[1]).toContain("background: var(--bd-ink-text);");
        expect(found?.[1]).toContain("color: var(--bd-ink);");
    });
});
