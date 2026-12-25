// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type RefObject, useCallback, useEffect, useLayoutEffect, useRef, useState } from "react";
import { flushSync } from "react-dom";
import { useApp } from "../../bridge/AppContext";
import { useObservable } from "../../bridge/useObservable";
import { useLocation } from "../../router/RouterContext";
import { type HeaderField, useSearchShortcuts } from "./SearchField";
import { useMediaQuery } from "./useMediaQuery";

/** Under 1024 px the header has no room for the search field, so search is a round button that opens it. */
export const COMPACT_HEADER_QUERY = "(width < 64em)";

export interface HeaderSearch {
    /** Whether the header is the compact one, with a round button in place of the field. */
    compact: boolean;
    /** Whether the open field is showing in place of the links: the compact header, opened or on a results page. */
    open: boolean;
    /** The round button's ref, which takes focus back when the field closes. */
    buttonRef: RefObject<HTMLButtonElement | null>;
    /** Opens the field and focuses it. */
    openField(): void;
    /** What the field needs to report to the header, when it is the compact header's. */
    field: HeaderField;
}

/**
 * The header's search states. Wide, the field is always there and the shortcuts only focus it. Compact, it is closed
 * (a round button), open and empty, open with text, or showing results on Discover, where it stays open. The field is
 * in the page only while it shows, so the links it replaces leave the tab order, and a closed one cannot take focus.
 * Text and results stay in the shared search, which this never copies.
 *
 * [enabled] is false for the minimal header, which has no search: the shortcuts then do nothing.
 */
export function useHeaderSearch(enabled: boolean): HeaderSearch {
    const app = useApp();
    const location = useLocation();
    const view = useObservable(app.search.state);
    const compact = useMediaQuery(COMPACT_HEADER_QUERY) && enabled;
    const [opened, setOpened] = useState(false);
    // Focus in the field also keeps it open, so a window that shrinks under 1024 px with the field focused keeps it.
    const [focused, setFocused] = useState(false);
    const inputRef = useRef<HTMLInputElement>(null);
    const buttonRef = useRef<HTMLButtonElement>(null);
    // What to do to the field or the button once the next render has put it in the page.
    const pending = useRef<"field" | "button" | null>(null);

    const onResults = location.page?.kind.name === "Discover" && view.phase.name !== "Idle";
    const open = compact && (opened || focused || onResults);

    // The results went, such as Discover's own "Clear search" removing them: nothing keeps a compact field open, and
    // the button that was pressed is gone with the focus in either layout, so the page's title takes it.
    const hadResults = useRef(onResults);
    useEffect(() => {
        const ended = hadResults.current && !onResults;
        hadResults.current = onResults;
        if (!ended) return;
        if (inputRef.current && document.activeElement === inputRef.current) return;
        setOpened(false);
        setFocused(false);
        if (document.activeElement === document.body)
            document.querySelector<HTMLElement>("main h1")?.focus({ preventScroll: true });
    }, [onResults]);

    // The field's own search is about to open Discover, which keeps the field open for its results.
    const arriving = useRef(false);

    // A wide window forgets that the field was open.
    useEffect(() => {
        if (!compact) setOpened(false);
    }, [compact]);
    // A new page puts the field away, unless the field's own search opened it, or that page shows results.
    // biome-ignore lint/correctness/useExhaustiveDependencies: a new history entry is the trigger.
    useEffect(() => {
        if (arriving.current) {
            arriving.current = false;
            return;
        }
        setOpened(false);
        setFocused(false);
    }, [location.key]);

    useLayoutEffect(() => {
        const target = pending.current;
        pending.current = null;
        if (target === "field") inputRef.current?.focus();
        else if (target === "button") buttonRef.current?.focus();
    });

    const openField = useCallback(() => {
        pending.current = "field";
        setOpened(true);
    }, []);
    const closeField = useCallback(() => {
        pending.current = "button";
        setOpened(false);
        setFocused(false);
    }, []);

    useSearchShortcuts(
        enabled
            ? {
                  slash: () => reveal(compact, open, inputRef, setOpened, false),
                  find: () => reveal(compact, open, inputRef, setOpened, true),
              }
            : null,
    );

    return {
        compact,
        open,
        buttonRef,
        openField,
        field: {
            inputRef,
            compact,
            engage: () => {
                setFocused(true);
                if (compact) setOpened(true);
            },
            search: (opensPage) => {
                arriving.current = opensPage;
                setFocused(true);
                if (compact) setOpened(true);
            },
            leave: () => {
                setFocused(false);
                // An empty field with no results has nothing to keep open. One with text, or results, stays.
                if (compact && view.text === "" && !onResults) setOpened(false);
            },
            close: closeField,
        },
    };
}

/**
 * Brings the field up and focuses it in the same key press, so the first letter someone types goes into it. Opening it
 * is flushed first, because the field is not in the page until it is open.
 */
function reveal(
    compact: boolean,
    open: boolean,
    inputRef: RefObject<HTMLInputElement | null>,
    setOpened: (opened: boolean) => void,
    select: boolean,
) {
    if (compact && !open) flushSync(() => setOpened(true));
    const field = inputRef.current;
    if (!field) return;
    field.focus();
    if (select) field.select();
}
