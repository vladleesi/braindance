// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type FocusEvent, type KeyboardEvent, type RefObject, useEffect, useRef, useState } from "react";
import { useApp } from "../../bridge/AppContext";
import { useObservable } from "../../bridge/useObservable";
import { useLocation, useRouter } from "../../router/RouterContext";
import { strings } from "../../strings";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { isComposing } from "../ui/isComposing";

/**
 * What the header owns of its field: the input, which it focuses from the shortcuts and the round button, and the
 * field's open state in the compact header. The field only reports and asks.
 */
export interface HeaderField {
    /** The field's input. */
    inputRef: RefObject<HTMLInputElement | null>;
    /**
     * Whether the header is the compact one, where the field was opened from a round button: it can be closed, and
     * Enter on empty text does nothing. The wide header keeps its field always.
     */
    compact: boolean;
    /** The field took focus, or its text changed, which keeps it open as long as it is in use. */
    engage(): void;
    /** Enter searched the text. [opensPage] is whether Discover opens next, which keeps the field open for the results. */
    search(opensPage: boolean): void;
    /** Focus left the field for something outside it. */
    leave(): void;
    /** Closes the field and returns focus to the round button, after the text was cleared when it was. */
    close(): void;
}

/**
 * The game search, sharing its text and results with Discover through Kotlin. Typing searches after a pause, Enter
 * opens the results on Discover, and Escape clears the field and leaves it. In the compact header the field opens
 * from a round button, and Escape, or Close once it is empty, puts it away again.
 */
export function SearchField({ variant, header }: { variant: "desktop" | "mobile" | "page"; header?: HeaderField }) {
    const app = useApp();
    const router = useRouter();
    const location = useLocation();
    const view = useObservable(app.search.state);
    const [text, setText] = useState(view.text);
    const ownInput = useRef<HTMLInputElement>(null);
    const input = header?.inputRef ?? ownInput;
    const closable = header?.compact === true;
    const wrapper = useRef<HTMLDivElement>(null);

    // Follows the text when Discover or a clear changes it, but never while someone types here.
    useEffect(() => {
        if (document.activeElement !== input.current) setText(view.text);
    }, [view.text, input]);
    // The header owns the shortcuts of its field, since it has to open it first. The other fields own their own.
    useSearchShortcuts(
        variant === "desktop" ? null : { slash: () => input.current?.focus(), find: () => selectField(input) },
    );

    const change = (value: string) => {
        setText(value);
        app.search.setText(value);
        header?.engage();
    };
    const onKeyDown = (event: KeyboardEvent<HTMLInputElement>) => {
        if (event.key === "Enter" && !isComposing(event.nativeEvent)) {
            event.preventDefault();
            // An empty compact field has nothing to search, so Enter leaves it open.
            if (closable && text.trim() === "") return;
            const opensPage = location.page?.kind.name !== "Discover";
            header?.search(opensPage);
            app.search.submit();
            if (opensPage) router.navigate(app.routes.discover());
        } else if (event.key === "Escape") {
            // Escape cancels an input method's composition first. It neither clears nor closes the field.
            if (isComposing(event.nativeEvent)) return;
            event.preventDefault();
            change("");
            if (closable) header?.close();
            else input.current?.blur();
        }
    };
    // Focus leaving the whole field, from the input or from its X, is leaving it. The window losing focus keeps the
    // element focused, and a move between the input and the X is not leaving.
    const onBlur = (event: FocusEvent<HTMLElement>) => {
        if (document.activeElement === event.target || wrapper.current?.contains(event.relatedTarget)) return;
        header?.leave();
    };
    const closing = closable && !text;
    return (
        <div
            ref={wrapper}
            className={classes(
                "bd-search",
                `bd-search--${variant}`,
                closable && "bd-search--open",
                text && "is-filled",
            )}
        >
            <Icon name="search" size={18} strokeWidth={1.8} />
            <input
                ref={input}
                className="bd-search__input"
                type="search"
                enterKeyHint="search"
                autoComplete="off"
                spellCheck={false}
                aria-label={strings.searchPlaceholder}
                placeholder={strings.searchPlaceholder}
                maxLength={app.search.maxLength}
                value={text}
                onChange={(event) => change(event.target.value)}
                onKeyDown={onKeyDown}
                onFocus={header?.engage}
                onBlur={onBlur}
            />
            {text || closing ? (
                <button
                    type="button"
                    className="bd-search__clear"
                    aria-label={closing ? strings.discover.closeSearch : strings.searchClear}
                    // A press must not take focus from the field: that would read as leaving it and close it.
                    onMouseDown={(event) => event.preventDefault()}
                    onBlur={onBlur}
                    onClick={() => {
                        if (closing) {
                            header?.close();
                            return;
                        }
                        change("");
                        input.current?.focus();
                    }}
                >
                    <Icon name="close" size={16} strokeWidth={2} />
                </button>
            ) : (
                variant === "desktop" && (
                    <span className="bd-search__key" aria-hidden="true">
                        /
                    </span>
                )
            )}
        </div>
    );
}

/** Focuses a search field and selects its text, as Ctrl+K and ⌘K do. */
function selectField(input: RefObject<HTMLInputElement | null>) {
    input.current?.focus();
    input.current?.select();
}

/** What a search shortcut does: "/" from outside a field, and Ctrl+K or ⌘K from anywhere. */
export interface SearchShortcuts {
    slash(): void;
    find(): void;
}

/**
 * "/" when no field has focus, and Ctrl+K or ⌘K from anywhere, run [shortcuts]. Nothing runs while a dialog is open,
 * which owns the keyboard, or with null, for a header that has no search. The key is taken only when something ran.
 */
export function useSearchShortcuts(shortcuts: SearchShortcuts | null) {
    const latest = useRef(shortcuts);
    latest.current = shortcuts;
    useEffect(() => {
        const onKey = (event: globalThis.KeyboardEvent) => {
            const run = latest.current;
            if (!run || event.defaultPrevented || isComposing(event) || dialogIsOpen()) return;
            const commandK = (event.ctrlKey || event.metaKey) && !event.altKey && event.key.toLowerCase() === "k";
            if (commandK) {
                event.preventDefault();
                run.find();
                return;
            }
            const slash = event.key === "/" && !event.ctrlKey && !event.metaKey && !event.altKey;
            if (slash && !isField(event.target)) {
                event.preventDefault();
                run.slash();
            }
        };
        document.addEventListener("keydown", onKey);
        return () => document.removeEventListener("keydown", onKey);
    }, []);
}

function dialogIsOpen(): boolean {
    return document.querySelector("dialog[open], [role='dialog'], [role='alertdialog']") !== null;
}

function isField(target: EventTarget | null): boolean {
    if (!(target instanceof HTMLElement)) return false;
    return target.isContentEditable || target.closest("input, textarea, select, [contenteditable='true']") !== null;
}
