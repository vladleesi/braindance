// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import {
    profileLinkBluesky,
    profileLinkReddit,
    profileLinkX,
    shareContentDescription,
    shareLinkCopied,
} from "../../generated/resourceStrings";

/** The words of the Share button and its menu. */
export const shareStrings = {
    share: "Share",
    shareThis: shareContentDescription,
    message: (title: string) => `${title} on Braindance`,
    linkCopied: shareLinkCopied,
    copyLink: "Copy link",
    targets: { Email: "Email", X: profileLinkX, Bluesky: profileLinkBluesky, Reddit: profileLinkReddit },
    linkNotCopied: "The link could not be copied.",
};

/** A place a link can be shared to when the browser has no share sheet. */
export type ShareTargetKind = "Email" | "X" | "Bluesky" | "Reddit";

/**
 * How a link was shared, as the shared code spells it: the system's sheet, a copy, or a target in lower case. The
 * shared code checks the word, and ignores any other.
 */
export type ShareMethodWord = "sheet" | "copy" | Lowercase<ShareTargetKind>;

/** What the system share sheet did with a link. */
export type ShareSheetResult =
    /** The sheet took the link. The browser cannot say whether it was sent. */
    | "shared"
    /** The user closed the sheet. */
    | "cancelled"
    /** There is no sheet, or it could not open, so the page offers its own ways to share. */
    | "unavailable";

export interface ShareTarget {
    kind: ShareTargetKind;
    /** What the shared code is told when this target is pressed. */
    method: Lowercase<ShareTargetKind>;
    /** Where [kind] opens, with the link and its text filled in. */
    url: string;
}

/** The web app's own origin, which build time gives; only links to it are shared. */
export function webOrigin(): string {
    return import.meta.env.VITE_WEB_ORIGIN ?? "";
}

/** Whether [url] is a link to this web app, so only the links the views give out are shared. */
export function isWebAppLink(url: string, origin: string = webOrigin()): boolean {
    return origin !== "" && url.startsWith(`${origin}/`);
}

/** The text encoded as a URL parameter, with the characters `encodeURIComponent` leaves, such as quotes, escaped. */
function encoded(text: string): string {
    return encodeURIComponent(text).replace(/[!'()*]/g, (char) => `%${char.charCodeAt(0).toString(16).toUpperCase()}`);
}

/**
 * Share addresses for a page of the web app, for browsers without a share sheet: an email draft and each network's
 * documented compose page. Each address opens a draft the user still sends, and none of the networks loads until the
 * user picks it. A link that is not to this web app has none.
 */
export function shareTargets(url: string, text: string, origin: string = webOrigin()): ShareTarget[] {
    if (!isWebAppLink(url, origin)) return [];
    const link = encoded(url);
    const message = encoded(text);
    return [
        { kind: "Email", method: "email", url: `mailto:?subject=${message}&body=${link}` },
        { kind: "X", method: "x", url: `https://x.com/intent/post?text=${message}&url=${link}` },
        { kind: "Bluesky", method: "bluesky", url: `https://bsky.app/intent/compose?text=${message}%20${link}` },
        { kind: "Reddit", method: "reddit", url: `https://www.reddit.com/submit?url=${link}&title=${message}` },
    ];
}

/**
 * Opens the system share sheet with [url] and [text] as its title, and tells [onResult] once what it did. Call it
 * directly from the click that asks to share: browsers open the sheet only during a user gesture. A link that is not
 * to this web app is `unavailable`, as in [shareTargets], and is never handed to the browser.
 */
export function openShareSheet(
    url: string,
    text: string,
    onResult: (result: ShareSheetResult) => void,
    origin: string = webOrigin(),
    share: Navigator["share"] | undefined = typeof navigator === "undefined"
        ? undefined
        : navigator.share?.bind(navigator),
): void {
    if (!isWebAppLink(url, origin) || !share) {
        onResult("unavailable");
        return;
    }
    let pending: Promise<void>;
    try {
        pending = share({ title: text, url });
    } catch {
        onResult("unavailable");
        return;
    }
    pending.then(
        () => onResult("shared"),
        (error: unknown) =>
            onResult(error instanceof DOMException && error.name === "AbortError" ? "cancelled" : "unavailable"),
    );
}
