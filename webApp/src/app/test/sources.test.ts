// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Source scans of webApp/src/app. The patterns are assembled from parts so this file does not match itself.

import { readdirSync, readFileSync, statSync } from "node:fs";
import { join, relative } from "node:path";
import { describe, expect, it } from "vitest";

const root = join(import.meta.dirname, "..");

function sources(folder: string = root): string[] {
    return readdirSync(folder).flatMap((name) => {
        const path = join(folder, name);
        if (statSync(path).isDirectory()) return sources(path);
        return /\.(ts|tsx|css|html)$/.test(name) ? [path] : [];
    });
}

function findings(patterns: RegExp[]): string[] {
    return sources().flatMap((file) => {
        const text = readFileSync(file, "utf8");
        return patterns.filter((pattern) => pattern.test(text)).map((pattern) => `${relative(root, file)}: ${pattern}`);
    });
}

const word = (...parts: string[]) => parts.join("");
const GOOGLE_COOKIES = "analytics/googleCookies.ts";

describe("Source scans", () => {
    it("S2: no unsafe DOM sinks or code from strings", () => {
        const patterns = [
            new RegExp(word("dangerously", "SetInnerHTML")),
            new RegExp(word("\\.inner", "HTML\\b")),
            new RegExp(word("\\.outer", "HTML\\b")),
            new RegExp(word("insertAdjacent", "HTML")),
            new RegExp(word("document\\.", "write")),
            new RegExp(word("\\bev", "al\\s*\\(")),
            new RegExp(word("new\\s+Fun", "ction\\s*\\(")),
            new RegExp(word("set(Timeout|Interval)\\s*\\(\\s*[\"'`]")),
            new RegExp(word("java", "script:"), "i"),
        ];
        expect(findings(patterns)).toEqual([]);
    });

    // This scans the text, so it cannot see an access that is computed, such as `window[name]` or a name built from
    // pieces at run time. The Biome rule on the same globals has the same blind spot. Review remains for that, and S3b
    // limits what the one store may name.
    it("S3: no network or storage calls, which the Kotlin core owns, except the preferences' own store", () => {
        const patterns = [
            new RegExp(word("\\bfet", "ch\\s*\\(")),
            new RegExp(word("XMLHttp", "Request")),
            new RegExp(word("\\bWeb", "Socket\\b")),
            new RegExp(word("session", "Storage")),
            new RegExp(word("document\\.", "cookie")),
            new RegExp(word("cookie", "Store")),
            new RegExp(word("indexed", "DB")),
        ];
        // The one file that deletes Google's two cookies may write a cookie, and S3c holds it to exactly that.
        expect(findings(patterns).filter((found) => !found.startsWith(GOOGLE_COOKIES))).toEqual([]);
        // The one file that may use local storage, and only for the theme, the library's view, the release whose notes
        // were opened, and the stage whose development note was closed.
        const storage = new RegExp(word("local", "Storage"));
        const users = sources()
            .filter((file) => storage.test(readFileSync(file, "utf8")))
            .map((file) => relative(root, file));
        expect(users.filter((file) => !file.startsWith("test/"))).toEqual(["bridge/preferences.ts"]);
    });

    it("S3b: the preferences' store never names a sign-in or session key, or any token", () => {
        const text = readFileSync(join(root, "bridge/preferences.ts"), "utf8");
        const named = [...text.matchAll(/["'`](braindance\.[A-Za-z]+)["'`]/g)].map((match) => match[1]);
        expect(named.sort()).toEqual([
            "braindance.analyticsChoice",
            "braindance.changelogSeen",
            "braindance.developmentNoteHidden",
            "braindance.libraryView",
            "braindance.lightTheme",
            "braindance.sidebarCollapsed",
            "braindance.theme",
        ]);
        for (const forbidden of [
            "signedIn",
            "passkeys",
            "returnTo",
            "token",
            "Token",
            "password",
            "secret",
            "cookie",
        ]) {
            expect(text, `the store names ${forbidden}`).not.toContain(forbidden);
        }
    });

    // The only code that may write a cookie is the function that deletes Google's two. Its code, without comments, is
    // compared with the function itself as text, so any change to what it does fails until someone changes this test on
    // purpose: another name, a value, a read of a cookie, a second function.
    it("S3c: the one file that touches cookies deletes Google's two and nothing else, and never reads one", () => {
        const text = readFileSync(join(root, GOOGLE_COOKIES), "utf8");
        const code = text
            .replace(/\/\*[\s\S]*?\*\//g, "")
            .replace(/^\s*\/\/.*$/gm, "")
            .split("\n")
            .filter((line) => line.trim() !== "")
            .join("\n")
            .trim();
        const dollar = "$";
        const expected = [
            "export function removeGoogleCookies(measurementId: string): void {",
            `    for (const name of ["_ga", \`_ga_${dollar}{measurementId.slice("G-".length)}\`]) {`,
            `        ${word("document.", "cookie")} = \`${dollar}{name}=; Max-Age=0; Path=/\`;`,
            "    }",
            "}",
        ].join("\n");
        expect(code).toBe(expected);
        // Biome's rule against writing a cookie is suppressed once in the app, in this file.
        const suppression = new RegExp(word("biome-ignore lint/suspicious/no", "DocumentCookie"), "g");
        const suppressed = sources().filter((file) => (readFileSync(file, "utf8").match(suppression) ?? []).length > 0);
        expect(suppressed.map((file) => relative(root, file))).toEqual([GOOGLE_COOKIES]);
        expect(text.match(suppression)).toHaveLength(1);
    });

    // A hint to the browser to open a connection, or to fetch a file, before anyone said yes: nothing may name Google's
    // hosts or Sentry's, in the page, in its components, or in the code that makes links.
    it("S5: no preconnect, prefetch or preload names Google or Sentry, so nothing is contacted before a yes", () => {
        const html = readFileSync(join(root, "../../index.html"), "utf8");
        const hint = new RegExp(word("(?:pre", "connect|dns-", "prefetch|prefetch|preload|modulepreload)"), "i");
        const hosts = /google|gstatic|doubleclick|sentry\.io|googletagmanager/i;
        const linksTo = (text: string) =>
            [...text.matchAll(/<link\b[^>]*>|rel\s*[=:]\s*["'`][^"'`]*["'`][^\n]*/gi)]
                .map((match) => match[0])
                .filter((tag) => hint.test(tag) && hosts.test(tag));
        expect(linksTo(html), "index.html").toEqual([]);
        const offenders = sources()
            .filter((file) => /\.(tsx?|html)$/.test(file) && !file.includes("/test/"))
            .filter((file) => linksTo(readFileSync(file, "utf8")).length > 0)
            .map((file) => relative(root, file));
        expect(offenders).toEqual([]);
    });

    it("S4: image addresses come from Kotlin. images.ts only formats them, and only it reaches fixture samples", () => {
        const text = readFileSync(join(root, "components/ui/images.ts"), "utf8");
        // No address is parsed, assembled, or rewritten here. The one template string joins an address and a width.
        for (const forbidden of [
            word("new\\s+", "URL"),
            word("https?", ":"),
            word("t_", "\\w"),
            word("\\.rep", "lace\\("),
            word("\\.slice", "\\("),
            word("\\.sub", "string\\("),
            word("\\.concat", "\\("),
            word("encodeURI", "Component"),
        ]) {
            expect(text, forbidden).not.toMatch(new RegExp(forbidden));
        }
        const placeholder = (inner: string) => `$${"{"}${inner}}`;
        const interpolating = [...text.matchAll(/`([^`\n]*\$\{[^`\n]*)`/g)].map((match) => match[1]);
        expect(interpolating).toEqual([
            `${placeholder("variant.url")} ${placeholder("IMAGE_WIDTH[variant.size.name]")}w`,
        ]);
        // The fixtures module is imported by images.ts alone, so a production build can leave it out.
        const importers = sources()
            .filter((file) => /fixtures\/fixtureImages["']/.test(readFileSync(file, "utf8")))
            .map((file) => relative(root, file));
        expect(importers.filter((file) => !file.startsWith("test/"))).toEqual(["components/ui/images.ts"]);
        // The stand-in a build without fixtures bundles has the one function images.ts calls, and draws nothing.
        const exported = (file: string) =>
            [...readFileSync(join(root, file), "utf8").matchAll(/^export (?:function|const) (\w+)/gm)].map((m) => m[1]);
        expect(exported("fixtures/noFixtureImages.ts")).toEqual(["sampleImageOrNull"]);
        expect(exported("fixtures/fixtureImages.ts")).toContain("sampleImageOrNull");
    });

    it("keeps the detail, sign-in, library, Home week, and settings words out of the first download: each generated module has one owner", () => {
        const importers = (module: string) =>
            sources()
                .filter((file) => /\.tsx?$/.test(file) && !file.includes("/generated/") && !file.includes("/test/"))
                .filter((file) =>
                    new RegExp(`generated/${module.replace(/\./g, "\\.")}"`).test(readFileSync(file, "utf8")),
                )
                .map((file) => relative(root, file));
        expect(importers("resourceStrings.detail")).toEqual(["components/detail/detailStrings.ts"]);
        expect(importers("resourceStrings.auth")).toEqual(["components/auth/authStrings.ts"]);
        expect(importers("resourceStrings.library")).toEqual(["components/library/libraryStrings.ts"]);
        expect(importers("resourceStrings.home")).toEqual(["components/browse/releasingThisWeekStrings.ts"]);
        expect(importers("resourceStrings.settings")).toEqual(["components/settings/settingsStrings.ts"]);
        // The initial module is for the words every page may use, so nothing in it came from the lazy ones.
        const initial = readFileSync(join(root, "generated/resourceStrings.ts"), "utf8");
        const lazy = [
            ...readFileSync(join(root, "generated/resourceStrings.detail.ts"), "utf8").matchAll(/export \w+ (\w+)/g),
            ...readFileSync(join(root, "generated/resourceStrings.auth.ts"), "utf8").matchAll(/export \w+ (\w+)/g),
            ...readFileSync(join(root, "generated/resourceStrings.library.ts"), "utf8").matchAll(/export \w+ (\w+)/g),
            ...readFileSync(join(root, "generated/resourceStrings.home.ts"), "utf8").matchAll(/export \w+ (\w+)/g),
            ...readFileSync(join(root, "generated/resourceStrings.settings.ts"), "utf8").matchAll(/export \w+ (\w+)/g),
        ].map((match) => match[1] ?? "");
        for (const name of lazy)
            expect(initial, `${name} is in the initial module`).not.toMatch(new RegExp(`export \\w+ ${name}\\b`));
    });

    it("finds the sources it scans", () => {
        expect(sources().length).toBeGreaterThan(30);
    });
});

describe("Motion", () => {
    it("drops every transition and animation with reduced motion, without !important", () => {
        const css = readFileSync(join(root, "styles/base.css"), "utf8");
        const block = css.slice(css.indexOf("@media (prefers-reduced-motion: reduce)"));
        expect(block).toMatch(/:not\(#bd-motion\),\s*:not\(#bd-motion\)::before,\s*:not\(#bd-motion\)::after\s*\{/);
        expect(block).toMatch(/transition: none;/);
        expect(block).toMatch(/animation: none;/);
    });

    it("gives every transition the motion token, so all of them take 120 ms", () => {
        const offenders = sources()
            .filter((file) => file.endsWith(".css") && !file.includes("static"))
            .flatMap((file) =>
                [...readFileSync(file, "utf8").matchAll(/transition:([^;]+);/g)]
                    .map((match) => match[1] ?? "")
                    .filter((value) => value.trim() !== "none" && /\d+m?s\b/.test(value.replace(/160ms/g, "")))
                    .map((value) => `${relative(root, file)}: ${value.trim()}`),
            );
        expect(offenders).toEqual([]);
    });
});
