// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/**
 * The releases of CHANGELOG.md, read when the changelog's code loads. The file is the one source of the release
 * notes: the GitHub releases and the Firebase notes are cut from it too. It is bundled as text with the pages that
 * show it, so every build carries the notes of its own release and of every earlier one.
 */

/** A platform a change is for, as the changelog's section headings name them. */
export type Platform = "Android" | "iOS" | "Web";

export const PLATFORMS: readonly Platform[] = ["Web", "Android", "iOS"];

/** One section of a release, such as "Android, iOS, and Web", with its changes in the order they are written. */
export interface ReleaseSection {
    heading: string;
    /** The platforms its heading names. None for "Website and documentation". */
    platforms: Platform[];
    changes: string[];
}

export interface ReleaseHighlight {
    title: string;
    body: string;
}

export interface Release {
    version: string;
    /** The release's day as the heading writes it, such as "2026-12-12". */
    isoDate: string;
    /** Its place in the history, counting from 1 for the first release. */
    number: number;
    /** A big release's title and the lead under it, written as "**Title.** Lead" under the heading. */
    title: string | null;
    lead: string | null;
    highlights: ReleaseHighlight[];
    sections: ReleaseSection[];
}

const HEADING = /^## (\d+\.\d+\.\d+) — (\d{4}-\d{2}-\d{2})$/;
const TITLED_LEAD = /^\*\*(.+?)\.\*\* (.+)$/s;
const HIGHLIGHT = /^\*\*(.+?)\.\*\* (.+)$/s;
const HIGHLIGHTS_HEADING = "Highlights";

/**
 * The dated releases in [text], newest first, as the file lists them. Unreleased notes are left out, since a build
 * never ships them as a release. A line that continues a bullet is indented, and joins it with a space.
 */
export function parseChangelog(text: string): Release[] {
    const blocks = text.split(/^(?=## )/m).slice(1);
    const dated = blocks.flatMap((block) => {
        const [headingLine = "", ...rest] = block.split("\n");
        const heading = HEADING.exec(headingLine.trim());
        return heading?.[1] && heading[2] ? [{ version: heading[1], isoDate: heading[2], body: rest }] : [];
    });
    return dated.map(({ version, isoDate, body }, index) => {
        const { lead, sections } = readBody(body);
        const titled = lead === null ? null : TITLED_LEAD.exec(lead);
        const highlights = sections.find((section) => section.heading === HIGHLIGHTS_HEADING);
        return {
            version,
            isoDate,
            number: dated.length - index,
            title: titled?.[1] ?? null,
            lead: titled?.[2] ?? lead,
            highlights: (highlights?.changes ?? []).flatMap((change) => {
                const match = HIGHLIGHT.exec(change);
                return match?.[1] && match[2] ? [{ title: match[1], body: match[2] }] : [];
            }),
            sections: sections.filter((section) => section !== highlights),
        };
    });
}

function readBody(lines: string[]): { lead: string | null; sections: ReleaseSection[] } {
    const leadLines: string[] = [];
    const sections: ReleaseSection[] = [];
    for (const line of lines) {
        const section = sections.at(-1);
        if (line.startsWith("### ")) {
            const heading = line.slice(4).trim();
            sections.push({ heading, platforms: platformsOf(heading), changes: [] });
        } else if (line.startsWith("- ")) {
            section?.changes.push(line.slice(2).trim());
        } else if (/^\s+\S/.test(line) && section && section.changes.length > 0) {
            section.changes[section.changes.length - 1] += ` ${line.trim()}`;
        } else if (!section && line.trim()) {
            leadLines.push(line.trim());
        }
    }
    return { lead: leadLines.length > 0 ? leadLines.join(" ") : null, sections };
}

// The platforms a heading names, in the order it names them: "Android, iOS, and Web" gives Android, iOS, Web.
function platformsOf(heading: string): Platform[] {
    return PLATFORMS.map((platform) => ({ platform, at: heading.search(new RegExp(`\\b${platform}\\b`)) }))
        .filter(({ at }) => at >= 0)
        .sort((first, second) => first.at - second.at)
        .map(({ platform }) => platform);
}

/** Every platform a release changed something for, in the order its headings first name them. */
export function platformsOfRelease(release: Release): Platform[] {
    return [...new Set(release.sections.flatMap((section) => section.platforms))];
}

/** How many changes a release lists, highlights left out, since each repeats a change below it. */
export function changeCount(release: Release): number {
    return release.sections.reduce((sum, section) => sum + section.changes.length, 0);
}

/** A big release opens with a title. Its mark in the release switcher says so. */
export function isBigRelease(release: Release): boolean {
    return release.title !== null;
}

/** The parts of a change's text, with the spans the file writes in backticks marked as code. */
export function textParts(text: string): Array<{ code: boolean; text: string }> {
    return text
        .split(/(`[^`]+`)/)
        .filter(Boolean)
        .map((part) =>
            part.startsWith("`") && part.endsWith("`") && part.length > 1
                ? { code: true, text: part.slice(1, -1) }
                : { code: false, text: part },
        );
}

const dayFormat = new Intl.DateTimeFormat("en-US", {
    month: "short",
    day: "numeric",
    year: "numeric",
    timeZone: "UTC",
});
const shortDayFormat = new Intl.DateTimeFormat("en-US", { month: "short", day: "numeric", timeZone: "UTC" });
const monthFormat = new Intl.DateTimeFormat("en-US", { month: "long", year: "numeric", timeZone: "UTC" });

function utcDay(isoDate: string): Date {
    return new Date(`${isoDate}T00:00:00Z`);
}

/** "Dec 12, 2026", the app's date style. The changelog's days are UTC days. */
export function dayLabel(isoDate: string): string {
    return dayFormat.format(utcDay(isoDate));
}

/** "Dec 12", for the switcher, where the month heading gives the year. */
export function shortDayLabel(isoDate: string): string {
    return shortDayFormat.format(utcDay(isoDate));
}

/** "December 2026", the switcher's month heading. */
export function monthLabel(isoDate: string): string {
    return monthFormat.format(utcDay(isoDate));
}
