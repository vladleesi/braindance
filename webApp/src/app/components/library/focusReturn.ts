// SPDX-License-Identifier: MPL-2.0

// The attributes that mark where focus may go when the button that opened the picker has left the page or is no longer
// shown: `data-game-control` (with the game's ID) on a game's buttons that open the picker, and `data-focus-fallback` on
// the list or table of games.

/**
 * Whether [element] is drawn: in the page, with no `display: none` on it or on anything above it, such as the cell
 * the table's fold hides, and not `visibility: hidden`. A browser's `focus()` does nothing on an element that is not
 * drawn, and the element stays in the page, so being connected says nothing. This reads the style and not the layout,
 * so it gives the same answer where nothing is laid out.
 */
export function isDrawn(element: HTMLElement): boolean {
    if (!element.isConnected) return false;
    for (let node: HTMLElement | null = element; node; node = node.parentElement) {
        if (getComputedStyle(node).display === "none") return false;
    }
    return getComputedStyle(element).visibility !== "hidden";
}

/** Whether a finger's screen leaves [element] unseen, as the style sheet does a "more" button it keeps for a keyboard. */
function isInvisibleToTouch(element: HTMLElement): boolean {
    return window.matchMedia("(pointer: coarse)").matches && Number(getComputedStyle(element).opacity) === 0;
}

/**
 * Gives focus back after the picker closes, to the first of these that takes it: the button that opened it, the same
 * game's other buttons on the page now (the phone row's, the table's "more" button), the list or table of games, and the
 * page's main area. Each must be drawn, and a button a finger cannot see is not one for the same game's. After each try
 * the focus is read, so one that did not take it hands on to the next. Focus never falls to the body.
 */
export function returnFocus(opener: HTMLElement | null, gameId: number) {
    const sameGame = [...document.querySelectorAll<HTMLElement>(`[data-game-control="${gameId}"]`)].filter(
        (control) => !isInvisibleToTouch(control),
    );
    const candidates = [
        opener,
        ...sameGame,
        ...document.querySelectorAll<HTMLElement>("[data-focus-fallback]"),
        document.getElementById("main"),
    ];
    for (const candidate of candidates) {
        if (!candidate || !isDrawn(candidate)) continue;
        candidate.focus({ preventScroll: true });
        if (document.activeElement === candidate) return;
    }
}

const TAB_STOPS =
    'a[href], button:not([disabled]), input:not([disabled]):not([type="hidden"]), select:not([disabled]), ' +
    "textarea:not([disabled]), iframe, [tabindex]";

/**
 * The control Tab reaches after [from] in the page's order, leaving out anything inside [skip]: the first one after it
 * that is drawn, enabled, not inert, and not taken out of the order by a negative `tabindex`. Null when none follows.
 * The app sets no positive `tabindex`, so the page's order is the document's.
 */
export function nextInTabOrder(from: HTMLElement, skip: HTMLElement | null): HTMLElement | null {
    for (const candidate of document.querySelectorAll<HTMLElement>(TAB_STOPS)) {
        if (!(from.compareDocumentPosition(candidate) & Node.DOCUMENT_POSITION_FOLLOWING)) continue;
        if (from.contains(candidate) || skip?.contains(candidate) || candidate.tabIndex < 0) continue;
        if (candidate.closest("[inert]") || !isDrawn(candidate)) continue;
        return candidate;
    }
    return null;
}
