// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type CollectionPicker, type ImageSources, LibraryStatusKey, type PickerView, StandingKind } from "braindance";
import {
    type CSSProperties,
    type KeyboardEvent,
    type RefObject,
    useCallback,
    useEffect,
    useId,
    useLayoutEffect,
    useRef,
    useState,
} from "react";
import { createPortal } from "react-dom";
import { useApp } from "../../bridge/AppContext";
import { useObservable } from "../../bridge/useObservable";
import { strings } from "../../strings";
import { usePhoneLayout } from "../browse/PageParts";
import { useToastPresence } from "../shell/Toast";
import { useMediaQuery } from "../shell/useMediaQuery";
import { Button } from "../ui/Button";
import { CoverPicture } from "../ui/CoverCard";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { isComposing } from "../ui/isComposing";
import { Modal } from "../ui/Modal";
import { useDismiss } from "../ui/useDismiss";
import { useKeepFocus } from "../ui/useKeepFocus";
import { statusIcons } from "./CardParts";
import { returnFocus } from "./focusReturn";
import "./library.css";
import { libraryStrings } from "./libraryStrings";
import { GAME_MENU_GAP, type MenuPlace, placeMenu } from "./popoverPlacement";
import { usePopoverPlacement } from "./usePopoverPlacement";
import { type StatusCommit, useStatusCommit } from "./useStatusCommit";

const words = libraryStrings.picker;

const ARROW_KEYS = new Set(["ArrowUp", "ArrowDown", "ArrowLeft", "ArrowRight"]);

/** How long a saved choice may wait for the library to confirm it before the radios show what the library says. */
const SETTLE_MILLIS = 1500;

/**
 * How long a picker still reading the game's standing and the lists stays out of sight. The library is in memory once
 * it is read, so the choices are almost always there sooner, and the picker first shows as it will stay, not as a
 * loading box that then changes its size, its place, and its caption. A slower read shows the dimmed statuses.
 */
const REVEAL_DELAY_MILLIS = 400;

/** The collection statuses in the order the picker lists them. The wishlist is not one of them. */
const statuses = [
    LibraryStatusKey.Playing,
    LibraryStatusKey.Completed,
    LibraryStatusKey.Backlog,
    LibraryStatusKey.Paused,
    LibraryStatusKey.Dropped,
] as const;

/**
 * Which part of the picker shows: all of it, the statuses alone, which is what a row's status pill opens, or everything
 * but the statuses, for More on a row whose pill already shows the status.
 */
export type PickerPart = "all" | "status" | "lists";

/** The game the picker is open for, and the button that opened it, which takes focus back when it closes. */
export interface PickerTarget {
    gameId: number;
    name: string;
    opener: HTMLElement;
    /** The game's cover for the picker's header, when the opener has it. */
    image?: ImageSources | null | undefined;
    /**
     * Where the game stands in the library, as the screen that opened the picker shows it. With it the picker opens
     * ready, and only the list ticks wait for their read. Without it the picker waits for the game's read.
     */
    standing?: Standing;
    /** The game's status as the screen shows it, which a game in the collection needs for the picker to open ready. */
    status?: LibraryStatusKey["name"] | null;
    /** The part of the picker to show. All of it when not set, and all of it in a phone's sheet unless [partInSheet]. */
    part?: PickerPart;
    /**
     * Set when the game page's buttons open it: the part shows in a phone's sheet too. The statuses alone close the
     * sheet on a pick, and the lists alone keep the sheet's header.
     */
    partInSheet?: boolean;
    /** Set when the popover stays where its button was as it opened, even if the row of buttons reflows and moves it. */
    anchored?: boolean;
    /** Set when the statuses alone show the note that a wishlisted game moves into the collection on a pick. */
    wishlistNote?: boolean;
    /**
     * Set when a computer's list row opened it: the picker hangs from that button, lined up with the button's start, as
     * under the status pill, or its end, as under More. On a phone the row opens the picker's sheet all the same.
     */
    align?: "start" | "end";
    /** The list the game was shown on, when it was opened there: the picker starts with taking the game off it. */
    fromList?: { id: string; name: string };
}

/** Where a game stands in the library. */
export type Standing = "OnWishlist" | "InCollection" | "NotInLibrary";

/**
 * Opens and closes a screen's picker for one game at a time. A status chosen with the arrow keys is saved once the keys
 * rest, so it is flushed before the picker changes game or closes, whichever way it closes.
 */
export function usePickerTarget(picker: CollectionPicker) {
    const [target, setTarget] = useState<PickerTarget | null>(null);
    const commit = useStatusCommit(picker);
    const open = useCallback(
        (next: PickerTarget) => {
            commit.flush();
            setTarget(next);
            picker.open(
                next.gameId,
                next.standing ? StandingKind[next.standing] : undefined,
                next.status ? LibraryStatusKey[next.status] : undefined,
            );
        },
        [picker, commit],
    );
    const close = useCallback(() => {
        commit.flush();
        picker.close();
        setTarget(null);
    }, [picker, commit]);
    // A row's button opens its part of the picker, and closes it when it is the one open, as a menu button does.
    const toggle = useCallback(
        (next: PickerTarget) => {
            if (target && target.opener === next.opener && (target.part ?? "all") === (next.part ?? "all")) close();
            else open(next);
        },
        [target, open, close],
    );
    const prefetch = usePrefetchIntent(picker);
    return { target, open, close, toggle, commit, prefetch };
}

/** What a button that opens the picker spreads on itself to start reading early: see usePrefetchIntent. */
export type PickerIntent = ReturnType<typeof usePickerTarget>["prefetch"];

/**
 * How long the pointer rests on a button before the picker it opens starts reading, so a pointer passing by reads
 * nothing.
 */
const INTENT_MILLIS = 80;

/**
 * Handlers for a button that opens the picker, which start reading what the picker will show as soon as the player
 * shows the intent to press it: the pointer resting on it, a finger or the mouse going down, or the keyboard focus.
 * The press comes a moment later, and the picker opens with the game's lists already there. Each game is read once a
 * minute at most, however often this asks.
 */
function usePrefetchIntent(picker: CollectionPicker) {
    const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
    const cancel = useCallback(() => {
        if (timer.current !== null) clearTimeout(timer.current);
        timer.current = null;
    }, []);
    useEffect(() => cancel, [cancel]);
    return useCallback(
        (gameId: number | null | undefined) => {
            if (gameId == null) return {};
            const now = () => {
                cancel();
                picker.prefetch(gameId);
            };
            return {
                onPointerEnter: () => {
                    cancel();
                    timer.current = setTimeout(now, INTENT_MILLIS);
                },
                onPointerLeave: cancel,
                onPointerDown: now,
                onFocus: now,
            };
        },
        [picker, cancel],
    );
}

/**
 * The collection and lists picker. Phones get a modal sheet with the page inert behind it. Desktops get a popover under
 * the button that opened it, which also closes on an outside press. Every choice saves as it is made.
 */
export function PickerHost({
    picker,
    commit,
    target,
    onClose,
}: {
    picker: CollectionPicker;
    commit: StatusCommit;
    target: PickerTarget | null;
    onClose: () => void;
}) {
    const phone = usePhoneLayout();
    // A popover that finds no room for even its pinned part gives way to a dialog, once, as it first shows its choices.
    // It is chosen for one target, so a popover that has been shown never turns into a dialog, and the dialog stays one
    // however the window changes, until the picker closes.
    const [dialogFor, setDialogFor] = useState<PickerTarget | null>(null);
    if (!target) return null;
    if (target.align && !phone) return <RowPicker picker={picker} commit={commit} target={target} onClose={onClose} />;
    if (phone) {
        const sheetTarget = target.partInSheet ? target : { ...target, part: "all" as const };
        return <PickerSheet picker={picker} commit={commit} target={sheetTarget} onClose={onClose} />;
    }
    if (dialogFor === target) return <PickerDialog picker={picker} commit={commit} target={target} onClose={onClose} />;
    return (
        <PickerPopover
            picker={picker}
            commit={commit}
            target={target}
            onClose={onClose}
            onNeedsDialog={() => setDialogFor(target)}
        />
    );
}

/** What the wishlist note adds to the pinned part: two lines of small text and the gap above them. */
const WISHLIST_NOTE_SLACK = 52;

/** The windows that leave a dialog too little height for regular rows, and for the lists beside the pinned part. */
const SHORT_WINDOW_QUERY = "(max-height: 38.5rem)";
const VERY_SHORT_WINDOW_QUERY = "(max-height: 32.5rem)";

/** Whether the picker is still reading the game and its lists, which is what the dialog is busy with. */
function usePickerBusy(picker: CollectionPicker): boolean {
    return useObservable(picker.state).kind.name === "Loading";
}

/**
 * Whether the picker may be seen: once its choices are there, or once it has read for [REVEAL_DELAY_MILLIS]. It is laid
 * out and placed all along, and keeps the focus it is given, so nothing waits on it but the eye. Once seen, it stays.
 */
function useRevealed(busy: boolean): boolean {
    const [waited, setWaited] = useState(false);
    const shown = useRef(false);
    useEffect(() => {
        if (!busy) return;
        const timer = setTimeout(() => setWaited(true), REVEAL_DELAY_MILLIS);
        return () => clearTimeout(timer);
    }, [busy]);
    shown.current ||= !busy || waited;
    return shown.current;
}

/**
 * The picker as a centred dialog on a computer, for a window where not even the popover's pinned part fits above or
 * below its button. The page is inert behind it. Its statuses and footer stay in view and only the lists scroll, with
 * the rows tightened in a short window, and the whole dialog scrolls in one too short for those.
 */
function PickerDialog({
    picker,
    commit,
    target,
    onClose,
}: {
    picker: CollectionPicker;
    commit: StatusCommit;
    target: PickerTarget;
    onClose: () => void;
}) {
    const titleId = useId();
    const short = useMediaQuery(SHORT_WINDOW_QUERY);
    const veryShort = useMediaQuery(VERY_SHORT_WINDOW_QUERY);
    const busy = usePickerBusy(picker);
    const revealed = useRevealed(busy);
    return (
        <Modal
            busy={busy}
            labelledBy={titleId}
            onClose={onClose}
            returnFocus={target.opener}
            restoreFocus={(opener) => returnFocus(opener, target.gameId)}
            initialFocus="dialog"
            className={classes("bd-picker bd-picker--pinned bd-picker--dialog", !revealed && "is-settling")}
            data={{ "data-density": short ? "compact" : "regular", "data-scroll": veryShort ? "panel" : "lists" }}
        >
            <PickerBody picker={picker} commit={commit} target={target} titleId={titleId} onClose={onClose} />
        </Modal>
    );
}

function PickerSheet({
    picker,
    commit,
    target,
    onClose,
}: {
    picker: CollectionPicker;
    commit: StatusCommit;
    target: PickerTarget;
    onClose: () => void;
}) {
    const titleId = useId();
    const busy = usePickerBusy(picker);
    const revealed = useRevealed(busy);
    return (
        <Modal
            busy={busy}
            labelledBy={titleId}
            onClose={onClose}
            returnFocus={target.opener}
            restoreFocus={(opener) => returnFocus(opener, target.gameId)}
            initialFocus="dialog"
            sheet
            className={classes("bd-picker", !revealed && "is-settling")}
        >
            <PickerBody picker={picker} commit={commit} target={target} titleId={titleId} onClose={onClose} />
        </Modal>
    );
}

function PickerPopover({
    picker,
    commit,
    target,
    onClose,
    onNeedsDialog,
}: {
    picker: CollectionPicker;
    commit: StatusCommit;
    target: PickerTarget;
    onClose: () => void;
    onNeedsDialog: () => void;
}) {
    const titleId = useId();
    const panel = useRef<HTMLDivElement>(null);
    const opener = useRef<HTMLElement | null>(target.opener);
    opener.current = target.opener;
    // The toast is outside the popover but belongs to what it did: pressing Undo or closing it leaves the popover open.
    const toast = useToastPresence();
    useDismiss(true, onClose, opener, panel, toast.region);
    useKeepFocus(panel, toast.region);
    // The statuses are there from Loading on, which is when the popover can tell whether a dialog suits better.
    const kind = useObservable(picker.state).kind.name;
    const ready = kind === "Loading" || kind === "Open";
    const revealed = useRevealed(kind === "Loading");
    // A game whose standing is not known as it opens may show a wishlist note when it is open, which is taller.
    const slack = kind === "Loading" && target.standing === undefined ? WISHLIST_NOTE_SLACK : 0;
    useEffect(() => {
        panel.current?.focus({ preventScroll: true });
        const button = target.opener;
        const gameId = target.gameId;
        return () => returnFocus(button, gameId);
    }, [target.opener, target.gameId]);
    // Placed under its button, or above it, and capped to the room it has: see usePopoverPlacement.
    const placement = usePopoverPlacement(panel, target.opener, toast, { ready, content: kind, slack, onNeedsDialog });
    // Drawn in body at page coordinates: inside the game page's hero, which clips what falls outside it, it would be
    // placed from the hero's corner and cut off.
    return createPortal(
        <div
            ref={panel}
            role="dialog"
            aria-labelledby={titleId}
            aria-busy={kind === "Loading" || undefined}
            tabIndex={-1}
            className={classes("bd-picker bd-picker--pinned bd-picker--popover", !revealed && "is-settling")}
            data-density={placement.density}
            data-scroll={placement.scroll}
            style={placement.style}
        >
            <PickerBody picker={picker} commit={commit} target={target} titleId={titleId} onClose={onClose} />
        </div>,
        document.body,
    );
}

/**
 * Places a row's picker under its button, or above it near the window's bottom, from the first frame on: it is
 * measured before it is painted, and placed again when its size or the window's changes. It is drawn in the page's
 * coordinates, so it scrolls with the row it belongs to.
 */
function useRowPlacement(
    panel: RefObject<HTMLDivElement | null>,
    opener: HTMLElement,
    align: "start" | "end",
    anchored: boolean,
): CSSProperties {
    const [place, setPlace] = useState<MenuPlace | null>(null);
    useLayoutEffect(() => {
        const box = panel.current;
        if (!box) return;
        // An anchored picker stays where its button was when it opened, in page coordinates, even if the row reflows
        // and moves the button, as removing a game from the collection widens the row. Only a new window size reads
        // the button again.
        let anchor: { left: number; right: number; top: number; bottom: number } | null = null;
        const openerBox = () => {
            const live = opener.getBoundingClientRect();
            if (!anchored) return live;
            anchor ??= {
                left: live.left + window.scrollX,
                right: live.right + window.scrollX,
                top: live.top + window.scrollY,
                bottom: live.bottom + window.scrollY,
            };
            return {
                left: anchor.left - window.scrollX,
                right: anchor.right - window.scrollX,
                top: anchor.top - window.scrollY,
                bottom: anchor.bottom - window.scrollY,
            };
        };
        const resized = () => {
            anchor = null;
            update();
        };
        const update = () => {
            const borders = box.offsetHeight - box.clientHeight;
            const next = placeMenu({
                opener: openerBox(),
                width: box.offsetWidth,
                height: box.scrollHeight + borders,
                windowWidth: document.documentElement.clientWidth || window.innerWidth,
                windowHeight: window.innerHeight,
                scrollX: window.scrollX,
                scrollY: window.scrollY,
                align,
                gap: anchored ? GAME_MENU_GAP : undefined,
                below: anchored,
            });
            setPlace((shown) =>
                shown &&
                shown.left === next.left &&
                shown.top === next.top &&
                shown.above === next.above &&
                shown.maxHeight === next.maxHeight
                    ? shown
                    : next,
            );
        };
        update();
        // Every browser the app supports has it. The guard is for test runners without one.
        const sized = typeof ResizeObserver === "undefined" ? undefined : new ResizeObserver(update);
        sized?.observe(box);
        window.addEventListener("resize", resized);
        return () => {
            sized?.disconnect();
            window.removeEventListener("resize", resized);
        };
    }, [panel, opener, align, anchored]);
    // Placed before the first paint, so this is never seen. It is not `visibility: hidden`, which would refuse the
    // focus the picker gives in the same frame.
    if (!place) return { left: 0, top: 0, opacity: 0 };
    return { left: place.left, top: place.top, ...(place.maxHeight != null ? { maxHeight: place.maxHeight } : {}) };
}

/**
 * The picker as a popover from a computer's list row: 6px under the status pill, lined up with its left edge, or under
 * More, lined up with its right edge, and above its button near the window's bottom. It is the same picker as
 * everywhere, in the part the button asks for, without the header, since the row it belongs to stays tinted. The
 * statuses alone put the focus on the chosen one, or the first, so the arrow keys move it at once. Escape or a press
 * outside closes it with the focus back on its button.
 */
function RowPicker({
    picker,
    commit,
    target,
    onClose,
}: {
    picker: CollectionPicker;
    commit: StatusCommit;
    target: PickerTarget;
    onClose: () => void;
}) {
    const titleId = useId();
    const panel = useRef<HTMLDivElement>(null);
    const opener = useRef<HTMLElement | null>(target.opener);
    opener.current = target.opener;
    // The toast is outside the picker but belongs to what it did: pressing Undo leaves the picker open.
    const toast = useToastPresence();
    useDismiss(true, onClose, opener, panel, toast.region);
    useKeepFocus(panel, toast.region);
    const kind = useObservable(picker.state).kind.name;
    const revealed = useRevealed(kind === "Loading");
    const part = target.part ?? "all";
    const style = useRowPlacement(panel, target.opener, target.align ?? "start", target.anchored === true);
    useEffect(() => {
        panel.current?.focus({ preventScroll: true });
        const button = target.opener;
        const gameId = target.gameId;
        return () => returnFocus(button, gameId);
    }, [target.opener, target.gameId]);
    const radioFocused = useRef(false);
    // After the effect above has given the picker the focus, which it keeps while it reads.
    useEffect(() => {
        const box = panel.current;
        if (part !== "status" || kind !== "Open" || radioFocused.current || !box) return;
        if (!box.contains(document.activeElement)) return;
        radioFocused.current = true;
        const radios = [...box.querySelectorAll<HTMLInputElement>('input[type="radio"]')];
        (radios.find((radio) => radio.checked) ?? radios[0])?.focus({ preventScroll: true });
        // A picker put up again, as React's strict mode does once, gives the radio the focus again.
        return () => {
            radioFocused.current = false;
        };
    }, [part, kind]);
    // Drawn in body, at page coordinates, so the table's rows clip nothing of it.
    return createPortal(
        <div
            ref={panel}
            role="dialog"
            aria-label={part === "status" ? words.status : undefined}
            aria-labelledby={part === "status" ? undefined : titleId}
            aria-busy={kind === "Loading" || undefined}
            tabIndex={-1}
            className={classes(
                "bd-picker bd-picker--row",
                part === "status" && "bd-picker--status",
                target.partInSheet && "bd-picker--inline-footer",
                !revealed && "is-settling",
            )}
            style={style}
        >
            <PickerBody
                picker={picker}
                commit={commit}
                target={target}
                titleId={titleId}
                head={part === "status" ? "none" : "hidden"}
                onClose={onClose}
            />
        </div>,
        document.body,
    );
}

/**
 * What every picker holds. [head] is the header with the game's cover and name, "hidden" for a popover from a row,
 * which keeps the name for screen readers only, or "none" for the statuses alone, which their dialog names.
 */
function PickerBody({
    picker,
    commit,
    target,
    titleId,
    head = "shown",
    onClose,
}: {
    picker: CollectionPicker;
    commit: StatusCommit;
    target: PickerTarget;
    titleId: string;
    head?: "shown" | "hidden" | "none";
    onClose: () => void;
}) {
    const view = useObservable(picker.state);
    const known = view.kind.name === "Open" ? (view.standing?.name ?? "NotInLibrary") : target.standing;
    return (
        <>
            {head !== "none" && (
                <div className={head === "hidden" ? "bd-visually-hidden" : "bd-picker__head"}>
                    {head === "shown" && target.image && (
                        <CoverPicture
                            image={target.image}
                            sizes="40px"
                            className="bd-picker__cover"
                            alt=""
                            loading="eager"
                            decoding="async"
                        />
                    )}
                    <h2 id={titleId} className="bd-picker__title">
                        <span className="bd-picker__caption">
                            {known === "InCollection" ? words.captionIn : words.caption}
                        </span>{" "}
                        <span className="bd-picker__name">{target.name}</span>
                    </h2>
                </div>
            )}
            {(view.kind.name === "Loading" || view.kind.name === "Open") && (
                <PickerChoices picker={picker} commit={commit} view={view} target={target} onClose={onClose} />
            )}
            {view.kind.name === "Failed" && (
                <>
                    <div className="bd-picker__note" role="alert">
                        <p>{words.failed}</p>
                        <Button variant="secondary" onClick={() => picker.retry()}>
                            {words.retry}
                        </Button>
                    </div>
                    <div className="bd-picker__footer">
                        <Button variant="secondary" onClick={onClose}>
                            {words.close}
                        </Button>
                    </div>
                </>
            )}
        </>
    );
}

/**
 * The status the radios show. The radios are native, so the arrow keys move the checked one at once, as the WAI-ARIA
 * radio group pattern has it, and what they show is [chosen] until the choice is saved and the view says so.
 */
function useChosenStatus(commit: StatusCommit, saved: string | undefined) {
    const [chosen, setChosen] = useState<string | null>(null);
    const [settling, setSettling] = useState(false);
    const arrows = useRef(false);
    // Whenever a choice is handed to the picker, by a click, a key or the idle timer, the radio is on trial: it gives
    // way to what the library says once the library confirms it, or after a while if it never does.
    useEffect(() => commit.onFlushed(() => setSettling(true)), [commit]);
    // A new confirmed standing, such as a removal, is the library's word. Only a choice still waiting is kept over it.
    // biome-ignore lint/correctness/useExhaustiveDependencies: runs when the library's standing changes, and only then.
    useEffect(() => {
        if (!commit.waiting()) setChosen(null);
    }, [saved]);
    useEffect(() => {
        if (!settling) return;
        if (saved === chosen) {
            setChosen(null);
            setSettling(false);
            return;
        }
        const timer = setTimeout(() => {
            setChosen(null);
            setSettling(false);
        }, SETTLE_MILLIS);
        return () => clearTimeout(timer);
    }, [settling, saved, chosen]);
    const choose = (status: LibraryStatusKey, now: boolean) => {
        setChosen(status.name);
        commit.choose(status, now);
    };
    return {
        shown: chosen ?? saved,
        /** Arrow keys move the checked radio. Every other way to check one is a decision, and says so. */
        onChange(status: LibraryStatusKey): boolean {
            const decided = !arrows.current;
            choose(status, decided);
            return decided;
        },
        /** Whether the key that is down is an arrow key, which moves the checked radio without deciding. */
        moving: () => arrows.current,
        onKeyDown(event: KeyboardEvent<HTMLInputElement>, status: LibraryStatusKey) {
            arrows.current = ARROW_KEYS.has(event.key);
            if (arrows.current) return;
            if (event.key === "Enter") {
                event.preventDefault();
                choose(status, true);
            } else if (event.key === " " && commit.waiting()) {
                // Space on the radio the arrows stopped on is no change to the browser, but it is a decision.
                commit.flush();
            }
        },
        /** The browser checks the radio an arrow key moves to, and moves the focus, before the key comes up. */
        endKey: () => {
            arrows.current = false;
        },
    };
}

/** The state a [StatusGroup] shows and acts on once the choices are there. */
type ChosenStatus = ReturnType<typeof useChosenStatus>;

/**
 * The five statuses, each an icon in a round mark that fills for the chosen one, on a tinted row. While where the game
 * stands is read they are there, disabled, because the popover or the dialog is sized by this part. [alone] is the
 * part a row's status pill opens: no visible heading and no hints, and a decision closes it ([onDecided]), as a pick
 * in a menu does. Arrow keys still move the choice without closing it.
 */
function StatusGroup({
    status,
    alone,
    onDecided,
}: {
    status: ChosenStatus | null;
    alone: boolean;
    onDecided: () => void;
}) {
    const groupName = useId();
    const nameId = useId();
    return (
        <fieldset
            className="bd-picker__group"
            aria-labelledby={nameId}
            onKeyUp={status?.endKey}
            onPointerDown={status?.endKey}
        >
            <legend className={alone ? "bd-visually-hidden" : "bd-picker__legend"}>
                <span className="bd-picker__legend-row">
                    <span id={nameId}>{words.status}</span>
                    <span className="bd-picker__any">{words.pickOne}</span>
                </span>
            </legend>
            {statuses.map((option) => {
                const selected = status?.shown === option.name;
                const label = strings.libraryNotice.status[option.name];
                return (
                    <label
                        key={option.name}
                        className={classes("bd-picker__option bd-picker__option--status", selected && "is-selected")}
                    >
                        <input
                            type="radio"
                            name={groupName}
                            className="bd-visually-hidden"
                            checked={selected}
                            disabled={status === null}
                            onChange={() => {
                                if (status?.onChange(option) && alone) onDecided();
                            }}
                            // A press on the status that is already chosen changes nothing, and still decides.
                            onClick={() => {
                                if (alone && selected && status && !status.moving()) onDecided();
                            }}
                            onKeyDown={(event) => {
                                status?.onKeyDown(event, option);
                                if (alone && status && event.key === "Enter") onDecided();
                            }}
                        />
                        <span className="bd-picker__mark" aria-hidden="true">
                            <Icon name={statusIcons[option.name]} size={14} strokeWidth={2.2} />
                        </span>
                        <span className="bd-picker__option-name">{label}</span>
                        {!alone && (
                            <span className="bd-picker__option-hint">
                                {words.hints[option.name as keyof typeof words.hints]}
                            </span>
                        )}
                    </label>
                );
            })}
        </fieldset>
    );
}

/**
 * Taking the game off the list the picker was opened from, first, above a divider. It is there from the start, since
 * the game was shown on the list, and leaves only once the picker knows the game is no longer on it. It saves, closes
 * the picker, and the toast offers Undo.
 */
function ListRemoval({
    picker,
    commit,
    view,
    list,
    onClose,
}: {
    picker: CollectionPicker;
    commit: StatusCommit;
    view: PickerView;
    list: { id: string; name: string };
    onClose: () => void;
}) {
    const open = view.kind.name === "Open";
    if (open && view.listsKnown && !view.lists.some((each) => each.id === list.id && each.ticked)) return null;
    return (
        <>
            <button
                type="button"
                className="bd-picker__action"
                disabled={!open}
                onClick={() => {
                    commit.flush();
                    picker.removeFromList(list.id);
                    onClose();
                }}
            >
                <span className="bd-picker__icon" aria-hidden="true">
                    <Icon name="minusCircle" size={16} strokeWidth={1.8} />
                </span>
                {words.removeFromList(list.name)}
            </button>
            <span className="bd-picker__divider" aria-hidden="true" />
        </>
    );
}

/**
 * The lists, each with a box. Until the game's place on them is read they are there with their names, their boxes
 * empty and not yet pressable, so the picker keeps the room they take. Until the lists themselves are read, a note
 * says so. A failed read offers to try again.
 */
function ListsGroup({ picker, view }: { picker: CollectionPicker; view: PickerView }) {
    const nameId = useId();
    const open = view.kind.name === "Open";
    return (
        <div className="bd-picker__lists">
            <fieldset className="bd-picker__group" aria-labelledby={nameId} aria-busy={!view.listsKnown || undefined}>
                <legend className="bd-picker__legend">
                    <span className="bd-picker__legend-row">
                        <span id={nameId}>{words.lists}</span>
                        <span className="bd-picker__any">{words.anyNumber}</span>
                    </span>
                </legend>
                {view.listsFailed ? (
                    <div className="bd-picker__note" role="alert">
                        <p>{words.failed}</p>
                        <Button variant="secondary" onClick={() => picker.retry()}>
                            {words.retry}
                        </Button>
                    </div>
                ) : (
                    !view.listsRead && <p className="bd-picker__note">{words.loading}</p>
                )}
                {!view.listsFailed &&
                    view.lists.map((list) => (
                        <label
                            key={list.id}
                            className={classes(
                                "bd-picker__option",
                                list.ticked && "is-selected",
                                !view.listsKnown && "is-pending",
                            )}
                        >
                            <input
                                type="checkbox"
                                className="bd-visually-hidden"
                                checked={list.ticked}
                                disabled={!view.listsKnown}
                                onChange={() => picker.toggleList(list.id)}
                            />
                            <span className="bd-picker__box" aria-hidden="true">
                                {list.ticked && <Icon name="check" size={12} strokeWidth={3} />}
                            </span>
                            <span className="bd-picker__option-name">{list.name}</span>
                            <span className="bd-picker__option-hint">
                                {list.countText}
                                <span className="bd-visually-hidden"> {words.gamesUnit(list.count)}</span>
                            </span>
                        </label>
                    ))}
                {open && view.listsRead && <NewListRow picker={picker} view={view} />}
            </fieldset>
        </div>
    );
}

/**
 * The parts of the picker [target] asks for, loading or open. They are the same elements in both, so nothing moves or
 * loses focus when the choices arrive. The picker is open as soon as where the game stands is known, which the
 * screen that opened it usually tells it: only the lists then wait. The footer is the one the game's standing shows.
 */
function PickerChoices({
    picker,
    commit,
    view,
    target,
    onClose,
}: {
    picker: CollectionPicker;
    commit: StatusCommit;
    view: PickerView;
    target: PickerTarget;
    onClose: () => void;
}) {
    const open = view.kind.name === "Open";
    const part = target.part ?? "all";
    const standing: Standing = open ? (view.standing?.name ?? "NotInLibrary") : (target.standing ?? "NotInLibrary");
    const status = useChosenStatus(commit, view.status?.name);
    return (
        <>
            {target.fromList && part !== "status" && (
                <ListRemoval picker={picker} commit={commit} view={view} list={target.fromList} onClose={onClose} />
            )}
            {standing === "OnWishlist" && (part !== "status" || target.wishlistNote) && (
                <p className="bd-picker__note bd-picker__note--wishlist">
                    <Icon name="heart" size={16} strokeWidth={1.8} />
                    <span>{words.wishlistNote}</span>
                </p>
            )}
            {part !== "lists" && (
                <StatusGroup status={open ? status : null} alone={part === "status"} onDecided={onClose} />
            )}
            {part === "all" && <span className="bd-picker__divider" aria-hidden="true" />}
            {part !== "status" && <ListsGroup picker={picker} view={view} />}
            {part !== "status" && (
                <PickerFooter standing={standing} loading={!open} commit={commit} picker={picker} onClose={onClose} />
            )}
        </>
    );
}

/**
 * What the picker closes with: a line saying choices save as they are made, or the button that takes the game out of
 * the collection or off the wishlist, and Done. While the choices load, the same footer is there with its remove
 * button disabled, so the picker is as tall loading as open.
 */
function PickerFooter({
    standing,
    loading = false,
    commit,
    picker,
    onClose,
}: {
    standing: Standing;
    loading?: boolean;
    commit: StatusCommit;
    picker: CollectionPicker;
    onClose: () => void;
}) {
    return (
        <div className="bd-picker__footer">
            {standing === "NotInLibrary" && <span className="bd-picker__saved">{words.saved}</span>}
            {standing === "InCollection" && (
                <button
                    type="button"
                    className="bd-picker__remove"
                    disabled={loading}
                    onClick={() => {
                        commit.flush();
                        picker.removeFromCollection();
                    }}
                >
                    {words.removeFromCollection}
                </button>
            )}
            {standing === "OnWishlist" && (
                <button
                    type="button"
                    className="bd-picker__remove"
                    disabled={loading}
                    onClick={() => {
                        commit.flush();
                        picker.removeFromWishlist();
                    }}
                >
                    {words.removeFromWishlist}
                </button>
            )}
            <Button variant="secondary" block onClick={onClose}>
                {words.done}
            </Button>
        </div>
    );
}

/** "New list" turns into a name field in place. Enter makes the list and ticks it for the game. */
function NewListRow({ picker, view }: { picker: CollectionPicker; view: PickerView }) {
    const app = useApp();
    const [editing, setEditing] = useState(false);
    const [problem, setProblem] = useState(false);
    const field = useRef<HTMLInputElement>(null);
    const newListButton = useRef<HTMLButtonElement>(null);
    // The field goes away when it makes the list, which would drop the focus to the page: the button takes it.
    const refocusButton = useRef(false);
    const fieldId = useId();
    useEffect(() => {
        if (editing) {
            field.current?.focus();
        } else if (refocusButton.current) {
            refocusButton.current = false;
            newListButton.current?.focus();
        }
    }, [editing]);
    if (!view.canCreateList) {
        return <p className="bd-picker__note">{words.listCap(String(view.maxLists ?? ""))}</p>;
    }
    if (!editing) {
        return (
            <button ref={newListButton} type="button" className="bd-picker__new" onClick={() => setEditing(true)}>
                <span className="bd-picker__icon" aria-hidden="true">
                    <Icon name="plus" size={16} strokeWidth={2} />
                </span>
                {words.newList}
            </button>
        );
    }
    const submit = () => {
        const result = picker.createList(field.current?.value ?? "");
        setProblem(result !== undefined && result !== null);
        if (result === undefined || result === null) {
            if (field.current) field.current.value = "";
            refocusButton.current = true;
            setEditing(false);
        }
    };
    return (
        <div className="bd-picker__create">
            <label htmlFor={fieldId} className="bd-visually-hidden">
                {words.newListName}
            </label>
            <input
                ref={field}
                id={fieldId}
                className="bd-picker__input"
                maxLength={app.libraryRules.maxName}
                placeholder={words.newListName}
                aria-invalid={problem || undefined}
                onKeyDown={(event) => {
                    if (event.key !== "Enter" || isComposing(event.nativeEvent)) return;
                    event.preventDefault();
                    submit();
                }}
            />
            <Button variant="secondary" onClick={submit}>
                {words.createAndTick}
            </Button>
            {problem && (
                <p className="bd-picker__problem" role="alert">
                    {words.nameProblem}
                </p>
            )}
        </div>
    );
}
