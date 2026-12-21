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

    it("keeps the platforms' +N a 24px pill on a phone, as on a computer, with a 44px target around it", () => {
        const phone = detail.slice(detail.indexOf("The same 24px pill as on a computer") - 400);
        const pill = phone.match(/\n {4}\.bd-more-toggle \{([^}]*)\}/)?.[1] ?? "";
        expect(pill).toContain("padding: 0 8px;");
        expect(pill).toContain("position: relative;");
        expect(pill).not.toContain("min-width");
        expect(pill).not.toContain("min-height");
        const frame = phone.match(/\n {4}\.bd-more-toggle::after \{([^}]*)\}/)?.[1] ?? "";
        // 24px tall and 10px more above and below is 44px. "+4" is 34px wide, and 8px either side is 50px.
        expect(frame).toContain("inset: -10px -8px;");
        const desktop = detail.match(/\n\.bd-more-toggle \{([^}]*)\}/)?.[1] ?? "";
        expect(desktop).toContain("min-height: 24px;");
    });
});
