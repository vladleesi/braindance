// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/** What the visit arrived with: the campaign in the address, and where the visitor came from. */
export interface Landing {
    /** The campaign as a query string such as `utm_source=youtube&utm_campaign=launch`, or empty for none. */
    readonly campaign: string;
    /** The origin of the site that linked here, or empty for none, for ourselves and for sign-in pages of others. */
    readonly referrer: string;
}

export const NO_LANDING: Landing = { campaign: "", referrer: "" };

const CAMPAIGN_NAMES = ["utm_source", "utm_medium", "utm_campaign", "utm_content", "utm_term"];
/** What a campaign value may be, so that an email address or a long text never passes. */
const CAMPAIGN_VALUE = /^[A-Za-z0-9._~ +-]{1,100}$/;
/** The sites a sign-in goes through and comes back from: they are never where a visit came from. */
const SIGN_IN_HOSTS = ["accounts.google.com", "appleid.apple.com"];

/**
 * What the page was opened with, read once before the router rewrites the address, since every navigation drops the
 * query. [search] is the address's query, [referrer] the browser's, and [ownOrigins] this site's own origins and its
 * API's. Only the five `utm_*` names with an allowed value pass, and the referrer is cut to its origin.
 */
export function readLanding(search: string, referrer: string, ownOrigins: readonly string[]): Landing {
    const found = new URLSearchParams(search);
    const kept = new URLSearchParams();
    for (const name of CAMPAIGN_NAMES) {
        const value = found.get(name);
        if (value !== null && CAMPAIGN_VALUE.test(value)) kept.set(name, value);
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
