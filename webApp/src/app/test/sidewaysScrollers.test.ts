// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readdirSync, readFileSync, statSync } from "node:fs";
import { join, relative, resolve } from "node:path";
import { describe, expect, it } from "vitest";

const root = resolve(import.meta.dirname, "..");

function stylesheets(directory: string): string[] {
    return readdirSync(directory).flatMap((name) => {
        const path = join(directory, name);
        if (statSync(path).isDirectory()) return name === "test" || name === "design" ? [] : stylesheets(path);
        return name.endsWith(".css") ? [path] : [];
    });
}

/** Every rule that sets a sideways scroll, as its file and selector. */
function sidewaysScrollers(): string[] {
    return stylesheets(root).flatMap((path) => {
        const text = readFileSync(path, "utf8").replace(/\/\*[\s\S]*?\*\//g, "");
        return [...text.matchAll(/([^{}]+)\{([^{}]*)\}/g)]
            .filter(([, , declarations]) => /overflow-x:\s*(auto|scroll)/.test(declarations ?? ""))
            .map(([, selector]) => `${relative(root, path)} ${selector?.trim().replace(/\s+/g, " ")}`);
    });
}

describe("The sideways scrollers", () => {
    it("are the edge-to-edge utility and the two named exceptions, and nothing else", () => {
        const found = sidewaysScrollers();
        expect(found.sort()).toEqual(
            [
                // The utility, defined once.
                "styles/ui.css .bd-edge-scroll",
                // A control that scrolls inside its own pill, and the full screen media viewer's strip.
                "components/library/library.css .bd-lib-tabs__track",
                "components/media/media.css .bd-viewer__strip",
            ].sort(),
        );
    });

    it("bleed through the gutter on phones, and leave it to the column from 37.5em", () => {
        const ui = readFileSync(resolve(root, "styles/ui.css"), "utf8");
        const phones = ui.slice(ui.indexOf("@media (width < 37.5em)", ui.indexOf(".bd-edge-scroll {")));
        const block = phones.slice(
            phones.indexOf(".bd-edge-scroll {"),
            phones.indexOf("}", phones.indexOf(".bd-edge-scroll {")),
        );
        expect(block).toContain("margin-inline: calc(-1 * var(--bd-gutter));");
        expect(block).toContain("padding-inline: var(--bd-gutter);");
        expect(block).toContain("scroll-padding-inline: var(--bd-gutter);");
    });

    it("are used by the shelf, the filters, the media thumbnails, the library's chips, and Releases' week", () => {
        const uses = (path: string, className: string) =>
            expect(readFileSync(resolve(root, path), "utf8")).toContain(className);
        uses("components/browse/collections.tsx", "bd-edge-scroll");
        uses("pages/DiscoverPage.tsx", "bd-edge-scroll");
        uses("components/detail/GameSections.tsx", "bd-edge-scroll");
        uses("components/library/LibraryNav.tsx", "bd-edge-scroll");
        uses("components/browse/WeekList.tsx", "bd-edge-scroll");
    });
});
