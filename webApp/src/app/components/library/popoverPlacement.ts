// SPDX-License-Identifier: MPL-2.0

/** The gap between the popover and its button. */
export const POPOVER_GAP = 8;

/** Room kept clear above the popover for the header. */
export const ABOVE_CLEARANCE = 88;

/** Room kept clear between the popover and the bottom edge of the window. */
export const EDGE_CLEARANCE = 8;

/** Room kept clear between the popover and a toast that shows below it. */
export const TOAST_CLEARANCE = 16;

/** The least height of the lists a popover keeps in view when they scroll, so they show the heading and a row. */
export const LISTS_VIEWPORT_MIN = 96;

/** The least height a popover is capped to when nothing else fits, so a short window still shows a few choices. */
export const LAST_RESORT_MIN_HEIGHT = 160;

/**
 * The popover's width at the browser's default root font size, 20rem. It stands in only where the width is not
 * measured, because 20rem is wider when the player has chosen a larger root size.
 */
export const POPOVER_WIDTH_PX = 320;

/** Room kept clear between the popover and the side edge of the window. */
export const SIDE_EDGE_CLEARANCE = 8;

/** How tightly the rows are set. Compact rows are 44px apart with a smaller hint, used only in a short window. */
export type Density = "regular" | "compact";

/** What scrolls when the popover is capped: the lists alone, or, as a last resort, the whole popover. */
export type Scroll = "lists" | "panel";

/** The heights of a popover at one density, measured with nothing capped. */
export interface Measured {
    /** The height of everything. */
    natural: number;
    /** The height of what stays in view: the heading, the statuses, and the footer. */
    pinned: number;
}

export interface PlacementInput {
    windowHeight: number;
    /**
     * The window's width and the button's sides, which a placement beside the button needs. Without them it has none.
     */
    windowWidth?: number;
    /** The popover's own width as laid out, which depends on the root font size. Without it, [POPOVER_WIDTH_PX]. */
    popoverWidth?: number;
    openerTop: number;
    openerBottom: number;
    openerLeft?: number;
    openerRight?: number;
    /** The top of the toast in the window while one shows, and otherwise `null`. */
    toastTop: number | null;
    /** Reads the popover's heights at [density]. It is called only for a density the decision needs. */
    measure(density: Density): Measured;
    /** Whether to decide if a dialog suits better, which needs the compact heights. Done once, as the popover opens. */
    checkDialog?: boolean;
    /** Height still to come in the pinned part, that the decision about a dialog allows for. */
    dialogSlack?: number;
    /**
     * Whether the popover already stands beside its button. It stays there while it fits, so a change in its height,
     * such as a picked status swapping the footer, does not carry it under or over the button.
     */
    besideFirst?: boolean;
}

/**
 * A placement beside the button, when neither below nor above it has the room: which side, and its top in the window.
 */
export interface Beside {
    side: "right" | "left";
    top: number;
}

export interface Placement {
    above: boolean;
    /** Set when the popover stands beside its button, where `above` means nothing. */
    beside: Beside | null;
    density: Density;
    scroll: Scroll;
    /** The cap on the popover's height, or `undefined` when it needs none. */
    maxHeight: number | undefined;
    /** The popover's height once placed, which a popover above its button needs to find its top. */
    height: number;
    /** What was measured at [density], which a later placement keeps while it still fits. */
    measured: Measured;
    /** Whether the pinned part and the least of the lists fit neither above nor below, so a dialog suits better. */
    dialog: boolean;
    /** The pinned part at the compact density, when the decision about a dialog measured it. */
    compactPinned: number | null;
}

/** The room under and above the button, in the window. */
export interface Rooms {
    below: number;
    above: number;
    /**
     * The height a popover has beside its button, which may slide along it to fit the window, or 0 when the button has
     * no room at its side for the popover's width.
     */
    beside: number;
    /** The side with room, the right one first. */
    besideSide: "right" | "left" | null;
    /**
     * The lowest a popover beside its button may reach in the window: above the toast while one shows. Without it, the
     * window's bottom edge less its clearance.
     */
    besideBottom?: number;
}

/**
 * The room a popover has on each side of its button. It is never taller than the window leaves room for, so a button
 * scrolled off the page does not ask for more than can be seen, and it keeps clear of a toast only while one shows.
 */
export function roomsFor(
    input: Pick<
        PlacementInput,
        | "windowHeight"
        | "windowWidth"
        | "popoverWidth"
        | "openerTop"
        | "openerBottom"
        | "openerLeft"
        | "openerRight"
        | "toastTop"
    >,
): Rooms {
    const bottomLimit =
        input.toastTop === null
            ? input.windowHeight - EDGE_CLEARANCE
            : Math.min(input.toastTop - TOAST_CLEARANCE, input.windowHeight - EDGE_CLEARANCE);
    const windowRoom = input.windowHeight - ABOVE_CLEARANCE - EDGE_CLEARANCE;
    const rightRoom =
        input.windowWidth !== undefined && input.openerRight !== undefined
            ? input.windowWidth - input.openerRight - POPOVER_GAP - SIDE_EDGE_CLEARANCE
            : 0;
    const leftRoom = input.openerLeft !== undefined ? input.openerLeft - POPOVER_GAP - SIDE_EDGE_CLEARANCE : 0;
    const width = input.popoverWidth ?? POPOVER_WIDTH_PX;
    const besideSide = rightRoom >= width ? "right" : leftRoom >= width ? "left" : null;
    return {
        below: Math.min(bottomLimit - (input.openerBottom + POPOVER_GAP), windowRoom),
        above: Math.min(input.openerTop - POPOVER_GAP - ABOVE_CLEARANCE, windowRoom),
        beside: besideSide === null ? 0 : Math.min(bottomLimit - ABOVE_CLEARANCE, windowRoom),
        besideSide,
        besideBottom: bottomLimit,
    };
}

/**
 * Whether a dialog suits better than a popover: the pinned part at the compact density and the least of the lists fit
 * neither below nor above the button. The pinned part is what the choices need whatever they hold, so the lists, which
 * a popover may not have read yet, count as their least. Beside the button counts as a place: the popover slides along
 * the button's side to fit the window, so the hero's button low on a page still has a popover.
 */
export function dialogNeeded(compactPinned: number, rooms: Rooms): boolean {
    return compactPinned + LISTS_VIEWPORT_MIN > Math.max(rooms.above, rooms.below, rooms.beside);
}

/** The best fit at one density, or `null` when not even the pinned part and a bit of the lists fit on a side. */
export function placeAt(
    density: Density,
    measured: Measured,
    rooms: Rooms,
): Omit<Placement, "dialog" | "compactPinned" | "beside"> | null {
    const { natural, pinned } = measured;
    const { below, above } = rooms;
    if (natural <= below)
        return { above: false, density, scroll: "lists", maxHeight: undefined, height: natural, measured };
    if (natural <= above)
        return { above: true, density, scroll: "lists", maxHeight: undefined, height: natural, measured };
    const needed = pinned + Math.min(natural - pinned, LISTS_VIEWPORT_MIN);
    const roomed = [
        { flipped: false, room: below },
        { flipped: true, room: above },
    ].filter((side) => needed <= side.room);
    const [first, second] = roomed;
    if (!first) return null;
    const side = second && second.room > first.room ? second : first;
    return { above: side.flipped, density, scroll: "lists", maxHeight: side.room, height: side.room, measured };
}

/**
 * Stands the popover beside its button, as tall as its content or as the room allows, with its top where its button's
 * is but slid up as far as the window needs. It is the last place tried before a dialog, so it is chosen only when
 * neither side of the button has room for the pinned part and a bit of the lists.
 */
export function placeBeside(
    density: Density,
    measured: Measured,
    rooms: Rooms,
    openerTop: number,
    windowHeight: number,
): (Omit<Placement, "dialog" | "compactPinned" | "beside"> & { beside: Beside }) | null {
    const { natural, pinned } = measured;
    if (rooms.besideSide === null) return null;
    const needed = pinned + Math.min(natural - pinned, LISTS_VIEWPORT_MIN);
    if (needed > rooms.beside) return null;
    const height = Math.min(natural, rooms.beside);
    const lowest = (rooms.besideBottom ?? windowHeight - EDGE_CLEARANCE) - height;
    const top = Math.max(ABOVE_CLEARANCE, Math.min(openerTop, lowest));
    return {
        above: false,
        density,
        scroll: "lists",
        maxHeight: natural > rooms.beside ? rooms.beside : undefined,
        height,
        measured,
        beside: { side: rooms.besideSide, top },
    };
}

/**
 * Keeps a popover beside its button at the top it already has, [top], while the pinned part and a bit of the lists still
 * fit under it: what no longer fits, such as when a toast comes, is taken from the lists, which scroll, instead of
 * moving the whole popover. Null when it must move.
 */
export function holdBeside(
    measured: Measured,
    rooms: Rooms,
    top: number,
    windowHeight: number,
): { height: number; maxHeight: number | undefined } | null {
    const { natural, pinned } = measured;
    const bottom = rooms.besideBottom ?? windowHeight - EDGE_CLEARANCE;
    const room = bottom - top;
    if (top < ABOVE_CLEARANCE || pinned + Math.min(natural - pinned, LISTS_VIEWPORT_MIN) > room) return null;
    return { height: Math.min(natural, room), maxHeight: natural > room ? room : undefined };
}

/** The least room kept around a toast that stands aside for a popover, from the popover and the window's edges. */
const TOAST_ASIDE_CLEARANCE = 16;

/**
 * Where a toast that would meet the popover stands instead: centred in the room left of the popover, or else right of
 * it, as long as it fits there. `null` when it does not meet the popover, and `undefined` when it has nowhere to go and
 * the popover keeps clear of it instead.
 */
export function toastAside(
    popover: { left: number; right: number },
    toastWidth: number,
    windowWidth: number,
): number | null | undefined {
    const centre = windowWidth / 2;
    if (centre - toastWidth / 2 >= popover.right || centre + toastWidth / 2 <= popover.left) return null;
    if (toastWidth + 2 * TOAST_ASIDE_CLEARANCE <= popover.left) return popover.left / 2;
    if (toastWidth + 2 * TOAST_ASIDE_CLEARANCE <= windowWidth - popover.right) return (popover.right + windowWidth) / 2;
    return undefined;
}

/** What a window too short for anything else gets: compact rows, and the whole popover scrolls in the larger room. */
export function placeLastResort(
    measured: Measured,
    rooms: Rooms,
): Omit<Placement, "dialog" | "compactPinned" | "beside"> {
    const flipped = rooms.above > rooms.below;
    const room = Math.max(flipped ? rooms.above : rooms.below, LAST_RESORT_MIN_HEIGHT);
    const capped = measured.natural > room;
    return {
        above: flipped,
        density: "compact",
        scroll: "panel",
        maxHeight: capped ? room : undefined,
        height: capped ? room : measured.natural,
        measured,
    };
}

/** What a placement keeps while the button moves: its density and what scrolls, and what it measured at them. */
export interface Kept {
    density: Density;
    scroll: Scroll;
    measured: Measured;
    /** Whether it stands beside its button, which a scroll can only decide again by a full placement. */
    beside?: boolean;
}

/**
 * Places the popover again after the button moved, without measuring: it keeps its density and what scrolls while the
 * pinned part and a little of the lists still fit on a side, and only moves and caps again. It returns `null` when
 * that no longer holds and regular rows would need to give way to compact ones, which only a new measurement can say.
 * Nothing can be hidden by keeping it, since keeping a density needs its pinned part to fit.
 */
export function keepPlacement(kept: Kept, rooms: Rooms): Omit<Placement, "dialog" | "compactPinned" | "beside"> | null {
    if (kept.beside) return null;
    const fitted = placeAt(kept.density, kept.measured, rooms);
    if (fitted) return fitted;
    // Compact rows are the tightest there are, and regular rows need more than compact ones, so nothing else fits.
    return kept.density === "compact" ? placeLastResort(kept.measured, rooms) : null;
}

/**
 * Decides where a popover goes and how it gives way to a short window. In order, the first that fits wins:
 * everything in view under the button, everything in view above it, then the lists scrolling inside (under, or above
 * when that side has more room), each first at the regular density and then at the compact one. When not even the
 * pinned part and a little of the lists fit at the compact density, the whole popover scrolls in the larger room.
 * [Placement.dialog] says when a dialog suits better, if asked. The toast takes the room it covers only while it shows.
 */
export function placePopover(input: PlacementInput): Placement {
    const rooms = roomsFor(input);
    const measured = new Map<Density, Measured>();
    const measure = (density: Density) => {
        const known = measured.get(density) ?? input.measure(density);
        measured.set(density, known);
        return known;
    };
    const compactPinned = input.checkDialog ? measure("compact").pinned : null;
    const dialog = compactPinned !== null && dialogNeeded(compactPinned + (input.dialogSlack ?? 0), rooms);
    if (!dialog) {
        const besides = () => {
            for (const density of ["regular", "compact"] as const) {
                const beside = placeBeside(density, measure(density), rooms, input.openerTop, input.windowHeight);
                if (beside) return beside;
            }
            return null;
        };
        const kept = input.besideFirst ? besides() : null;
        if (kept) return { ...kept, dialog: false, compactPinned };
        for (const density of ["regular", "compact"] as const) {
            const fitted = placeAt(density, measure(density), rooms);
            if (fitted) return { ...fitted, beside: null, dialog: false, compactPinned };
        }
        const beside = input.besideFirst ? null : besides();
        if (beside) return { ...beside, dialog: false, compactPinned };
    }
    return { ...placeLastResort(measure("compact"), rooms), beside: null, dialog, compactPinned };
}

/** The gap between a row of buttons and the popover that hangs under it, as the game page's design draws it. */
export const ROW_GAP = 12;

export interface UnderRowInput {
    /** The row's left edge, top, and bottom in the window. */
    rowLeft: number;
    rowTop: number;
    rowBottom: number;
    windowWidth: number;
    windowHeight: number;
    popoverWidth: number;
    /** Reads the popover's heights at [density], with nothing capped. It is called only for a density it needs. */
    measure(density: Density): Measured;
}

export interface UnderRow {
    top: number;
    left: number;
    /** Set when the popover hangs above the row, from its top edge, because the window has no room under it. */
    above: boolean;
    maxHeight: number | undefined;
    density: Density;
    scroll: Scroll;
}

/**
 * A popover that hangs under a row of buttons, as the game page's picker does: [ROW_GAP] under the row, from its left
 * edge, kept inside the window's sides. It never stands beside the buttons and never sends the page scrolling: it takes
 * the room the window has under the row. In order, the first that fits wins: all of it, then the pinned part and a
 * little of the lists with the lists scrolling, at the regular density and then the compact one, and last the whole
 * popover scrolling in compact rows. Only when the room under the row cannot show [LAST_RESORT_MIN_HEIGHT] and the room
 * above it is larger does it hang above the row instead. Where it stands depends on neither the buttons' labels nor its
 * own height, so nothing moves it sideways while it is open.
 */
export function placeUnderRow(input: UnderRowInput): UnderRow {
    const left = Math.max(
        SIDE_EDGE_CLEARANCE,
        Math.min(input.rowLeft, input.windowWidth - input.popoverWidth - SIDE_EDGE_CLEARANCE),
    );
    const windowRoom = input.windowHeight - ABOVE_CLEARANCE - EDGE_CLEARANCE;
    const below = Math.min(input.windowHeight - EDGE_CLEARANCE - (input.rowBottom + ROW_GAP), windowRoom);
    const above = Math.min(input.rowTop - ROW_GAP - ABOVE_CLEARANCE, windowRoom);
    const flipped = below < LAST_RESORT_MIN_HEIGHT && above > below;
    const room = flipped ? above : below;
    const top = flipped ? input.rowTop - ROW_GAP : input.rowBottom + ROW_GAP;
    const regular = input.measure("regular");
    if (regular.natural <= room) {
        return { top, left, above: flipped, maxHeight: undefined, density: "regular", scroll: "lists" };
    }
    for (const density of ["regular", "compact"] as const) {
        const { natural, pinned } = density === "regular" ? regular : input.measure(density);
        if (pinned + Math.min(natural - pinned, LISTS_VIEWPORT_MIN) <= room) {
            const capped = natural > room;
            return { top, left, above: flipped, maxHeight: capped ? room : undefined, density, scroll: "lists" };
        }
    }
    const compact = input.measure("compact");
    const cap = Math.max(room, LAST_RESORT_MIN_HEIGHT);
    return {
        top,
        left,
        above: flipped,
        maxHeight: compact.natural > cap ? cap : undefined,
        density: "compact",
        scroll: "panel",
    };
}

/** The gap between a row's menu and the button that opened it, as the design draws both menus. */
export const MENU_GAP = 6;

/** A row menu's button, its own size, and the window, all in window coordinates, and how far the page is scrolled. */
export interface MenuInput {
    opener: { left: number; right: number; top: number; bottom: number };
    width: number;
    height: number;
    windowWidth: number;
    windowHeight: number;
    scrollX: number;
    scrollY: number;
    /** "start" lines the menu's left edge up with the button's, as the pill's menu does. "end" lines up the right edges. */
    align: "start" | "end";
}

/** Where a row menu goes, in page coordinates, and the height it is capped to when neither side has room for it. */
export interface MenuPlace {
    left: number;
    top: number;
    above: boolean;
    maxHeight: number | null;
}

/**
 * Places a row menu under its button and lined up with it. When the room under the button is too short, it opens
 * upward if the room above holds it, and otherwise on the side with more room, capped to that room, where it scrolls.
 * It never covers its own button, and keeps [EDGE_CLEARANCE] from the window's top and bottom and [SIDE_EDGE_CLEARANCE]
 * from its sides.
 */
export function placeMenu(input: MenuInput): MenuPlace {
    const { opener, width, height, windowWidth, windowHeight, scrollX, scrollY, align } = input;
    const below = windowHeight - EDGE_CLEARANCE - (opener.bottom + MENU_GAP);
    const overhead = opener.top - MENU_GAP - EDGE_CLEARANCE;
    const above = height > below && (height <= overhead || overhead > below);
    const room = Math.max(0, above ? overhead : below);
    const shown = Math.min(height, room);
    const top = above ? opener.top - MENU_GAP - shown : opener.bottom + MENU_GAP;
    const wanted = align === "start" ? opener.left : opener.right - width;
    const left = Math.max(SIDE_EDGE_CLEARANCE, Math.min(wanted, windowWidth - SIDE_EDGE_CLEARANCE - width));
    return { left: left + scrollX, top: top + scrollY, above, maxHeight: height > room ? room : null };
}
