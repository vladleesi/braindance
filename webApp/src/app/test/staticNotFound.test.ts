// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { existsSync, readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { strings } from "../strings";

const webApp = resolve(import.meta.dirname, "../../..");
const read = (path: string) => readFileSync(resolve(webApp, path), "utf8");
const page = read("src/jsMain/resources/404.html");
const sheet = read("src/jsMain/resources/404.css");

describe("The static 404 page", () => {
    it("shows BD in place of the logo: decoration with no name, 160px, and 132px on phones", () => {
        const picture = /<img src="([^"]+)" alt="" width="160" height="160">/.exec(page);
        expect(picture, "the picture").not.toBeNull();
        expect(page).not.toContain('favicon.svg" alt');
        expect(sheet).toMatch(/img \{[^}]*width: 160px;[^}]*height: 160px;/);
        expect(sheet).toMatch(/@media \(width < 37\.5em\) \{\s*img \{\s*width: 132px;\s*height: 132px;/);
    });

    it("takes the picture from the brand folder's error file in the static task, with no second copy", () => {
        const name = /<img src="([^"]+)"/.exec(page)?.[1] ?? "";
        const task = read("build.gradle.kts");
        expect(task).toContain('include("error-dark.svg")');
        expect(task).toContain(`rename { "${name}" }`);
        expect(existsSync(resolve(webApp, "../docs/branding/mascot/svg/error-dark.svg"))).toBe(true);
        expect(existsSync(resolve(webApp, "src/jsMain/resources", name))).toBe(false);
    });

    it("keeps its base address and its exact policy, which the picture's address and the worker both rely on", () => {
        expect(page).toMatch(/<base href="\$\{webBasePath\}">/);
        const policy = /http-equiv="Content-Security-Policy"\s+content="([^"]*)"/.exec(page)?.[1];
        expect(policy).toBe(
            "default-src 'none'; img-src 'self'; style-src 'self'; font-src 'self'; base-uri 'self'; form-action 'none'",
        );
    });

    it("keeps the words the edge worker replaces, and a policy that lets the page draw its own picture", () => {
        expect(page).toContain("<title>Page not found | Braindance</title>");
        expect(page).toContain("<h1>This page rage-quit.</h1>");
        expect(page).toContain("img-src 'self'");
        expect(page).toContain("default-src 'none'");
    });

    it("says what the app's page not found says, and draws the giant 404 behind it for screen readers to skip", () => {
        expect(page).toContain(`<p class="eyebrow">${strings.status.notFoundCode}</p>`);
        expect(page).toContain(`<h1>${strings.status.notFoundTitle}</h1>`);
        expect(page).toContain(`<p class="lead">${strings.status.notFoundHint}</p>`);
        expect(page).toContain(
            `<div class="backdrop" aria-hidden="true"><span class="big">${strings.status.notFoundCodeNumber}</span></div>`,
        );
        expect(sheet).toMatch(/\.big \{[^}]*font-size: 35rem;[^}]*letter-spacing: -0\.05em;[^}]*color: #12161f;/);
        expect(sheet).toMatch(/@media \(width < 37\.5em\) \{[^@]*\.big \{\s*font-size: 14\.375rem;/);
    });
});
