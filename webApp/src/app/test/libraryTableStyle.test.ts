// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { cssAt } from "../testing/cssAt";

const css = readFileSync(resolve(import.meta.dirname, "../components/library/library.css"), "utf8");
const styles = readFileSync(resolve(import.meta.dirname, "../styles/base.css"), "utf8");

/** The text of the first `@media` or `@container` block whose condition is [condition], braces balanced. */
function block(condition: string, sheet = css): string {
    const start = sheet.indexOf(condition);
    expect(start, `a block for ${condition}`).toBeGreaterThanOrEqual(0);
    const open = sheet.indexOf("{", start);
    let depth = 0;
    for (let at = open; at < sheet.length; at += 1) {
        if (sheet[at] === "{") depth += 1;
        if (sheet[at] === "}") depth -= 1;
        if (depth === 0) return sheet.slice(open + 1, at);
    }
    throw new Error(`an unclosed block for ${condition}`);
}

/** The text of every block whose condition is [condition]. */
function blocks(condition: string): string[] {
    const found: string[] = [];
    for (let from = css.indexOf(condition); from >= 0; from = css.indexOf(condition, from + 1)) {
        found.push(block(condition, css.slice(from)));
    }
    return found;
}

/** The declarations of every rule in [sheet] with exactly the selector [selector], joined, so a later rule counts. */
function rule(selector: string, sheet = css): string {
    const escaped = selector.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
    const found = [...sheet.matchAll(new RegExp(`(?:^|\\n)[ \\t]*${escaped} \\{([^}]*)\\}`, "g"))];
    expect(found.length, `a rule for ${selector}`).toBeGreaterThan(0);
    return found.map((match) => match[1]).join("\n");
}

function px(declarations: string, property: string): number {
    const found = declarations.match(new RegExp(`(?:^|[\\s;])${property}: (-?\\d+)px`));
    expect(found, `${property} in px`).not.toBeNull();
    return Number(found?.[1]);
}

/** "Completed" in the pill's 13px label, which is the longest status. */
const LONGEST_STATUS_LABEL_PX = 74;
/** The status mark and the chevron of the pill, which are both 14px icons. */
const PILL_ICON_PX = 14;
/** The row's cover and the gap after it, which the folded pill's cell leaves free. */
const COVER_AND_GAP_PX = 62;
const SECOND_COLUMN = "max(190px, 11.875rem)";
const ADDED_COLUMN = "max(130px, 8.125rem)";

// jsdom lays nothing out, so these hold the numbers and rules the table's layout depends on. Chrome shows the layout.
describe("The library table's style sheet", () => {
    it("lays every row out on the design's four columns, with the header on the same ones", () => {
        const row = rule(".bd-lib-tr");
        expect(row).toContain("display: grid;");
        expect(row).toContain(`grid-template-columns: minmax(0, 1fr) ${SECOND_COLUMN} ${ADDED_COLUMN} 40px;`);
        expect(px(row, "gap")).toBe(16);
        expect(row).toContain("padding: 8px;");
        const head = rule(".bd-lib-tr--head");
        expect(head).toContain("padding: 0 8px 10px;");
        expect(head).toContain("font-size: 0.75rem;");
        expect(head).toContain("font-weight: 600;");
        expect(head).toContain("border-top: 0;");
    });

    it("rules every row with a 1px line above it, so a row is 81px: line, 64px cover, 8px above and below", () => {
        expect(px(rule(".bd-lib-tr"), "border-top")).toBe(1);
        const cover = rule(".bd-lib-row__cover");
        expect([px(cover, "width"), px(cover, "height")]).toEqual([48, 64]);
        const skeleton = rule(".bd-lib-skel--cover");
        expect([px(skeleton, "width"), px(skeleton, "height")]).toEqual([48, 64]);
        expect(rule(".bd-lib-tr")).toContain("align-items: center;");
    });

    it("draws the placeholders in the sizes of what replaces them", () => {
        expect([px(rule(".bd-lib-skel--pill"), "width"), px(rule(".bd-lib-skel--pill"), "height")]).toEqual([118, 36]);
        expect([px(rule(".bd-lib-skel--text"), "width"), px(rule(".bd-lib-skel--text"), "height")]).toEqual([96, 14]);
        expect([px(rule(".bd-lib-skel--date"), "width"), px(rule(".bd-lib-skel--date"), "height")]).toEqual([88, 14]);
        expect(px(rule(".bd-lib-skel--title"), "height")).toBe(15);
        expect(px(rule(".bd-lib-skel--meta"), "height")).toBe(12);
    });

    it("draws a phone's placeholder rows at the loaded pitch: 1px line, 48 by 64 block, 8px above and below", () => {
        const row = rule(".bd-lib-skel-row");
        expect(row).toContain("padding: 8px 0;");
        expect(px(row, "border-top")).toBe(1);
        expect(px(row, "gap")).toBe(12);
        const loaded = rule(".bd-lib-card--row .bd-card");
        // 8px above and below, as the placeholder. The right side holds the row's button.
        expect(loaded).toContain("padding: 8px 52px 8px 0;");
        const bars = rule(".bd-lib-skel-text");
        expect(px(bars, "gap")).toBe(9);
    });

    it("folds the second column into the line under the title when the title would get less than 10rem", () => {
        const table = rule(".bd-lib-table");
        expect(table).toContain("container-type: inline-size;");
        // The title's room is the table's width less the padding, the gaps, the three other columns and the cover.
        const condition = `@container (width < calc(10rem + 166px + ${SECOND_COLUMN} + ${ADDED_COLUMN}))`;
        const narrow = block(condition);
        // 166 is 16 of padding, 3 gaps of 16, the 40px of buttons, and the cover with its gap (48 + 14).
        expect(16 + 3 * 16 + 40 + 48 + 14).toBe(166);
        expect(rule(".bd-lib-tr", narrow)).toContain(`grid-template-columns: minmax(0, 1fr) ${ADDED_COLUMN} 40px;`);
        expect(rule(".bd-lib-th--second", narrow)).toContain("display: none;");
        expect(rule(".bd-lib-row__second", narrow)).toContain("display: none;");
        expect(rule(".bd-lib-row__fold", narrow)).toContain("display: inline;");
        // The line shows nothing of the fold until then.
        expect(rule(".bd-lib-row__fold")).toContain("display: none;");
    });

    it("keeps the pill for a finger where the status folds away, and folds the wishlist and lists to text", () => {
        const condition = `@container (width < calc(10rem + 166px + ${SECOND_COLUMN} + ${ADDED_COLUMN}))`;
        const touch = block("@media (pointer: coarse)", block(condition));
        const status = '.bd-lib-table[data-second="status"]';
        const second = rule(`${status} .bd-lib-row__second`, touch);
        expect(second).toContain("display: flex;");
        expect(second).toContain("grid-column: 1;");
        expect(second).toContain("align-self: end;");
        // Every item is placed by hand, since an item placed over another's cell would push the auto-placed ones away.
        for (const [part, column] of [
            ["game", 1],
            ["added", 2],
            ["actions", 3],
        ] as const) {
            expect(rule(`${status} .bd-lib-row__${part}`, touch)).toContain(`grid-column: ${column};`);
        }
        // The line under the title gives its place to the pill, and the other two kinds have no rule here.
        expect(rule(`${status} .bd-lib-row .bd-card__meta`, touch)).toContain("display: none;");
        expect(touch).not.toContain('data-second="release"');
        expect(touch).not.toContain('data-second="yours"');
        // The more button stays out of a finger's way, so this pill is the only way to change a status there.
        expect(blocks("@media (pointer: coarse)").join("\n")).toContain("pointer-events: none;");
    });

    it("keeps a header and a cell in the accessibility tree together, for each column, in every layout", () => {
        const condition = `@container (width < calc(10rem + 166px + ${SECOND_COLUMN} + ${ADDED_COLUMN}))`;
        const folded = block(condition);
        const touch = block("@media (pointer: coarse)", folded);
        const base = css.replace(folded, "");
        const mouseFolded = folded.replace(touch, "");
        /** The last `display` that [selector] gets in the layers, with the kind's own rules after the plain ones. */
        const displayOf = (selector: string, kind: string, layers: string[]): string | undefined => {
            let value: string | undefined;
            for (const layer of layers) {
                for (const name of [selector, `.bd-lib-table[data-second="${kind}"] ${selector}`]) {
                    const escaped = name.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
                    for (const match of layer.matchAll(new RegExp(`(?:^|\\n)[ \\t]*${escaped} \\{([^}]*)\\}`, "g"))) {
                        const display = match[1]?.match(/(?:^|[\s;])display: ([a-z-]+);/);
                        if (display) value = display[1];
                    }
                }
            }
            return value;
        };
        const layouts: Record<string, string[]> = {
            unfolded: [base],
            "folded, mouse": [base, mouseFolded],
            "folded, touch": [base, mouseFolded, touch],
        };
        for (const kind of ["status", "release", "yours"]) {
            for (const [layout, layers] of Object.entries(layouts)) {
                const header = displayOf(".bd-lib-th--second", kind, layers) !== "none";
                const cell = displayOf(".bd-lib-row__second", kind, layers) !== "none";
                expect(header, `${kind}, ${layout}: the second column's header and cell`).toBe(cell);
            }
        }
        // The pill's cell is there for a finger, so its header is too, out of sight (display: none would take it out).
        const hidden = rule('.bd-lib-table[data-second="status"] .bd-lib-th--second', touch);
        expect(hidden).toContain("position: absolute;");
        expect(hidden).toContain("clip-path: inset(50%);");
    });

    it("gives the pill of a folded row its own line under the title, so the row grows with the text", () => {
        const condition = `@container (width < calc(10rem + 166px + ${SECOND_COLUMN} + ${ADDED_COLUMN}))`;
        const touch = block("@media (pointer: coarse)", block(condition));
        const status = '.bd-lib-table[data-second="status"]';
        // The title's column keeps the pill's 36px, and 4px more, under the title, so the cell is as tall as both.
        const room = px(rule(`${status} .bd-lib-row__text`, touch), "padding-bottom");
        expect(room).toBeGreaterThanOrEqual(36 + 4);
        // The 64px cover and that room fit the 64px of an unfolded row at the default text size: title 23, room 40.
        expect(23 + room).toBeLessThanOrEqual(64);
        expect(rule(`${status} .bd-lib-row__second`, touch)).toContain("align-self: end;");
        expect(rule(`${status} .bd-lib-row__link`, touch)).toContain("align-items: flex-start;");
    });

    it("gives the placeholders of a folded touch row the loaded row's height, at any text size", () => {
        const condition = `@container (width < calc(10rem + 166px + ${SECOND_COLUMN} + ${ADDED_COLUMN}))`;
        const touch = block("@media (pointer: coarse)", block(condition));
        const status = '.bd-lib-table[data-second="status"]';
        // The loaded row's cell is the title's line, 1.5 times 15px, and the pill's room, which is padding.
        const room = px(rule(`${status} .bd-lib-row__text`, touch), "padding-bottom");
        const placeholder = rule(`${status} .bd-lib-skel-game`, touch);
        expect(placeholder).toContain(`min-height: calc(1.40625rem + ${room}px);`);
        expect(1.5 * 0.9375).toBe(1.40625);
        expect(rule(`${status} .bd-lib-skel--meta`, touch)).toContain("display: none;");
        // The bars sit at the top of the cell, as the loaded title does, with the pill's bar under them.
        expect(placeholder).toContain("align-items: flex-start;");
        // Its pill bar is in the cell the loaded pill is in, and the pill's cell is the same class.
        expect(rule(`${status} .bd-lib-row__second`, touch)).toContain("grid-column: 1;");
    });

    it("sizes the table's placeholders with the text, as the loaded row's title and line are", () => {
        // The loaded row's text column: the title's line and the meta's line, each 1.5 times its font size, and the gap.
        const title = rule(".bd-lib-row .bd-card__title");
        const line = rule(".bd-lib-row .bd-card__meta");
        const rem = (declarations: string) => Number(declarations.match(/font-size: ([\d.]+)rem;/)?.[1]);
        const gap = px(rule(".bd-lib-row__text"), "gap");
        const lineHeight = Number(styles.match(/line-height: ([\d.]+);/)?.[1]);
        expect(lineHeight).toBe(1.5);
        const height = (rem(title) + rem(line)) * lineHeight;
        expect(height).toBe(2.625);
        // The placeholder's cell is at least that tall, so it grows with the browser's text size as the row does.
        expect(rule(".bd-lib-skel-game")).toContain(`min-height: calc(${height}rem + ${gap}px);`);
    });

    it("puts the year at the end of the title's line for a finger, where the status folds away", () => {
        const condition = `@container (width < calc(10rem + 166px + ${SECOND_COLUMN} + ${ADDED_COLUMN}))`;
        const touch = block("@media (pointer: coarse)", block(condition));
        const status = '.bd-lib-table[data-second="status"]';
        // The line's own box is gone, so its year is an item of the title's row, and the fold's words are not drawn.
        expect(rule(`${status} .bd-lib-row .bd-card__meta.bd-lib-row__line`, touch)).toContain("display: contents;");
        expect(rule(`${status} .bd-lib-row__fold`, touch)).toContain("display: none;");
        expect(rule(`${status} .bd-lib-row__fold + .bd-lib-row__year::before`, touch)).toContain("content: none;");
        const text = rule(`${status} .bd-lib-row__text`, touch);
        expect(text).toContain("flex-direction: row;");
        // The title gives way with its ellipsis, and the year never does.
        expect(rule(`${status} .bd-lib-row .bd-card__title`, touch)).toContain("min-width: 0;");
        const year = rule(`${status} .bd-lib-row__year`, touch);
        expect(year).toContain("flex: none;");
        expect(year).toContain("white-space: nowrap;");
        // The row is as tall as before: the pill's room is still under the line.
        expect(px(text, "padding-bottom")).toBeGreaterThanOrEqual(40);
        // Nothing changes outside the touch fold: not before the fold's query, and not in it outside its touch block.
        expect(css.slice(0, css.indexOf(condition))).not.toContain("bd-lib-row__line");
        expect(block(condition).replace(touch, "")).not.toContain("bd-lib-row__line");
    });

    it("shows no 'Sort' word on a phone, and keeps it in the accessibility tree", () => {
        const phone = blocks("@media (width < 37.5em)").join("\n");
        const label = rule(".bd-lib-sort__label", phone);
        // Hidden from sight only: display: none or visibility: hidden would take it out of the tree, and with it the
        // select's name. So it is exactly what the page's own visually hidden words are, which a screen reader reads.
        const declarationsOf = (text: string) =>
            text
                .split(";")
                .map((declaration) => declaration.trim())
                .filter(Boolean)
                .sort();
        expect(declarationsOf(label)).toEqual(declarationsOf(rule(".bd-visually-hidden", styles)));
        // A computer keeps the word: nothing outside a phone's rules hides it.
        let outside = css;
        for (const phoneBlock of blocks("@media (width < 37.5em)")) outside = outside.replace(phoneBlock, "");
        expect(outside).not.toContain(".bd-lib-sort__label");
    });

    it('leaves the pill untrimmed in the touch fold, whose narrowest cell holds "Completed" whole at 600 and 900 px', () => {
        const condition = `@container (width < calc(10rem + 166px + ${SECOND_COLUMN} + ${ADDED_COLUMN}))`;
        // Nothing in a finger's fold styles the pill: its padding and gap are its own everywhere.
        expect(block("@media (pointer: coarse)", block(condition))).not.toContain(".bd-lib-pill");
        const pill = rule(".bd-lib-pill");
        const [right = 0, left = 0] = (pill.match(/padding: 0 (\d+)px 0 (\d+)px;/)?.slice(1) ?? []).map(Number);
        // The border, the padding, the mark, the words and the chevron, with two gaps between the three.
        const pillWidth =
            2 * px(pill, "border") + left + right + 2 * PILL_ICON_PX + LONGEST_STATUS_LABEL_PX + 2 * px(pill, "gap");
        const gutterAt = cssAt("styles/tokens.css");
        const layoutAt = cssAt("components/library/library.css");
        for (const width of [600, 900]) {
            const gutter = px(`gutter: ${gutterAt(width, ":root", "--bd-gutter")};`, "gutter");
            // A wide window has the 224px side column and its gap beside the content, and a narrow one has neither.
            const columns = layoutAt(width, ".bd-lib-layout", "grid-template-columns") ?? "";
            const side = columns.startsWith("minmax") ? 0 : Number.parseFloat(columns);
            const columnGap =
                side === 0 ? 0 : Number.parseFloat(layoutAt(width, ".bd-lib-layout", "gap")?.split(" ")[1] ?? "");
            const table = width - 2 * gutter - side - columnGap;
            // The row's padding, the three gaps of the folded grid's two, the added and buttons columns, then the
            // pill sits under the title, past the cover and its gap.
            const cell = table - 2 * 8 - 2 * 16 - 130 - 40 - COVER_AND_GAP_PX;
            expect(cell, `the pill's cell at ${width}px`).toBeGreaterThanOrEqual(pillWidth);
        }
    });

    it("gives the phone's placeholders the loaded rows' height at any text size", () => {
        const base = readFileSync(resolve(import.meta.dirname, "../styles/browse.css"), "utf8");
        const ui = readFileSync(resolve(import.meta.dirname, "../styles/ui.css"), "utf8");
        const rem = (declarations: string) => Number(declarations.match(/font-size: ([\d.]+)rem;/)?.[1]);
        // The loaded phone row's text column: the title's line (1.35 in a card) and the meta's (1.5), and the gap.
        const lineHeight = Number(
            rule(".bd-card--two-lines .bd-card__title", base).match(/line-height: ([\d.]+);/)?.[1],
        );
        expect(lineHeight).toBe(1.35);
        const gap = px(rule(".bd-card__text", ui), "gap");
        const height =
            rem(rule(".bd-lib-grid--rows .bd-card__title")) * lineHeight +
            rem(rule(".bd-lib-grid--rows .bd-card__meta")) * 1.5;
        expect(height).toBe(2.484375);
        expect(rule(".bd-lib-skel-row .bd-lib-skel-text")).toContain(`min-height: calc(${height}rem + ${gap}px);`);
    });

    it("rules the end of the table and of the phone's rows with the row's line", () => {
        for (const selector of [".bd-lib-table__end", ".bd-lib-skeleton-rows", ".bd-lib-grid--rows"]) {
            const declarations = rule(selector);
            expect(declarations, selector).toMatch(
                /(background: var\(--bd-line\)|border-bottom: 1px solid var\(--bd-line\))/,
            );
        }
        expect(px(rule(".bd-lib-table__end"), "height")).toBe(1);
    });

    it("keeps the date on one line, and the title on one line with an ellipsis", () => {
        expect(rule(".bd-lib-row__added")).toContain("white-space: nowrap;");
        const title = rule(".bd-lib-row .bd-card__title");
        expect(title).toContain("white-space: nowrap;");
        expect(title).toContain("text-overflow: ellipsis;");
        // The date's piece never splits. The status's may wrap at the largest text sizes, and is cut off by nothing.
        expect(rule(".bd-lib-meta__date")).toContain("white-space: nowrap;");
        expect(rule(".bd-lib-meta__part")).not.toContain("white-space: nowrap;");
    });

    it("opens the game from anywhere in the row but the pill and the more button, and fills the row on hover", () => {
        expect(rule(".bd-lib-row")).toContain("position: relative;");
        const overlay = rule(".bd-lib-row__link::after");
        expect(overlay).toContain("position: absolute;");
        expect(overlay).toContain("inset: 0;");
        for (const control of [".bd-lib-pill", ".bd-lib-row__more"]) {
            const declarations = rule(control);
            expect(declarations, control).toContain("position: relative;");
            expect(declarations, control).toContain("z-index: 1;");
        }
        const hoverAt = css.indexOf(".bd-lib-row:hover::before");
        expect(rule(".bd-lib-row:hover::before")).toContain("background: var(--bd-control);");
        // Only for a pointer that hovers, so a touch does not leave a row filled.
        const before = css.slice(0, hoverAt);
        expect(before.lastIndexOf("@media (hover: hover)")).toBeGreaterThan(before.lastIndexOf("\n}\n"));
        const fill = rule(".bd-lib-row::before");
        expect(fill).toContain("position: absolute;");
        expect(fill).toContain("inset: 1px 0 0;");
    });

    it("sizes the pill at 36px with a 44px target measured from its outer edge, and keeps it for a finger", () => {
        const pill = rule(".bd-lib-pill");
        expect(px(pill, "height")).toBe(36);
        // The target is a box from the pill's padding box, which is inside its border, so the border counts.
        const border = px(pill, "border");
        const reach = -px(rule(".bd-lib-pill::before"), "inset");
        expect(36 + 2 * (reach - border), "the target's height from the pill's outer edge").toBe(44);
        const coarse = blocks("@media (pointer: coarse)")
            .join("\n")
            .replace(/\/\*[\s\S]*?\*\//g, "");
        // A finger's rules do not style the pill at all, so nothing hides it, empties it, trims it or shrinks its target.
        const pillRules = new Map(
            [...coarse.matchAll(/([^{}]+)\{([^}]*)\}/g)]
                .filter((match) => match[1]?.includes(".bd-lib-pill"))
                .map((match) => [
                    match[1]?.trim() ?? "",
                    (match[2] ?? "")
                        .split(";")
                        .map((declaration) => declaration.split(":")[0]?.trim())
                        .filter(Boolean)
                        .sort(),
                ]),
        );
        expect([...pillRules]).toEqual([]);
        // The more button stays out of a finger's way, as it was.
        expect(rule(".bd-lib-row .bd-lib-row__more", coarse)).toContain("pointer-events: none;");
    });

    it("turns an arrow over for an ascending column", () => {
        expect(rule('.bd-lib-th[aria-sort="ascending"] .bd-lib-th__arrow')).toContain("transform: rotate(180deg);");
    });

    it("keeps a phone's date in one piece and wraps its line only between its parts", () => {
        const line = rule(".bd-lib-meta");
        expect(line).toContain("display: flex;");
        expect(line).toContain("flex-wrap: wrap;");
        expect(rule(".bd-lib-meta__date")).toContain("white-space: nowrap;");
    });

    it("fills a hovered row with square corners, which meet the dividers between the rows", () => {
        expect(rule(".bd-lib-row::before")).not.toContain("border-radius");
        expect(rule(".bd-lib-row::before")).toContain("inset: 1px 0 0;");
        expect(rule(".bd-lib-card--row .bd-card")).toContain("border-radius: 0;");
    });
});
