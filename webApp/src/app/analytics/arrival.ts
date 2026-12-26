// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/** What the visit arrived with: the campaign in the address, and where the visitor came from. */
export interface Arrival {
    /** The campaign as a query string such as `utm_source=youtube&utm_campaign=launch`, or empty for none. */
    readonly campaign: string;
    /** The origin of the site that linked here, or empty for none, for ourselves and for sign-in pages of others. */
    readonly referrer: string;
}

export const NO_ARRIVAL: Arrival = { campaign: "", referrer: "" };

/**
 * The codes Braindance's own links use, a list for each name, in the order the campaign is written. Anything else is
 * dropped, so that an email address, a name or a phone number in a link never reaches Google. A new code needs a web
 * release, and `docs/analytics.md` says how to add one.
 */
const CAMPAIGN_CODES: ReadonlyArray<readonly [name: string, codes: ReadonlySet<string>]> = [
    ["utm_source", new Set(["youtube", "discord", "reddit", "x", "bluesky", "threads", "github", "email"])],
    ["utm_medium", new Set(["video", "social", "email"])],
    ["utm_campaign", new Set(["launch", "release_0_41"])],
    ["utm_content", new Set(["description", "pinned_comment"])],
];
/** The sites a sign-in goes through and comes back from: they are never where a visit came from. */
const SIGN_IN_HOSTS = ["accounts.google.com", "appleid.apple.com"];

/**
 * What the page was opened with, read once before the router rewrites the address, since every navigation drops the
 * query. [search] is the address's query, [referrer] the browser's, and [ownOrigins] this site's own origins and its
 * API's. Only the four `utm_*` names pass, each with one of its own codes exactly as written, and a value that is not
 * one of them is dropped alone. The first of a repeated name decides. The referrer is cut to its origin.
 */
export function readArrival(search: string, referrer: string, ownOrigins: readonly string[]): Arrival {
    const found = new URLSearchParams(search);
    const kept = new URLSearchParams();
    for (const [name, codes] of CAMPAIGN_CODES) {
        const value = found.get(name);
        if (value !== null && codes.has(value)) kept.set(name, value);
    }
    return { campaign: kept.toString(), referrer: externalOrigin(referrer, ownOrigins) };
}

function externalOrigin(address: string, ownOrigins: readonly string[]): string {
    try {
        const url = new URL(address);
        const outside =
            (url.protocol === "https:" || url.protocol === "http:") && !SIGN_IN_HOSTS.includes(url.hostname);
        return outside && !ownOrigins.includes(url.origin) ? url.origin : "";
    } catch {
        return "";
    }
}
