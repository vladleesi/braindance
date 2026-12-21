// SPDX-License-Identifier: MPL-2.0

import { type CSSProperties, type RefObject, useLayoutEffect, useMemo, useRef, useState } from "react";
import type { ToastPresence } from "../shell/Toast";
import {
    type Density,
    dialogNeeded,
    holdBeside,
    type Kept,
    keepPlacement,
    type Measured,
    type Placement,
    POPOVER_GAP,
    POPOVER_WIDTH_PX,
    placePopover,
    placeUnderRow,
    roomsFor,
    type Scroll,
    toastAside,
} from "./popoverPlacement";

/** The class of the popover's scrolling part, which holds the lists. */
const LISTS_CLASS = "bd-picker__lists";

/** The height taken for the lists while they load: more than any window holds, so the room is what caps it. */
const ASSUMED_LISTS = 10_000;

/** How far the popover may differ from the height a placement asked for and still be taken as that. */
const SIZE_TOLERANCE = 1.5;

/** The least room kept between the popover and the left and right edges of the window. */
const SIDE_CLEARANCE = 8;

/** The toast region's horizontal centre, which the style sheet reads and a popover moves aside while it is open. */
const TOAST_LEFT_PROPERTY = "--bd-toast-left";

interface Placed {
    /** Where the popover meets its button, in the page: its top below the button, and its bottom above it. */
    top: number;
    above: boolean;
    /** While the choices load above the button, the height held for the lists, so the statuses do not move. */
    reserve: number | undefined;
    left: number;
    maxHeight: number | undefined;
    density: Density;
    scroll: Scroll;
}

/** When a popover may give way to a dialog: as it opens, if the pinned part and a bit of the lists fit neither side. */
export interface DialogChoice {
    /** Whether the status rows are shown, which is what the pinned part is measured on. */
    ready: boolean;
    /** What the popover shows, such as Loading or Open. Its size changes with it, so it is measured when it changes. */
    content?: string;
    /**
     * Height the pinned part will gain once the choices are open, for a decision made before that: what a game's
     * standing adds, when the button that opened the picker could not say what it is.
     */
    slack?: number;
    onNeedsDialog: () => void;
}

/** What the popover's box takes from where it is placed: its position, cap, density, and what scrolls. */
export interface PopoverPlacement {
    style: CSSProperties;
    density: Density;
    scroll: Scroll;
}

const START: Placed = {
    top: 0,
    above: false,
    reserve: undefined,
    left: 0,
    maxHeight: undefined,
    density: "regular",
    scroll: "lists",
};

function sameAs(one: Placed, other: Placed) {
    return (
        one.top === other.top &&
        one.above === other.above &&
        one.reserve === other.reserve &&
        one.left === other.left &&
        one.maxHeight === other.maxHeight &&
        one.density === other.density &&
        one.scroll === other.scroll
    );
}

/**
 * Reads the popover's heights at [density] by setting the density on the box first. [place] sets the density it chooses
 * on the box when it is done, so nothing is drawn at another one. Nothing the read depends on is capped: the lists'
 * content height gives the whole height whether or not they scroll.
 */
function measureAt(box: HTMLElement, density: Density): Measured {
    if (box.dataset.density !== density) box.dataset.density = density;
    const lists = box.querySelector<HTMLElement>(`.${LISTS_CLASS}`);
    const listsShown = lists?.offsetHeight ?? 0;
    const listsFull = lists?.scrollHeight ?? 0;
    const natural = box.scrollHeight - listsShown + listsFull;
    return { natural, pinned: natural - listsFull };
}

/**
 * The pinned part at the compact density that the last popover measured, for this page's life. It is kept in memory
 * only, so a popover that cannot measure it yet, such as one that opens on a failed read, still decides about a dialog
 * as it opens.
 */
let lastCompactPinned: number | null = null;

/** Forgets what was measured, as a new page does. Tests start from here. */
export function forgetMeasuredPinned() {
    lastCompactPinned = null;
}

/**
 * Places a popover under [row], the buttons it belongs to, as [placeUnderRow] decides, and keeps it there: it is placed
 * again only when the window, the row, or what the popover holds changes size, and that changes its cap and rows, never
 * its side, unless the room under the row is gone. It is in page coordinates, so the page scrolls it with the row. A
 * toast that would cover it stands aside.
 * Returns what stops it.
 */
function followRow(
    element: HTMLElement,
    row: HTMLElement,
    toast: Pick<ToastPresence, "showing" | "region">,
    loading: boolean,
    setPlaced: (update: (current: Placed) => Placed) => void,
): () => void {
    const { showing, region } = toast;
    let placedOnce = false;
    const place = () => {
        if (!row.isConnected) return;
        const { innerHeight, innerWidth, scrollX, scrollY } = window;
        const rowBox = row.getBoundingClientRect();
        const shown = element.getBoundingClientRect();
        const toastBox = showing ? (region.current?.getBoundingClientRect() ?? null) : null;
        const aside = toastBox && placedOnce && shown.width > 0 ? toastAside(shown, toastBox.width, innerWidth) : null;
        if (typeof aside === "number") region.current?.style.setProperty(TOAST_LEFT_PROPERTY, `${aside}px`);
        else region.current?.style.removeProperty(TOAST_LEFT_PROPERTY);
        const under = placeUnderRow({
            rowLeft: rowBox.left,
            rowTop: rowBox.top,
            rowBottom: rowBox.bottom,
            windowWidth: innerWidth,
            windowHeight: innerHeight,
            popoverWidth: shown.width > 0 ? shown.width : POPOVER_WIDTH_PX,
            measure: (density) => {
                const measured = measureAt(element, density);
                // The lists are not there yet, and are taken as many as can be, so the cap is the one the open popover
                // will most likely have.
                return loading ? { ...measured, natural: measured.pinned + ASSUMED_LISTS } : measured;
            },
        });
        // The last density measured is not always the one chosen.
        if (element.dataset.density !== under.density) element.dataset.density = under.density;
        const next: Placed = {
            ...START,
            top: under.top + scrollY,
            left: under.left + scrollX,
            above: under.above,
            maxHeight: under.maxHeight,
            density: under.density,
            scroll: under.scroll,
        };
        setPlaced((current) => (sameAs(current, next) ? current : next));
        placedOnce = true;
    };
    place();
    let frame = 0;
    const schedule = () => {
        if (frame === 0) {
            frame = requestAnimationFrame(() => {
                frame = 0;
                place();
            });
        }
    };
    let watch: ResizeObserver | undefined;
    if (typeof ResizeObserver !== "undefined") {
        // Observing reports the sizes once, which the placement above has just read.
        let first = true;
        watch = new ResizeObserver(() => {
            if (first) first = false;
            else schedule();
        });
        watch.observe(element);
        watch.observe(row);
    }
    const contents = new MutationObserver(schedule);
    contents.observe(element, { childList: true, subtree: true });
    window.addEventListener("resize", schedule, { passive: true });
    document.fonts?.addEventListener("loadingdone", schedule);
    const toastRegion = region.current;
    return () => {
        toastRegion?.style.removeProperty(TOAST_LEFT_PROPERTY);
        watch?.disconnect();
        contents.disconnect();
        window.removeEventListener("resize", schedule);
        document.fonts?.removeEventListener("loadingdone", schedule);
        cancelAnimationFrame(frame);
    };
}

/**
 * Whether a scroll can move [opener]: the page's, or the scroll of a box that holds it. A box beside it, such as a
 * media carousel, or the popover's own lists scrolling, moves nothing it is placed by.
 */
function movesOpener(target: EventTarget | null, opener: HTMLElement): boolean {
    return target === document || (target instanceof Element && target.contains(opener));
}

/**
 * Places a popover under the button that opened it. It flips above the button, scrolls its lists inside, and in a
 * window too short for the pinned part tightens its rows, as [placePopover] decides. The toast takes room from it only
 * while it shows. It is measured again, with every tier, when the popover or the button changes size, when the window
 * does, and when a toast comes or goes. When the page or a box around the button scrolls, it stays attached to the
 * button, as Floating UI and Radix do unless asked to hide it, and is only moved and capped again by [keepPlacement],
 * reading the button and the window and writing nothing, until its density no longer fits. Each placement sets state
 * only when it changed, and the page is never scrolled for it. Given a [row], the popover hangs under the row instead,
 * as [followRow] keeps it, and never turns into a dialog.
 */
export function usePopoverPlacement(
    box: RefObject<HTMLElement | null>,
    opener: HTMLElement,
    toast: ToastPresence,
    choice: DialogChoice,
    row: HTMLElement | null = null,
): PopoverPlacement {
    const [placed, setPlaced] = useState<Placed>(START);
    const { showing, region } = toast;
    const { ready, content = "", slack = 0, onNeedsDialog } = choice;
    const needsDialog = useRef(onNeedsDialog);
    needsDialog.current = onNeedsDialog;
    // The choice is made once for each button, as it opens, and never again while it is open.
    const chosenFor = useRef<HTMLElement | null>(null);
    // Whether the box stands where a placement put it, so its place on the screen can be read.
    const placedOnce = useRef(false);
    // What an open popover beside its button keeps while it stays open: the widest the button has been, so the button's
    // label changing, as it does when a status is picked, does not move the popover sideways, and how far above the
    // button's top it was slid, so a popover that gets shorter, as when the wishlist note goes, does not slide back down.
    const held = useRef<{ opener: HTMLElement | null; width: number; slide: number | null }>({
        opener: null,
        width: 0,
        slide: null,
    });
    // biome-ignore lint/correctness/useExhaustiveDependencies: [content] is no input of the effect, but its size is.
    useLayoutEffect(() => {
        const element = box.current;
        if (!element) return;
        if (row) return followRow(element, row, { showing, region }, content === "Loading", setPlaced);
        let kept: Kept | null = null;
        // The height the last placement asked for. A size change to it is the placement's own, not news.
        let askedHeight: number | null = null;
        const place = (measuring: boolean) => {
            // A button the page has replaced, as the game page's hero does when a game leaves the library, is no longer
            // where the popover stands. The popover stays where it is rather than follow an empty box to the corner.
            if (!opener.isConnected) return;
            // Everything the window and the page say is read first, so the writes that measuring makes come after.
            const { innerHeight, innerWidth, scrollX, scrollY } = window;
            const button = opener.getBoundingClientRect();
            const toastBox = showing ? (region.current?.getBoundingClientRect() ?? null) : null;
            // Its 20rem is wider than 320px when the root font is larger, so the width is read, not assumed. A box
            // with no layout, as in a test, has none and takes the width of the default root size.
            const shown = element.getBoundingClientRect();
            const laidOutWidth = shown.width;
            const popoverWidth = laidOutWidth > 0 ? laidOutWidth : POPOVER_WIDTH_PX;
            // A toast that comes while the popover is open, as one does for each choice, stands aside where it would
            // cover the popover, so the popover does not move or shrink for it. Only one with nowhere to go is kept
            // clear of, and one that meets the popover not at all is no concern of it.
            const aside =
                toastBox && placedOnce.current && laidOutWidth > 0
                    ? toastAside(shown, toastBox.width, innerWidth)
                    : toastBox
                      ? undefined
                      : null;
            const toastTop = aside === undefined && toastBox ? toastBox.top : null;
            if (typeof aside === "number") region.current?.style.setProperty(TOAST_LEFT_PROPERTY, `${aside}px`);
            else region.current?.style.removeProperty(TOAST_LEFT_PROPERTY);
            const geometry = {
                windowHeight: innerHeight,
                windowWidth: innerWidth,
                popoverWidth,
                openerTop: button.top,
                openerBottom: button.bottom,
                openerLeft: button.left,
                openerRight: button.right,
                toastTop,
            };
            const choosing = chosenFor.current !== opener;
            if (choosing && !ready && lastCompactPinned !== null) {
                // The choices are not there to measure, but what a popover needs of the window is known.
                chosenFor.current = opener;
                if (dialogNeeded(lastCompactPinned + slack, roomsFor(geometry))) {
                    needsDialog.current();
                    return;
                }
            }
            let decision = measuring || !kept ? null : keepPlacement(kept, roomsFor(geometry));
            let full: Placement | null = null;
            if (!decision) {
                full = placePopover({
                    ...geometry,
                    measure: (density) => {
                        const measured = measureAt(element, density);
                        // The lists are not there yet, and are taken as many as can be: the side and the cap are
                        // those the open popover will most likely have, so what is already shown does not move
                        // when they come.
                        return content === "Loading"
                            ? { ...measured, natural: measured.pinned + ASSUMED_LISTS }
                            : measured;
                    },
                    checkDialog: choosing && ready,
                    dialogSlack: slack,
                    besideFirst: held.current.opener === opener && held.current.slide !== null,
                });
                decision = full;
                // The last density measured is not always the one chosen.
                if (element.dataset.density !== full.density) element.dataset.density = full.density;
                if (full.compactPinned !== null) lastCompactPinned = full.compactPinned;
                if (choosing && ready) {
                    chosenFor.current = opener;
                    if (full.dialog) {
                        needsDialog.current();
                        return;
                    }
                }
            }
            askedHeight = decision.height;
            // Beside the button the popover keeps its top where the placement slid it to, and stands at the
            // button's side.
            const beside = full?.beside ?? null;
            if (held.current.opener !== opener) held.current = { opener, width: 0, slide: null };
            // Only the open popover is held: while the lists load, its height is a guess.
            const holding = content !== "Loading";
            const openerWidth = holding ? Math.max(button.width, held.current.width) : button.width;
            let besideTop = beside?.top ?? 0;
            if (beside && full && holding) {
                const slide = held.current.slide;
                const stay =
                    slide === null
                        ? null
                        : holdBeside(full.measured, roomsFor(geometry), button.top + slide, innerHeight);
                if (slide !== null && stay) {
                    besideTop = button.top + slide;
                    decision = { ...decision, height: stay.height, maxHeight: stay.maxHeight };
                    askedHeight = stay.height;
                }
                held.current = { opener, width: openerWidth, slide: besideTop - button.top };
            }
            kept = {
                density: decision.density,
                scroll: decision.scroll,
                measured: decision.measured,
                beside: beside !== null,
            };
            const next: Placed = {
                top:
                    (beside ? besideTop : decision.above ? button.top - POPOVER_GAP : button.bottom + POPOVER_GAP) +
                    scrollY,
                above: decision.above,
                // The lists have not arrived, and a popover above its button grows upward when they do, which would
                // carry the statuses with it. It is as tall as it may be from the start, so they stay where they are.
                reserve:
                    content === "Loading" && decision.above
                        ? Math.max(0, roomsFor(geometry).above - decision.measured.pinned)
                        : undefined,
                left:
                    (beside
                        ? beside.side === "right"
                            ? button.left + openerWidth + POPOVER_GAP
                            : button.left - POPOVER_GAP - popoverWidth
                        : Math.max(SIDE_CLEARANCE, Math.min(button.left, innerWidth - popoverWidth - SIDE_CLEARANCE))) +
                    scrollX,
                maxHeight: decision.maxHeight,
                density: decision.density,
                scroll: decision.scroll,
            };
            setPlaced((current) => (sameAs(current, next) ? current : next));
            placedOnce.current = true;
        };
        place(true);
        // What happens in a frame is one placement, read in the next frame. A scroll asks only for a placement that
        // keeps the density, and anything else for a measured one.
        let frame = 0;
        let measuring = false;
        const schedule = (measure: boolean) => {
            measuring ||= measure;
            if (frame === 0) {
                frame = requestAnimationFrame(() => {
                    frame = 0;
                    const measure = measuring;
                    measuring = false;
                    place(measure);
                });
            }
        };
        const remeasure = () => schedule(true);
        let watch: ResizeObserver | undefined;
        if (typeof ResizeObserver !== "undefined") {
            // Observing reports the sizes once, which the placement above has just read. A placement is never made
            // inside the observer's callback, where its own writes would resize what is observed, and the popover
            // reaching the height it was asked for, as it does each time the page scrolls, is not a reason for one.
            let first = true;
            watch = new ResizeObserver((entries) => {
                if (first) {
                    first = false;
                    return;
                }
                const asked = askedHeight;
                const news = (entry: ResizeObserverEntry) =>
                    entry.target !== element ||
                    asked === null ||
                    Math.abs((entry.borderBoxSize?.[0]?.blockSize ?? entry.contentRect.height) - asked) >
                        SIZE_TOLERANCE;
                if (entries.length === 0 || entries.some(news)) remeasure();
            });
            watch.observe(element);
            watch.observe(opener);
        }
        // What the popover holds changing, such as a list added, changes the heights a capped popover cannot show.
        const contents = new MutationObserver(remeasure);
        contents.observe(element, { childList: true, subtree: true });
        window.addEventListener("resize", remeasure, { passive: true });
        // A web font arriving changes the height of every line, which a capped popover would not otherwise see.
        document.fonts?.addEventListener("loadingdone", remeasure);
        const onScroll = (event: Event) => {
            if (movesOpener(event.target, opener)) schedule(false);
        };
        window.addEventListener("scroll", onScroll, { passive: true, capture: true });
        const toastRegion = region.current;
        return () => {
            toastRegion?.style.removeProperty(TOAST_LEFT_PROPERTY);
            window.removeEventListener("scroll", onScroll, { capture: true });
            watch?.disconnect();
            contents.disconnect();
            window.removeEventListener("resize", remeasure);
            document.fonts?.removeEventListener("loadingdone", remeasure);
            cancelAnimationFrame(frame);
        };
    }, [box, opener, row, showing, region, ready, content]);
    return useMemo(
        () => ({
            // Above its button the popover hangs from the edge it shares with the button, whatever its height, so what
            // it grows by while it loads or fills goes up and the edge by the button stays where it is.
            style: {
                top: placed.top,
                left: placed.left,
                maxHeight: placed.maxHeight,
                transform: placed.above ? "translateY(-100%)" : undefined,
                ...(placed.reserve === undefined ? {} : { "--bd-picker-reserve": `${placed.reserve}px` }),
            },
            density: placed.density,
            scroll: placed.scroll,
        }),
        [placed],
    );
}
