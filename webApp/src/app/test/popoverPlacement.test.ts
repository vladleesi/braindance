// SPDX-License-Identifier: MPL-2.0

import { describe, expect, it } from "vitest";
import {
    ABOVE_CLEARANCE,
    type Density,
    EDGE_CLEARANCE,
    holdBeside,
    keepPlacement,
    LAST_RESORT_MIN_HEIGHT,
    LISTS_VIEWPORT_MIN,
    MENU_GAP,
    type Measured,
    type PlacementInput,
    POPOVER_GAP,
    placeMenu,
    placePopover,
    placeUnderRow,
    ROW_GAP,
    roomsFor,
    SIDE_EDGE_CLEARANCE,
    TOAST_CLEARANCE,
    toastAside,
} from "../components/library/popoverPlacement";

/** A window with a button 40 high at [openerTop], and what the popover measures at each density. */
function decide(
    openerTop: number,
    regular: Measured,
    compact: Measured,
    options: {
        windowHeight?: number;
        windowWidth?: number;
        openerLeft?: number;
        toastTop?: number | null;
        checkDialog?: boolean;
        besideFirst?: boolean;
    } = {},
) {
    const measured: Density[] = [];
    const input: PlacementInput = {
        windowHeight: options.windowHeight ?? 900,
        openerTop,
        openerBottom: openerTop + 40,
        toastTop: options.toastTop ?? null,
        ...(options.windowWidth === undefined ? {} : { windowWidth: options.windowWidth }),
        ...(options.openerLeft === undefined
            ? {}
            : { openerLeft: options.openerLeft, openerRight: options.openerLeft + 200 }),
        checkDialog: options.checkDialog ?? false,
        besideFirst: options.besideFirst ?? false,
        measure: (density) => {
            measured.push(density);
            return density === "regular" ? regular : compact;
        },
    };
    return { placement: placePopover(input), measured };
}

const sized = (pinned: number, natural: number): Measured => ({ pinned, natural });

describe("Placing a popover", () => {
    it("uses all the room under the button when no toast shows", () => {
        // Room under the button: 900 - 8 - (500 + 8) = 384. A strip kept for a toast would leave 304 or less.
        const fits = decide(460, sized(240, 380), sized(200, 340)).placement;
        expect(fits).toMatchObject({ above: false, density: "regular", scroll: "lists", maxHeight: undefined });
        expect(fits.height).toBe(380);
        const capped = decide(460, sized(300, 500), sized(260, 460)).placement;
        expect(capped.maxHeight).toBe(900 - EDGE_CLEARANCE - (500 + POPOVER_GAP));
    });

    it("keeps clear of a toast that shows, and flips above when that side holds everything", () => {
        const toastTop = 900 - 24 - 48;
        const below = toastTop - TOAST_CLEARANCE - (500 + POPOVER_GAP);
        expect(below).toBe(304);
        const flipped = decide(460, sized(240, 360), sized(200, 320), { toastTop }).placement;
        expect(flipped).toMatchObject({ above: true, maxHeight: undefined, height: 360 });
        const capped = decide(460, sized(250, 500), sized(210, 460), { toastTop }).placement;
        expect(capped).toMatchObject({ above: true, density: "regular", scroll: "lists" });
        expect(capped.maxHeight).toBe(460 - POPOVER_GAP - ABOVE_CLEARANCE);
    });

    it("scrolls the lists in the larger room, below on a tie", () => {
        const stays = decide(100, sized(300, 800), sized(260, 760)).placement;
        expect(stays).toMatchObject({ above: false, scroll: "lists", density: "regular" });
        expect(stays.maxHeight).toBe(900 - EDGE_CLEARANCE - (140 + POPOVER_GAP));
        const flips = decide(700, sized(300, 800), sized(260, 760)).placement;
        expect(flips).toMatchObject({ above: true, scroll: "lists" });
        expect(flips.maxHeight).toBe(700 - POPOVER_GAP - ABOVE_CLEARANCE);
    });

    it("keeps the regular rows and measures no other when the pinned part and a bit of the lists fit", () => {
        const { placement, measured } = decide(460, sized(280, 500), sized(240, 460));
        expect(placement.density).toBe("regular");
        expect(measured).toEqual(["regular"]);
    });

    it("uses compact rows only when the pinned part does not fit at the regular density", () => {
        // Room below: 384. Regular needs 330 + 96 = 426. Compact needs 270 + 96 = 366.
        const { placement, measured } = decide(460, sized(330, 520), sized(270, 450));
        expect(placement).toMatchObject({ density: "compact", scroll: "lists", above: false });
        expect(placement.maxHeight).toBe(384);
        expect(measured).toEqual(["regular", "compact"]);
    });

    it("uses compact rows without a cap when they hold everything", () => {
        const { placement } = decide(460, sized(330, 420), sized(270, 370));
        expect(placement).toMatchObject({ density: "compact", maxHeight: undefined, height: 370 });
    });

    it("lets the whole popover scroll as a last resort, in the larger room", () => {
        // Below: 384. Above: 460 - 8 - 88 = 364. Compact needs 400 + 96.
        const { placement } = decide(460, sized(480, 700), sized(400, 600));
        expect(placement).toMatchObject({ above: false, density: "compact", scroll: "panel", maxHeight: 384 });
        const above = decide(700, sized(620, 900), sized(560, 800), { windowHeight: 760 }).placement;
        expect(above).toMatchObject({ above: true, scroll: "panel", maxHeight: 700 - POPOVER_GAP - ABOVE_CLEARANCE });
    });

    it("keeps the popover from shrinking to nothing in a very short window", () => {
        const { placement } = decide(190, sized(480, 700), sized(400, 600), { windowHeight: 300 });
        expect(placement).toMatchObject({
            scroll: "panel",
            maxHeight: LAST_RESORT_MIN_HEIGHT,
            height: LAST_RESORT_MIN_HEIGHT,
        });
    });

    it("keeps only as much of short lists as they have", () => {
        const shortLists = LISTS_VIEWPORT_MIN - 30;
        // Room below: 384. Pinned 380 + 66 of lists does not fit at regular rows, 300 + 66 fits at compact ones.
        const tight = decide(460, sized(380, 380 + shortLists), sized(300, 300 + shortLists)).placement;
        expect(tight.density).toBe("compact");
        const loose = decide(460, sized(310, 310 + shortLists), sized(260, 260 + shortLists)).placement;
        expect(loose).toMatchObject({ density: "regular", maxHeight: undefined });
    });

    it("suggests a dialog when the pinned part and 96px of the lists fit neither side at the compact density", () => {
        // Below: 384. Above: 364.
        const ask = { checkDialog: true };
        expect(decide(460, sized(480, 700), sized(289, 600), ask).placement.dialog).toBe(true);
        expect(decide(460, sized(480, 700), sized(288, 600), ask).placement.dialog).toBe(false);
        // The pinned part alone fitting is not enough: its 380 fit below, but not with 96 of the lists.
        expect(decide(460, sized(480, 700), sized(380, 600), ask).placement.dialog).toBe(true);
        // The regular density does not matter, since compact rows need no more than regular ones.
        expect(decide(460, sized(900, 1200), sized(288, 600), ask).placement.dialog).toBe(false);
    });

    it("decides about a dialog only when asked, and then measures the compact heights first", () => {
        const none = decide(460, sized(480, 700), sized(400, 600));
        expect(none.placement).toMatchObject({ scroll: "panel", dialog: false, compactPinned: null });
        const asked = decide(460, sized(240, 380), sized(200, 340), { checkDialog: true });
        expect(asked.placement).toMatchObject({ dialog: false, compactPinned: 200, density: "regular" });
        expect(asked.measured).toEqual(["compact", "regular"]);
    });

    it("suggests no dialog while anything else fits", () => {
        expect(decide(460, sized(240, 380), sized(200, 340)).placement.dialog).toBe(false);
        expect(decide(460, sized(300, 500), sized(260, 460)).placement.dialog).toBe(false);
        expect(decide(460, sized(330, 520), sized(270, 450)).placement.dialog).toBe(false);
    });

    it("suggests a dialog for a toast that takes the room below and leaves too little above", () => {
        const toastTop = 900 - 24 - 48;
        const ask = { toastTop, checkDialog: true };
        // Below: 304. Above: 364.
        expect(decide(460, sized(480, 700), sized(268, 600), ask).placement.dialog).toBe(false);
        expect(decide(460, sized(480, 700), sized(269, 600), ask).placement.dialog).toBe(true);
    });

    it("never asks for more height than the window leaves, for a button scrolled out of view", () => {
        const farBelow = decide(2000, sized(300, 1000), sized(260, 900)).placement;
        expect(farBelow.above).toBe(true);
        expect(farBelow.maxHeight).toBe(900 - ABOVE_CLEARANCE - EDGE_CLEARANCE);
        const farAbove = decide(-2000, sized(300, 1000), sized(260, 900)).placement;
        expect(farAbove.above).toBe(false);
        expect(farAbove.maxHeight).toBe(900 - ABOVE_CLEARANCE - EDGE_CLEARANCE);
    });

    it("keeps a density and what scrolls while it fits, and says when regular rows must give way", () => {
        const rooms = { below: 384, above: 364, beside: 0, besideSide: null };
        const regular = { density: "regular", scroll: "lists", measured: sized(280, 500) } as const;
        expect(keepPlacement(regular, rooms)).toMatchObject({ density: "regular", scroll: "lists", maxHeight: 384 });
        // The button moved down, and the room under it shrank: still capped, now above.
        expect(keepPlacement(regular, { below: 200, above: 404, beside: 0, besideSide: null })).toMatchObject({
            above: true,
            maxHeight: 404,
        });
        // Regular rows need 280 + 96 and neither side has that: only a new measurement can tell about compact ones.
        expect(keepPlacement(regular, { below: 300, above: 360, beside: 0, besideSide: null })).toBeNull();
        const compact = { density: "compact", scroll: "lists", measured: sized(240, 460) } as const;
        expect(keepPlacement(compact, { below: 300, above: 360, beside: 0, besideSide: null })).toMatchObject({
            density: "compact",
            maxHeight: 360,
        });
        // Compact rows are the tightest: when they do not fit either, the whole popover scrolls without measuring.
        expect(keepPlacement(compact, { below: 300, above: 320, beside: 0, besideSide: null })).toMatchObject({
            density: "compact",
            scroll: "panel",
        });
    });

    it("finds the room on each side from the button and the toast alone", () => {
        expect(roomsFor({ windowHeight: 900, openerTop: 460, openerBottom: 500, toastTop: null })).toEqual({
            below: 384,
            above: 364,
            beside: 0,
            besideSide: null,
            besideBottom: 892,
        });
        expect(roomsFor({ windowHeight: 900, openerTop: 460, openerBottom: 500, toastTop: 828 }).below).toBe(304);
    });

    it("asks a side for the popover's own width, which is 20rem and wider at a larger root font size", () => {
        // The button's right edge is at 660 in a 1000 wide window: 1000 - 660 - 8 - 8 = 324 to its right.
        const sides = { windowHeight: 900, windowWidth: 1000, openerTop: 460, openerBottom: 500 } as const;
        const geometry = { ...sides, openerLeft: 560, openerRight: 660, toastTop: null };
        // At the default 16px root it is 320 wide and fits to the right.
        expect(roomsFor({ ...geometry, popoverWidth: 320 }).besideSide).toBe("right");
        // At a 20px root it is 400 wide, which does not fit to the right but fits to the left, 560 - 16 = 544.
        expect(roomsFor({ ...geometry, popoverWidth: 400 }).besideSide).toBe("left");
        // Where it fits neither side, there is no beside at all.
        expect(roomsFor({ ...geometry, openerLeft: 300, popoverWidth: 400 })).toMatchObject({
            beside: 0,
            besideSide: null,
        });
        // A width that was not measured is the 16px root's.
        expect(roomsFor(geometry).besideSide).toBe("right");
    });

    it("stands beside the button when neither side has room, before it asks for a dialog", () => {
        // A button low in a 900 high window: 280 under it and 390 above. The pinned part with a bit of lists is 516
        // even at compact rows.
        const options = { windowWidth: 1440, openerLeft: 200, checkDialog: true };
        const placed = decide(560, sized(460, 800), sized(420, 700), options).placement;
        expect(placed.dialog).toBe(false);
        expect(placed.beside).toMatchObject({ side: "right" });
        // It slides up from the button's top to keep its whole height in the window.
        expect(placed.beside?.top).toBe(Math.max(ABOVE_CLEARANCE, 900 - EDGE_CLEARANCE - (placed.height ?? 0)));
        expect(placed.height).toBeLessThanOrEqual(900 - ABOVE_CLEARANCE - EDGE_CLEARANCE);
    });

    it("keeps beside the button on the left when the right has no room, and uses a dialog with no room at all", () => {
        const left = decide(560, sized(460, 800), sized(420, 700), {
            windowWidth: 700,
            openerLeft: 400,
            checkDialog: true,
        }).placement;
        expect(left.beside).toMatchObject({ side: "left" });
        const none = decide(560, sized(460, 800), sized(420, 700), {
            windowWidth: 500,
            openerLeft: 100,
            checkDialog: true,
        }).placement;
        expect(none.beside).toBeNull();
        expect(none.dialog).toBe(true);
    });

    it("prefers under or above the button, and a scroll cannot keep a placement that stands beside it", () => {
        const roomy = decide(100, sized(300, 500), sized(260, 460), { windowWidth: 1440, openerLeft: 200 }).placement;
        expect(roomy.beside).toBeNull();
        const rooms = { below: 384, above: 364, beside: 800, besideSide: "right" } as const;
        const kept = { density: "regular", scroll: "lists", measured: sized(280, 500), beside: true } as const;
        expect(keepPlacement(kept, rooms)).toBeNull();
    });
    it("keeps clear of a toast beside the button too", () => {
        const options = { windowWidth: 1440, openerLeft: 200, toastTop: 828 };
        const placed = decide(560, sized(460, 600), sized(420, 560), options).placement;
        expect(placed.beside).toMatchObject({ side: "right" });
        expect((placed.beside?.top ?? 0) + placed.height).toBeLessThanOrEqual(828 - TOAST_CLEARANCE);
    });

    it("stays beside the button once it stands there, while that still fits", () => {
        const options = { windowWidth: 1440, openerLeft: 200 };
        expect(decide(100, sized(300, 500), sized(260, 460), options).placement.beside).toBeNull();
        const kept = decide(100, sized(300, 500), sized(260, 460), { ...options, besideFirst: true }).placement;
        expect(kept.beside).toMatchObject({ side: "right", top: 100 });
    });

    it("holds a popover beside its button at its top, taking what no longer fits from the lists", () => {
        const rooms = roomsFor({
            windowHeight: 900,
            windowWidth: 1440,
            openerTop: 400,
            openerBottom: 440,
            toastTop: null,
        });
        // From 232 down to 892 there are 660.
        expect(holdBeside(sized(470, 600), rooms, 232, 900)).toEqual({ height: 600, maxHeight: undefined });
        expect(holdBeside(sized(470, 684), rooms, 232, 900)).toEqual({ height: 660, maxHeight: 660 });
        expect(
            holdBeside(sized(600, 700), rooms, 232, 900),
            "the pinned part and 96 of the lists do not fit",
        ).toBeNull();
        expect(holdBeside(sized(300, 400), rooms, ABOVE_CLEARANCE - 1, 900), "above the header").toBeNull();
    });

    it("moves a toast aside only when it would meet the popover and fits beside it", () => {
        // A 300 wide toast centred in a 1440 window spans 570 to 870.
        expect(toastAside({ left: 900, right: 1220 }, 300, 1440), "clear of it already").toBeNull();
        expect(toastAside({ left: 743, right: 1063 }, 300, 1440), "centred in the 743 left of it").toBe(371.5);
        expect(toastAside({ left: 200, right: 520 + 100 }, 300, 1440), "or in the room right of it").toBe(1030);
        expect(toastAside({ left: 250, right: 1200 }, 300, 1440), "nowhere to go").toBeUndefined();
    });
});

describe("A popover under a row of buttons", () => {
    const row = { rowLeft: 558, rowTop: 391, rowBottom: 439, windowWidth: 1440, popoverWidth: 320 };
    /** Heights at the regular density, and at the compact one, which is 15% shorter in each part. */
    const heights = (natural: number, pinned: number) => (density: "regular" | "compact") =>
        density === "regular"
            ? { natural, pinned }
            : { natural: Math.round(natural * 0.85), pinned: Math.round(pinned * 0.85) };
    const under = (windowHeight: number) => windowHeight - EDGE_CLEARANCE - (439 + ROW_GAP);

    it("hangs 12px under the row from its left edge, whatever its height", () => {
        const short = placeUnderRow({ ...row, windowHeight: 1200, measure: heights(400, 300) });
        const tall = placeUnderRow({ ...row, windowHeight: 1200, measure: heights(900, 530) });
        expect(short.top).toBe(439 + ROW_GAP);
        expect(short.left).toBe(558);
        expect(short.above).toBe(false);
        expect(tall.top).toBe(short.top);
        expect(tall.left).toBe(short.left);
    });

    it("shows all of itself under the row when a tall window has the room, as the design draws it", () => {
        const placed = placeUnderRow({ ...row, windowHeight: 1200, measure: heights(701, 400) });
        expect(placed).toMatchObject({ maxHeight: undefined, density: "regular", scroll: "lists", above: false });
    });

    it("caps its height to the room below, so the lists scroll, when the pinned part and some lists fit", () => {
        const placed = placeUnderRow({ ...row, windowHeight: 1000, measure: heights(701, 400) });
        expect(placed).toMatchObject({ maxHeight: under(1000), density: "regular", scroll: "lists", above: false });
    });

    it("tightens its rows when only the compact pinned part and some lists fit under the row", () => {
        const room = under(900);
        // The regular pinned part and the least of the lists are 1px too tall, and the compact ones fit.
        const pinned = room - LISTS_VIEWPORT_MIN + 1;
        const placed = placeUnderRow({ ...row, windowHeight: 900, measure: heights(pinned + 300, pinned) });
        expect(placed).toMatchObject({ maxHeight: room, density: "compact", scroll: "lists", above: false });
    });

    it("never sends the page scrolling: in a laptop's window it scrolls whole, compact, in the room under the row", () => {
        // A 14-inch laptop's browser window, with the game page's popover of 654px, the statuses 522px of it.
        const placed = placeUnderRow({ ...row, windowHeight: 860, measure: heights(654, 522) });
        expect(placed).toMatchObject({ maxHeight: under(860), density: "compact", scroll: "panel", above: false });
        expect(placed.top).toBe(439 + ROW_GAP);
    });

    it("hangs above the row only when the room under it cannot show the least a popover shows, and above has more", () => {
        // The page is scrolled so far that the row sits near the window's bottom.
        const low = { ...row, rowTop: 700, rowBottom: 748 };
        const placed = placeUnderRow({ ...low, windowHeight: 860, measure: heights(654, 522) });
        // Above it there is 700 - 12 - 88 = 600px, which holds the whole popover in compact rows.
        expect(700 - ROW_GAP - ABOVE_CLEARANCE).toBe(600);
        expect(placed).toMatchObject({ above: true, top: 700 - ROW_GAP, maxHeight: undefined, density: "compact" });
        // With the least it shows still under the row, it stays there.
        const lowish = { ...row, rowTop: 600, rowBottom: 648 };
        const kept = placeUnderRow({ ...lowish, windowHeight: 860, measure: heights(654, 522) });
        expect(kept.above).toBe(false);
        expect(kept.maxHeight).toBe(LAST_RESORT_MIN_HEIGHT + 32);
    });

    it("stays inside the window's sides", () => {
        const near = placeUnderRow({ ...row, rowLeft: 1300, windowHeight: 1200, measure: heights(400, 300) });
        expect(near.left).toBe(1440 - 320 - SIDE_EDGE_CLEARANCE);
        const left = placeUnderRow({ ...row, rowLeft: 2, windowHeight: 1200, measure: heights(400, 300) });
        expect(left.left).toBe(SIDE_EDGE_CLEARANCE);
    });
});

describe("A row's menu under its button (owner batch 2026-12-18)", () => {
    const window900 = { windowWidth: 1440, windowHeight: 900, scrollX: 0, scrollY: 0 };
    const button = (top: number, left: number) => ({ top, bottom: top + 36, left, right: left + 118 });

    it("hangs 6px under the button, its left edge on the pill's, or its right edge on More's", () => {
        const start = placeMenu({ ...window900, opener: button(400, 500), width: 232, height: 260, align: "start" });
        // The design's 6px: 400 + 36 + 6.
        expect(start).toEqual({ left: 500, top: 442, above: false, maxHeight: null });
        const end = placeMenu({ ...window900, opener: button(400, 900), width: 296, height: 260, align: "end" });
        expect(end.left).toBe(900 + 118 - 296);
    });

    it("opens upward near the bottom when the room above holds it, never over its button", () => {
        const placed = placeMenu({ ...window900, opener: button(700, 500), width: 232, height: 300, align: "start" });
        expect(placed.above).toBe(true);
        expect(placed.top + 300, "6px above the button").toBe(694);
        expect(placed.maxHeight).toBeNull();
    });

    it("stays under the button when exactly enough room is left there", () => {
        const height = 900 - EDGE_CLEARANCE - (400 + 36 + MENU_GAP);
        const placed = placeMenu({ ...window900, opener: button(400, 500), width: 232, height, align: "start" });
        expect(placed.above).toBe(false);
        expect(placed.maxHeight).toBeNull();
    });

    it("takes the side with more room, capped to it, when neither side holds it", () => {
        const placed = placeMenu({ ...window900, opener: button(300, 500), width: 296, height: 800, align: "end" });
        const below = 900 - EDGE_CLEARANCE - (300 + 36 + MENU_GAP);
        expect(placed.above).toBe(false);
        expect(placed.maxHeight).toBe(below);
        const high = placeMenu({ ...window900, opener: button(600, 500), width: 296, height: 800, align: "end" });
        const overhead = 600 - MENU_GAP - EDGE_CLEARANCE;
        expect(high).toMatchObject({ above: true, top: EDGE_CLEARANCE, maxHeight: overhead });
    });

    it("keeps clear of the window's sides, and counts the page's scroll into its place", () => {
        const right = placeMenu({ ...window900, opener: button(100, 1400), width: 232, height: 200, align: "start" });
        expect(right.left).toBe(1440 - SIDE_EDGE_CLEARANCE - 232);
        const left = placeMenu({ ...window900, opener: button(100, 20), width: 296, height: 200, align: "end" });
        expect(left.left).toBe(SIDE_EDGE_CLEARANCE);
        const scrolled = placeMenu({
            ...window900,
            scrollX: 10,
            scrollY: 1200,
            opener: button(400, 500),
            width: 232,
            height: 200,
            align: "start",
        });
        expect(scrolled.top).toBe(1200 + 400 + 36 + MENU_GAP);
        expect(scrolled.left).toBe(510);
    });
});
