// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { describe, expect, it } from "vitest";
import { cssAt } from "../testing/cssAt";

const about = cssAt("components/about/about.css");

// About, Changelog and Roadmap kept their look. At 320 px with 200% text they scrolled sideways, so under 14em, which
// only very large text reaches, their wide parts wrap. The same text at the normal size is drawn as before.
describe("About, Changelog and Roadmap with very large text", () => {
    it("wrap their straps, release headings, marks, tags, tabs and headings under 14em", () => {
        expect(about(223, ".bd-strap", "flex-wrap")).toBe("wrap");
        expect(about(223, ".bd-release-part__head", "flex-wrap")).toBe("wrap");
        expect(about(223, ".bd-milestone__marks", "flex-wrap")).toBe("wrap");
        expect(about(223, ".bd-info-slant__text", "white-space")).toBe("normal");
        expect(about(223, ".bd-info-tabs", "grid-template-columns")).toBe("minmax(0, 1fr)");
        expect(about(223, ".bd-info h2", "overflow-wrap")).toBe("anywhere");
        expect(about(223, ".bd-release-hero__version", "font-size")).toBe("min(4.5rem, 20vw)");
    });

    it("wrap the platform filter and the maker's rows instead of running their words into each other", () => {
        // The filter's room is its column's, not the window's, so it wraps at every width.
        for (const width of [320, 1920]) {
            expect(about(width, ".bd-platform-choice__track", "flex-wrap"), `${width}`).toBe("wrap");
            expect(about(width, ".bd-platform-choice__option", "min-width"), `${width}`).toBe("min-content");
            expect(about(width, ".bd-platform-choice__option", "flex"), `${width}`).toBe("1 1 0");
        }
        // The maker's rows wrap at every width: a label and an address that do not fit side by side take a line each.
        for (const width of [223, 320, 600, 1440]) {
            expect(about(width, ".bd-developer__row", "flex-wrap"), `${width}`).toBe("wrap");
            expect(about(width, ".bd-developer__row-label", "min-width"), `${width}`).toBe("min-content");
        }
    });

    it("wrap the channel card and let a long video title break inside its words, at every width", () => {
        for (const width of [223, 320, 390, 1440]) {
            expect(about(width, ".bd-youtube", "flex-flow"), `${width}`).toBe("row wrap");
            expect(about(width, ".bd-youtube__main", "flex"), `${width}`).toBe("1 1 360px");
            expect(about(width, ".bd-youtube__latest", "flex"), `${width}`).toBe("0 1 400px");
            expect(about(width, ".bd-youtube__latest", "min-width"), `${width}`).toBe("0");
            expect(about(width, ".bd-youtube__caption", "overflow-wrap"), `${width}`).toBe("anywhere");
        }
    });

    it("leave the normal text size as it was", () => {
        expect(about(390, ".bd-strap", "flex-wrap")).toBeUndefined();
        expect(about(390, ".bd-release-part__head", "flex-wrap")).toBeUndefined();
        expect(about(1440, ".bd-info-slant__text", "white-space")).toBe("nowrap");
        expect(about(1440, ".bd-info h2", "overflow-wrap")).toBeUndefined();
        expect(about(224, ".bd-info-tabs", "grid-template-columns")).not.toBe("minmax(0, 1fr)");
    });
});
