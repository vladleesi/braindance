// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";

interface Rule {
    readonly conditions: string[];
    readonly selector: string;
    readonly declarations: Record<string, string>;
}

/** The sheet's rules in source order, each with the media conditions around it. Container queries are skipped. */
function rulesOf(css: string, conditions: string[] = []): Rule[] {
    const rules: Rule[] = [];
    let at = 0;
    while (at < css.length) {
        const open = css.indexOf("{", at);
        if (open < 0) break;
        let depth = 0;
        let close = open;
        for (; close < css.length; close++) {
            if (css[close] === "{") depth++;
            if (css[close] === "}" && --depth === 0) break;
        }
        const head = css.slice(at, open).trim();
        const body = css.slice(open + 1, close);
        if (head.startsWith("@media")) {
            rules.push(...rulesOf(body, [...conditions, head.slice("@media".length).trim()]));
        } else if (!head.startsWith("@")) {
            const declarations = Object.fromEntries(
                body
                    .split(";")
                    .map((declaration) => declaration.split(/:(.*)/s))
                    .filter(([name, value]) => name?.trim() && value !== undefined)
                    .map(([name, value]) => [name?.trim() ?? "", (value ?? "").trim()]),
            );
            for (const selector of head.split(",")) rules.push({ conditions, selector: selector.trim(), declarations });
        }
        at = close + 1;
    }
    return rules;
}

/**
 * Whether a media condition such as `(width < 47.5em)` or `(37.5em <= width < 56.25em)` holds at [width] px. A limit
 * is in `em`, taken as 16px, or in `px`. High contrast (`forced-colors`) is off, as for most visitors, and the pointer
 * is a mouse.
 */
function holds(condition: string, width: number): boolean {
    if (condition === "(forced-colors: active)" || condition === "(pointer: coarse)") return false;
    if (condition === "(hover: hover)") return true;
    const em = (text: string) => Number.parseFloat(text) * (text.endsWith("px") ? 1 : 16);
    const range = /^\((?:([\d.]+(?:em|px)) (<=|<) )?width(?: (<=|<|>=|>) ([\d.]+(?:em|px)))?\)$/.exec(condition);
    if (!range) throw new Error(`Unsupported condition ${condition}`);
    const [, low, lowOperator, operator, high] = range;
    if (low && lowOperator === "<=" && !(em(low) <= width)) return false;
    if (low && lowOperator === "<" && !(em(low) < width)) return false;
    if (!operator || !high) return true;
    const limit = em(high);
    return { "<": width < limit, "<=": width <= limit, ">=": width >= limit, ">": width > limit }[operator] ?? false;
}

/**
 * Reads a stylesheet of src/app, given by its path from there, as a browser would at a width. The returned function
 * gives the value that the last matching rule of an exact selector sets for a property at [width] px, or undefined when
 * no rule does. It follows only media queries on the width, in `em` or `px`, leaves out those for high contrast and for
 * touch, and takes `em` as 16 px, so it checks the measures a sheet states and not what the browser then lays out.
 */
export function cssAt(path: string): (width: number, selector: string, property: string) => string | undefined {
    const css = readFileSync(resolve(import.meta.dirname, "..", path), "utf8").replace(/\/\*[\s\S]*?\*\//g, "");
    const rules = rulesOf(css);
    return (width, selector, property) => {
        let found: string | undefined;
        for (const rule of rules) {
            if (rule.selector !== selector) continue;
            if (!rule.conditions.every((condition) => holds(condition, width))) continue;
            const value = rule.declarations[property];
            if (value !== undefined) found = value;
        }
        return found;
    };
}
