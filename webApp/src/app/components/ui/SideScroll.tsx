// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type ReactNode, useCallback, useEffect, useRef, useState } from "react";
import { useMediaQuery } from "../shell/useMediaQuery";
import { IconButton } from "./Button";

/**
 * A mouse or trackpad that can hover: the pointer that has no sideways swipe or scroll wheel tilt to rely on. Touch
 * screens, and so phones and tablets, swipe a row instead.
 */
const PRECISE_POINTER = "(hover: hover) and (pointer: fine)";

/** How far one press moves a row: most of what it shows, so the last card seen stays in view for context. */
const PAGE_FRACTION = 0.8;

/**
 * Previous and Next for a row that scrolls sideways. Give [rowRef] to the scrolling element and place [controls] in
 * the row's header. The controls show only with a precise pointer and only while the row is wider than its space, so
 * a row that fits, a phone, or a touch screen shows none.
 */
export function useSideScroll(labels: { previous: string; next: string }): {
    rowRef: (element: HTMLElement | null) => void;
    controls: ReactNode;
} {
    const precise = useMediaQuery(PRECISE_POINTER);
    const reduced = useMediaQuery("(prefers-reduced-motion: reduce)");
    const row = useRef<HTMLElement | null>(null);
    const [observe, edges] = useScrollEdges();
    const rowRef = useCallback(
        (element: HTMLElement | null) => {
            row.current = element;
            observe(element);
        },
        [observe],
    );
    const scroll = (direction: 1 | -1) => {
        const element = row.current;
        if (!element || (direction < 0 ? edges.start : edges.end)) return;
        element.scrollBy({
            left: direction * element.clientWidth * PAGE_FRACTION,
            behavior: reduced ? "auto" : "smooth",
        });
    };
    const overflows = !(edges.start && edges.end);
    const controls =
        precise && overflows ? (
            <div className="bd-scroll-buttons">
                <ScrollButton
                    icon="chevronLeft"
                    label={labels.previous}
                    atEdge={edges.start}
                    onClick={() => scroll(-1)}
                />
                <ScrollButton icon="chevronRight" label={labels.next} atEdge={edges.end} onClick={() => scroll(1)} />
            </div>
        ) : null;
    return { rowRef, controls };
}

/**
 * Previous or Next for a row that scrolls sideways. At the row's end it reads as unavailable but keeps focus, so a
 * keyboard user who pressed it to the end is not dropped to the top of the page.
 */
function ScrollButton({
    icon,
    label,
    atEdge,
    onClick,
}: {
    icon: "chevronLeft" | "chevronRight";
    label: string;
    atEdge: boolean;
    onClick: () => void;
}) {
    return (
        <IconButton
            icon={icon}
            label={label}
            tone="filled"
            iconSize={18}
            iconStrokeWidth={2}
            aria-disabled={atEdge || undefined}
            onClick={onClick}
        />
    );
}

/**
 * Whether a row that scrolls sideways shows its start and its end, kept current as it scrolls, resizes, or gains and
 * loses items. Give the returned function the row element from its `ref`.
 */
function useScrollEdges() {
    const [element, setElement] = useState<HTMLElement | null>(null);
    const [edges, setEdges] = useState({ start: true, end: true });
    useEffect(() => {
        if (!element) {
            setEdges((shown) => (shown.start && shown.end ? shown : { start: true, end: true }));
            return;
        }
        const update = () => {
            const start = element.scrollLeft <= 1;
            const end = element.scrollLeft + element.clientWidth >= element.scrollWidth - 1;
            setEdges((shown) => (shown.start === start && shown.end === end ? shown : { start, end }));
        };
        update();
        element.addEventListener("scroll", update, { passive: true });
        const resize = typeof ResizeObserver === "undefined" ? null : new ResizeObserver(update);
        resize?.observe(element);
        const items = new MutationObserver(update);
        items.observe(element, { childList: true });
        return () => {
            element.removeEventListener("scroll", update);
            resize?.disconnect();
            items.disconnect();
        };
    }, [element]);
    return [setElement, edges] as const;
}
