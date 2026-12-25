// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { cssAt } from "../testing/cssAt";

const app = resolve(import.meta.dirname, "..");
const box = cssAt("components/cookies/cookieBox.css");
const text = (file: string) => readFileSync(resolve(app, file), "utf8");
const zIndex = (css: string, selector: string) => {
    const rule = new RegExp(`${selector.replace(/[.]/g, "\\.")}\\s*\\{([^}]*)\\}`).exec(css);
    return Number(/z-index:\s*(\d+)/.exec(rule?.[1] ?? "")?.[1]);
};

// jsdom lays nothing out, so these hold the layers and the one-BD rule as the sheets state them. The journeys read the
// computed values in a browser.
describe("The cookie box's layer", () => {
    it("sits above the page's bars and under tooltips, toasts, dialogs and sheets, and the progress bar", () => {
        const own = Number(box(1440, ".bd-cookie", "z-index"));
        const shell = text("styles/shell.css");
        const ui = text("styles/ui.css");
        expect(own).toBeGreaterThan(zIndex(shell, ".bd-header"));
        expect(own).toBeGreaterThan(zIndex(shell, ".bd-bottom-nav"));
        expect(own).toBeLessThan(zIndex(shell, ".bd-tooltip"));
        expect(own).toBeLessThan(zIndex(shell, ".bd-toast-region"));
        expect(own).toBeLessThan(zIndex(text("components/ui/modal.css"), ".bd-modal"));
        expect(own).toBeLessThan(zIndex(ui, ".bd-progress"));
    });

    it("is fixed to the window, and does not block it: no scrim, no pointer rule that covers the page", () => {
        expect(box(1440, ".bd-cookie", "position")).toBe("fixed");
        const css = text("components/cookies/cookieBox.css");
        expect(css).not.toMatch(/\binset:\s*0|background:\s*var\(--bd-scrim\)/);
    });
});

describe("The one BD", () => {
    it("hides every other BD while the first question is open, keeping its space, and shows the box's own", () => {
        const css = text("components/cookies/cookieBox.css");
        const hide = css.indexOf(".bd-app--one-bd .bd-mascot");
        const show = css.indexOf(".bd-cookie .bd-mascot {");
        expect(hide).toBeGreaterThan(-1);
        expect(show, "the box's own comes after, so it wins at the same weight").toBeGreaterThan(hide);
        expect(box(1440, ".bd-app--one-bd .bd-mascot", "visibility")).toBe("hidden");
        expect(box(1440, ".bd-cookie .bd-mascot", "visibility")).toBe("visible");
        expect(
            box(1440, ".bd-app--one-bd .bd-mascot", "display"),
            "hidden, not removed, so no space is lost",
        ).toBeUndefined();
    });
});

describe("A window with little room", () => {
    it("scrolls the whole box once the question would no longer fit above the answers", () => {
        for (const width of [320, 1440]) {
            expect(box(width, ".bd-cookie", "overflow-y")).toBe("auto");
            expect(box(width, ".bd-cookie__body", "min-height")).toBe("9rem");
            expect(box(width, ".bd-cookie__foot", "flex")).toBe("none");
        }
    });
});

describe("The answers' row", () => {
    it("wraps, and each answer is as wide as its words at least, and never wider than the box", () => {
        expect(box(320, ".bd-cookie__buttons", "flex-wrap")).toBe("wrap");
        // The automatic least width of a flex item is its words, so a width of its own here would undo that.
        expect(box(320, ".bd-cookie__buttons .bd-button", "min-width")).toBeUndefined();
        expect(box(320, ".bd-cookie__buttons .bd-button", "flex")).toBe("1 1 0");
        expect(box(320, ".bd-cookie__buttons .bd-button", "height")).toBeUndefined();
    });
});
