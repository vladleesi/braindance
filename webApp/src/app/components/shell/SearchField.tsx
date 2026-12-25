// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type KeyboardEvent, type RefObject, useEffect, useRef, useState } from "react";
import { useApp } from "../../bridge/AppContext";
import { useObservable } from "../../bridge/useObservable";
import { useLocation, useRouter } from "../../router/RouterContext";
import { strings } from "../../strings";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";

/**
 * The header's game search, sharing its text and results with Discover through Kotlin. Typing searches after a pause,
 * Enter opens the results on Discover, and Escape clears the field and leaves it. "/" focuses it when no other field
 * has focus, and Ctrl+K or ⌘K from anywhere.
 */
export function SearchField({ variant }: { variant: "desktop" | "mobile" | "page" }) {
    const app = useApp();
    const router = useRouter();
    const location = useLocation();
    const view = useObservable(app.search.state);
    const [text, setText] = useState(view.text);
    const input = useRef<HTMLInputElement>(null);

    // Follows the text when Discover or a clear changes it, but never while someone types here.
    useEffect(() => {
        if (document.activeElement !== input.current) setText(view.text);
    }, [view.text]);
    useSearchShortcuts(input);

    const change = (value: string) => {
        setText(value);
        app.search.setText(value);
    };
    const onKeyDown = (event: KeyboardEvent<HTMLInputElement>) => {
        if (event.key === "Enter" && !event.nativeEvent.isComposing) {
            event.preventDefault();
            app.search.submit();
            if (location.page?.kind.name !== "Discover") router.navigate(app.routes.discover());
        } else if (event.key === "Escape") {
            event.preventDefault();
            change("");
            input.current?.blur();
        }
    };
    return (
        <div className={classes("bd-search", `bd-search--${variant}`, text && "is-filled")}>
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
            />
            {text ? (
                <button
                    type="button"
                    className="bd-search__clear"
                    aria-label={strings.searchClear}
                    onClick={() => {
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

/** "/" focuses the field when no field has focus; Ctrl+K or ⌘K focuses it from anywhere. */
function useSearchShortcuts(input: RefObject<HTMLInputElement | null>) {
    useEffect(() => {
        const onKey = (event: globalThis.KeyboardEvent) => {
            const field = input.current;
            if (!field || event.defaultPrevented || event.isComposing) return;
            const commandK = (event.ctrlKey || event.metaKey) && !event.altKey && event.key.toLowerCase() === "k";
            if (commandK) {
                event.preventDefault();
                field.focus();
                field.select();
                return;
            }
            const slash = event.key === "/" && !event.ctrlKey && !event.metaKey && !event.altKey;
            if (slash && !isField(event.target)) {
                event.preventDefault();
                field.focus();
            }
        };
        document.addEventListener("keydown", onKey);
        return () => document.removeEventListener("keydown", onKey);
    }, [input]);
}

function isField(target: EventTarget | null): boolean {
    if (!(target instanceof HTMLElement)) return false;
    return target.isContentEditable || target.closest("input, textarea, select, [contenteditable='true']") !== null;
}
