// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readdirSync, readFileSync } from "node:fs";
import { join, relative, resolve } from "node:path";
import { describe, expect, it } from "vitest";

const app = resolve(import.meta.dirname, "..");
const read = (path: string) => readFileSync(resolve(app, path), "utf8");

/** Every TSX file of the app outside its tests and stories. */
function sources(directory = app): string[] {
    return readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
        const path = join(directory, entry.name);
        if (entry.isDirectory()) return entry.name === "test" || entry.name === "testing" ? [] : sources(path);
        return entry.name.endsWith(".tsx") && !entry.name.endsWith(".stories.tsx") ? [path] : [];
    });
}

/** Every stylesheet of the app. */
function stylesheets(directory = app): string[] {
    return readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
        const path = join(directory, entry.name);
        if (entry.isDirectory()) return entry.name === "test" || entry.name === "testing" ? [] : stylesheets(path);
        return entry.name.endsWith(".css") ? [path] : [];
    });
}

/** The files that draw [pattern], relative to the app. */
function drawing(pattern: RegExp, except: string): string[] {
    return sources()
        .filter((path) => !path.endsWith(except))
        .filter((path) => pattern.test(readFileSync(path, "utf8")))
        .map((path) => relative(app, path));
}

describe("Where the way back sits", () => {
    it("is the running head on a page, and the breadcrumb only in a hero, so one rule places each", () => {
        // A page's way back is the first row of the page. A hero's trail sits above the title, inside the picture.
        expect(drawing(/<Breadcrumb\b/, join("ui", "Breadcrumb.tsx"))).toEqual([
            join("components", "detail", "DetailParts.tsx"),
            join("components", "detail", "GameHero.tsx"),
        ]);
        expect(drawing(/<RunningHead\b/, join("ui", "RunningHead.tsx"))).toEqual([
            // Sign-in and the focused steps, which share one frame.
            join("components", "auth", "AuthParts.tsx"),
            // The title row, a phone's page head, and the head of the main tabs: Discover, Releases, News and Library.
            join("components", "browse", "PageParts.tsx"),
            // A profile's header, and Settings: its parts' frame, and the phone's list of parts.
            join("components", "profile", "UserHeader.tsx"),
            join("components", "settings", "SettingsLayout.tsx"),
            join("components", "settings", "SettingsRoot.tsx"),
            // Discover's way back, below a phone's search field once it searches.
            join("pages", "DiscoverPage.tsx"),
            join("pages", "ImportPage.tsx"),
            // The Library from 600 px, where the side column has the title.
            join("pages", "LibraryPage.tsx"),
            // Links, the page a QR code opens: a kicker above its title, on a phone and from 600 px.
            join("pages", "LinksPage.tsx"),
        ]);
    });

    it("leaves a game's own name out of its hero's trail, which sits right above the title", () => {
        expect(read("components/detail/GameHero.tsx")).toMatch(/<Breadcrumb items=\{crumbs\} hideCurrent \/>/);
    });

    it("starts a page 32px under the header, and the running head is its first row, with no offset of its own", () => {
        const ui = read("styles/ui.css");
        expect(ui).toContain("--bd-page-top: 32px;");
        expect(ui).toContain("padding: var(--bd-page-top) var(--bd-gutter) 72px;");
        expect(ui).not.toContain(".bd-crumb-row");
        expect(ui).not.toMatch(/\.bd-running-head\s*\{[^}]*margin-top/);
    });

    it("starts a hero's text 32px under the header, with the trail as its first line, and keeps no crumb row or offset", () => {
        expect(read("components/detail/detail.css")).toMatch(
            /\.bd-detail-hero__inner \{[^}]*padding: 32px var\(--bd-gutter\) 48px;/,
        );
        const left = [...sources(), ...stylesheets()]
            .filter((path) => /CrumbRow|bd-crumb|--bd-crumb-top/.test(readFileSync(path, "utf8")))
            .map((path) => relative(app, path));
        expect(left).toEqual([]);
    });
});
