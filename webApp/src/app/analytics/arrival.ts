// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/** What the page was opened with, as the browser gave it. It stays in this page's memory and is never stored. */
export interface VisitEntry {
    /** The address's query as it was, which can hold anything someone put in a link. */
    readonly search: string;
    readonly referrer: string;
    /** This site's own origins and its API's, which are never where a visit came from. */
    readonly ownOrigins: readonly string[];
}

/** What the visit arrived with: the campaign in the address, and where the visitor came from. */
export interface Arrival {
    /** The campaign as a query string such as `utm_source=youtube&utm_campaign=launch`, or empty for none. */
    readonly campaign: string;
    /** The origin of the site that linked here, or empty for none, for ourselves and for sign-in pages of others. */
    readonly referrer: string;
}

/**
 * The codes Braindance's own links use, a list for each name, in the order the campaign is written. Anything else is
 * dropped, so that an email address, a name or a phone number in a link never reaches Google. A new code needs a web
 * release, and `docs/analytics.md` says how to add one.
 */
const CAMPAIGN_CODES: ReadonlyArray<readonly [name: string, codes: string]> = [
    [
        "utm_source",
        "youtube discord reddit x bluesky threads github habr devto medium hackernews producthunt press_kit newsletter email support sticker card android_app ios_app",
    ],
    ["utm_medium", "video social email referral offline app"],
    ["utm_campaign", "launch evergreen release_0_41 video_anticipated_2027 article_building_braindance"],
    [
        "utm_content",
        "description pinned_comment qr end_screen channel announcement welcome pinned post comment sidebar bio readme release_notes about body footer author_bio button signature",
    ],
];
/** The sites a sign-in goes through and comes back from: they are never where a visit came from. */
const SIGN_IN_HOSTS = ["accounts.google.com", "appleid.apple.com"];

/**
 * What Google may be told about how the visit arrived. Only the four `utm_*` names pass, each with one of its own codes
 * exactly as written, and a value that is not one of them is dropped alone. The first of a repeated name decides. The
 * referrer is cut to its origin.
 */
export function readArrival({ search, referrer, ownOrigins }: VisitEntry): Arrival {
    const found = new URLSearchParams(search);
    const kept = new URLSearchParams();
    for (const [name, codes] of CAMPAIGN_CODES) {
        const value = found.get(name);
        if (value !== null && codes.split(" ").includes(value)) kept.set(name, value);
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
