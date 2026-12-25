// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/**
 * Tells every other page of this origin when the signed-in account changes, so the browser can throw away the pages it
 * kept in its back and forward cache.
 *
 * A page restored from that cache is painted from its last frame before any of its code runs, and the page cache guard
 * can only hide it afterwards: a probe of Chrome showed the old account's page on screen for about two frames when the
 * guard alone covered it. Chrome does not restore a cached page that has been sent a message on a channel it listens
 * to (`BroadcastChannelOnMessage`), so a page that left the cache signed in is loaded again, and nothing of the old
 * account is painted. The message carries no data, and only a page of this origin can send or hear it.
 *
 * The same message tells a page that is open. It compares the account it shows with the signed-in flag and loads again
 * if they differ (`pageCacheGuard.ts`). The message carries nothing, so hearing it reads no data from it. One account
 * per browser: a guest page, whose session is known, loads again when the flag names an account, so every tab shows
 * the account the browser holds. The page that made the change never hears its own message.
 *
 * The guard stays for the browsers that restore the page anyway, and for a change that sent no message.
 */

/** What a page needs of the browser's channel: to send the one message, and to stop listening. */
export interface AccountChannel {
    post(): void;
    close(): void;
}

export interface AccountWatchDeps {
    /** The signed-in account's ID, or null for a guest. */
    accountId: () => string | null;
    /** Whether the session is known. A page that is still starting is not changing its account. */
    settled: () => boolean;
    /** Calls the listener after each change of the session. Returns what stops it. */
    onSessionChange: (listener: () => void) => () => void;
    /** Null where the browser has no such channel. */
    channel: AccountChannel | null;
}

/** Posts when the account of a settled session changes, whether to another account, to none, or from none. */
export function watchAccount(deps: AccountWatchDeps): () => void {
    const { channel } = deps;
    if (channel === null) return () => {};
    let known: string | null | undefined;
    const check = () => {
        if (!deps.settled()) return;
        const now = deps.accountId();
        if (known !== undefined && now !== known) channel.post();
        known = now;
    };
    check();
    const stop = deps.onSessionChange(check);
    return () => {
        stop();
        channel.close();
    };
}

const CHANNEL_NAME = "braindance.account";

/**
 * The browser's channel for [watchAccount], or null where there is none. [onHeard] runs when another page of this
 * origin posts. It is told nothing of the message, which carries nothing to read. A page's own post never reaches it.
 */
export function browserAccountChannel(onHeard: () => void = () => {}): AccountChannel | null {
    if (typeof BroadcastChannel === "undefined") return null;
    let channel: BroadcastChannel;
    try {
        channel = new BroadcastChannel(CHANNEL_NAME);
    } catch {
        // Firefox refuses to build a channel when cookies and site data are blocked. The page must start without one.
        return null;
    }
    // A listener is also what makes Chrome load a page in its cache again when a message reaches the channel.
    channel.addEventListener("message", () => onHeard());
    return {
        post: () => channel.postMessage("account-changed"),
        close: () => channel.close(),
    };
}
