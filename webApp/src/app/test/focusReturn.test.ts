// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { afterEach, describe, expect, it } from "vitest";
import { isDrawn } from "../components/library/focusReturn";

afterEach(() => {
    document.body.replaceChildren();
});

function button(parent: HTMLElement = document.body): HTMLButtonElement {
    return parent.appendChild(document.createElement("button"));
}

describe("isDrawn", () => {
    it("is true for a control in the page", () => {
        expect(isDrawn(button())).toBe(true);
    });

    it("is false for a control that is not in the page", () => {
        expect(isDrawn(document.createElement("button"))).toBe(false);
    });

    it("is false for a control with display none, or under a cell that has it, as the table's fold hides the pill", () => {
        const alone = button();
        alone.style.display = "none";
        expect(isDrawn(alone)).toBe(false);
        const cell = document.body.appendChild(document.createElement("div"));
        const inside = button(cell);
        cell.style.display = "none";
        expect(isDrawn(inside)).toBe(false);
    });

    it("is false for a control with visibility hidden", () => {
        const hidden = button();
        hidden.style.visibility = "hidden";
        expect(isDrawn(hidden)).toBe(false);
    });
});
