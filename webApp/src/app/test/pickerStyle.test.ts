// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";

const css = readFileSync(resolve(import.meta.dirname, "../components/library/library.css"), "utf8");
// The modal's own rules load with the modal, since pages other than Library open one.
const modal = readFileSync(resolve(import.meta.dirname, "../components/ui/modal.css"), "utf8");

/** The declarations of the first rule in [sheet] whose selector is [selector]. */
function rule(selector: string, sheet = css): string {
    const start = sheet.indexOf(`${selector} {`);
    expect(start, `a rule for ${selector}`).toBeGreaterThanOrEqual(0);
    return sheet.slice(start, sheet.indexOf("}", start));
}

describe("The picker dialog's style", () => {
    // jsdom lays nothing out, so this holds the one thing the stable position depends on, which Chrome shows.
    it("hangs from a fixed distance below the top edge, so the statuses stay put as the lists arrive", () => {
        const dialog = rule(".bd-modal__panel.bd-picker--dialog");
        expect(dialog).toContain("align-self: start;");
        expect(dialog).toMatch(/margin-top: calc\(var\(--bd-picker-dialog-top\) - var\(--bd-modal-gap\)\);/);
        expect(dialog).not.toMatch(/(^|\s)height:/);
    });

    // The dialog measures from the room the modal keeps at the window's edge, so it can only be that same room.
    it("measures its top from the same gap the modal keeps from the window's edge", () => {
        expect(rule(".bd-modal", modal)).toContain("padding: var(--bd-modal-gap);");
        expect(css).not.toMatch(/margin-top: calc\(var\(--bd-picker-dialog-top\) - \d/);
    });

    it("holds the height of the lists while it loads, as the popover above its button asks", () => {
        const loading = rule('.bd-picker--pinned[aria-busy="true"] .bd-picker__lists');
        expect(loading).toContain("min-height: var(--bd-picker-reserve, 0);");
    });

    it("dims the remove button while the choices load, as the statuses are", () => {
        const disabled = rule(".bd-picker__remove:disabled");
        expect(disabled).toContain("opacity: 0.55;");
        expect(disabled).toContain("cursor: default;");
        expect(rule(".bd-picker__option:has(input:disabled)")).toContain("opacity: 0.55;");
    });
});
