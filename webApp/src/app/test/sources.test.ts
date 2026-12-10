// SPDX-License-Identifier: MPL-2.0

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

    it("S3: no network or storage calls; those belong to the Kotlin core", () => {
        const patterns = [
            new RegExp(word("\\bfet", "ch\\s*\\(")),
            new RegExp(word("XMLHttp", "Request")),
            new RegExp(word("\\bWeb", "Socket\\b")),
            new RegExp(word("local", "Storage")),
            new RegExp(word("session", "Storage")),
            new RegExp(word("document\\.", "cookie")),
            new RegExp(word("indexed", "DB")),
        ];
        expect(findings(patterns)).toEqual([]);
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
