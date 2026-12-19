// SPDX-License-Identifier: MPL-2.0

import { type CollectionPicker, LibraryStatusKey, type PickerView } from "braindance";
import {
    type CSSProperties,
    type KeyboardEvent,
    type ReactNode,
    type RefObject,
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
import { useToastPresence } from "../shell/Toast";
import { classes } from "../ui/classes";
import { Icon, type IconName } from "../ui/Icon";
import { useDismiss } from "../ui/useDismiss";
import { statusIcons } from "./CardParts";
import { nextInTabOrder, returnFocus } from "./focusReturn";
import { libraryStrings } from "./libraryStrings";
import type { PickerTarget, Standing } from "./PickerParts";
import { type MenuPlace, placeMenu } from "./popoverPlacement";
import type { StatusCommit } from "./useStatusCommit";

const words = libraryStrings.rowMenu;

/** The page a row is on, which decides what its More menu holds. */
export type RowPlace = { kind: "collection" } | { kind: "wishlist" } | { kind: "list"; id: string; name: string };

/** Which of a row's two menus is open: the pill's statuses, or More with everything else. */
export interface RowMenuSpec {
    kind: "status" | "more";
    place: RowPlace;
}

/** The collection statuses in the order the menus list them. */
const statuses = [
    LibraryStatusKey.Playing,
    LibraryStatusKey.Completed,
    LibraryStatusKey.Backlog,
    LibraryStatusKey.Paused,
    LibraryStatusKey.Dropped,
] as const;

const ITEM = "[data-menu-item]";

/** The menu's items in order, which the arrow keys, Home, End and the letters move through. */
function menuItems(menu: HTMLElement | null): HTMLElement[] {
    return menu ? [...menu.querySelectorAll<HTMLElement>(ITEM)] : [];
}

/**
 * Places the menu under its button, or above it near the window's bottom, from the first frame on: it is measured
 * before it is painted, and placed again when its size or the window's changes. It is drawn in the page's coordinates,
 * so it scrolls with the row it belongs to.
 */
function useMenuPlacement(
    panel: RefObject<HTMLDivElement | null>,
    opener: HTMLElement,
    align: "start" | "end",
): CSSProperties {
    const [place, setPlace] = useState<MenuPlace | null>(null);
    useLayoutEffect(() => {
        const menu = panel.current;
        if (!menu) return;
        const update = () => {
            const box = opener.getBoundingClientRect();
            const borders = menu.offsetHeight - menu.clientHeight;
            const next = placeMenu({
                opener: box,
                width: menu.offsetWidth,
                height: menu.scrollHeight + borders,
                windowWidth: document.documentElement.clientWidth || window.innerWidth,
                windowHeight: window.innerHeight,
                scrollX: window.scrollX,
                scrollY: window.scrollY,
                align,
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
        sized?.observe(menu);
        window.addEventListener("resize", update);
        return () => {
            sized?.disconnect();
            window.removeEventListener("resize", update);
        };
    }, [panel, opener, align]);
    // Placed before the first paint, so this is never seen. It is not `visibility: hidden`, which would refuse the focus
    // the menu gives its first item in the same frame.
    if (!place) return { left: 0, top: 0, opacity: 0 };
    return { left: place.left, top: place.top, ...(place.maxHeight != null ? { maxHeight: place.maxHeight } : {}) };
}

function MenuIcon({ name }: { name: IconName }) {
    return (
        <span className="bd-row-menu__icon" aria-hidden="true">
            <Icon name={name} size={16} strokeWidth={1.8} />
        </span>
    );
}

/** A group's heading row: its name, and a quiet hint on the right. */
function Group({ title, hint, children }: { title: string; hint: string; children: ReactNode }) {
    const id = useId();
    return (
        // biome-ignore lint/a11y/useSemanticElements: a group of menu items, as the WAI-ARIA menu pattern has it, not of fields.
        <div role="group" aria-labelledby={id} className="bd-row-menu__group">
            <div className="bd-row-menu__head">
                <span id={id}>{title}</span>
                <span className="bd-row-menu__hint">{hint}</span>
            </div>
            {children}
        </div>
    );
}

function Divider() {
    return <span className="bd-row-menu__divider" aria-hidden="true" />;
}

/** The five statuses, with a check on [current]. A pick saves and closes the menu. */
function StatusItems({ current, onPick }: { current: string | null; onPick: (status: LibraryStatusKey) => void }) {
    return (
        <>
            {statuses.map((status) => {
                const on = current === status.name;
                return (
                    <button
                        key={status.name}
                        type="button"
                        role="menuitemradio"
                        aria-checked={on}
                        tabIndex={-1}
                        data-menu-item=""
                        className={classes("bd-row-menu__item", on && "is-current")}
                        onClick={() => onPick(status)}
                    >
                        <MenuIcon name={statusIcons[status.name]} />
                        <span className="bd-row-menu__label">{strings.libraryNotice.status[status.name]}</span>
                        <span className="bd-row-menu__check" aria-hidden="true">
                            <Icon name="check" size={16} strokeWidth={2.2} />
                        </span>
                    </button>
                );
            })}
        </>
    );
}

/** "New list" turns into a name field in place. Enter makes the list and ticks it for the game, and the menu stays. */
function NewListItem({ picker, view }: { picker: CollectionPicker; view: PickerView }) {
    const app = useApp();
    const [editing, setEditing] = useState(false);
    const [problem, setProblem] = useState(false);
    const field = useRef<HTMLInputElement>(null);
    const button = useRef<HTMLButtonElement>(null);
    const refocus = useRef(false);
    const fieldId = useId();
    useEffect(() => {
        if (editing) field.current?.focus();
        else if (refocus.current) {
            refocus.current = false;
            button.current?.focus();
        }
    }, [editing]);
    if (!view.canCreateList) {
        return <p className="bd-row-menu__note">{words.listCap(String(view.maxLists ?? ""))}</p>;
    }
    if (!editing) {
        return (
            <button
                ref={button}
                type="button"
                role="menuitem"
                tabIndex={-1}
                data-menu-item=""
                className="bd-row-menu__item bd-row-menu__item--quiet"
                onClick={() => setEditing(true)}
            >
                <MenuIcon name="plus" />
                <span className="bd-row-menu__label">{words.newList}</span>
            </button>
        );
    }
    const stopEditing = () => {
        refocus.current = true;
        setProblem(false);
        setEditing(false);
    };
    const submit = () => {
        const result = picker.createList(field.current?.value ?? "");
        const refused = result !== undefined && result !== null;
        setProblem(refused);
        if (!refused) stopEditing();
    };
    return (
        <div className="bd-row-menu__create">
            <label htmlFor={fieldId} className="bd-visually-hidden">
                {words.newListName}
            </label>
            <input
                ref={field}
                id={fieldId}
                className="bd-row-menu__input"
                maxLength={app.libraryRules.maxName}
                placeholder={words.newListName}
                aria-invalid={problem || undefined}
                onKeyDown={(event) => {
                    if (event.key === "Enter") {
                        event.preventDefault();
                        submit();
                    } else if (event.key === "Escape") {
                        // The field closes, and the menu stays.
                        event.preventDefault();
                        event.stopPropagation();
                        stopEditing();
                    }
                }}
            />
            <button type="button" className="bd-row-menu__create-button" onClick={submit}>
                {words.create}
            </button>
            {problem && (
                <p className="bd-row-menu__problem" role="alert">
                    {words.nameProblem}
                </p>
            )}
        </div>
    );
}

/** The lists with a box each, ticked for the lists the game is on, and New list. A tick saves and the menu stays. */
function ListItems({ picker, view }: { picker: CollectionPicker; view: PickerView }) {
    return (
        <Group title={words.lists} hint={words.anyNumber}>
            {view.kind.name !== "Open" && <p className="bd-row-menu__note">{words.loading}</p>}
            {view.kind.name === "Open" &&
                view.lists.map((list) => (
                    <button
                        key={list.id}
                        type="button"
                        role="menuitemcheckbox"
                        aria-checked={list.ticked}
                        tabIndex={-1}
                        data-menu-item=""
                        className={classes("bd-row-menu__item", list.ticked && "is-current")}
                        onClick={() => picker.toggleList(list.id)}
                    >
                        <span className="bd-row-menu__box" aria-hidden="true">
                            <Icon name="check" size={12} strokeWidth={3} />
                        </span>
                        <span className="bd-row-menu__label bd-row-menu__label--clip">{list.name}</span>
                        <span className="bd-row-menu__count">{list.countText}</span>
                    </button>
                ))}
            {view.kind.name === "Open" && <NewListItem picker={picker} view={view} />}
        </Group>
    );
}

/** The red item that takes the game out, always last, below a divider. It waits for the game's standing to be read. */
function RemoveItem({ label, ready, onPress }: { label: string; ready: boolean; onPress: () => void }) {
    return (
        <>
            <Divider />
            <button
                type="button"
                role="menuitem"
                tabIndex={-1}
                data-menu-item=""
                aria-disabled={!ready || undefined}
                className="bd-row-menu__item bd-row-menu__item--danger"
                onClick={() => ready && onPress()}
            >
                <MenuIcon name="trash" />
                <span className="bd-row-menu__label">{label}</span>
            </button>
        </>
    );
}

/**
 * The menus of a computer's list rows. The pill's menu is always the five statuses. More holds everything else: on the
 * collection's pages the lists and Remove from collection, on the wishlist the statuses that move the game to the
 * collection first, and on a list Remove from this list first and the status too, since the row shows it as text.
 * A status pick saves and closes. List ticks save and the menu stays, so several lists take one visit. Up and Down,
 * Home, End and a letter move through the items. Escape or a press outside closes it with the focus back on the
 * button. Tab closes it and goes on to the control after the button, and Shift+Tab goes back to the button.
 */
export function RowMenu({
    picker,
    commit,
    target,
    spec,
    onClose,
}: {
    picker: CollectionPicker;
    commit: StatusCommit;
    target: PickerTarget;
    spec: RowMenuSpec;
    onClose: () => void;
}) {
    const panel = useRef<HTMLDivElement>(null);
    const opener = useRef<HTMLElement | null>(target.opener);
    opener.current = target.opener;
    // The toast is outside the menu but belongs to what it did: pressing Undo leaves the menu open.
    const toast = useToastPresence();
    useDismiss(true, onClose, opener, panel, toast.region);
    const view = useObservable(picker.state);
    const open = view.kind.name === "Open";
    const standing: Standing = open ? (view.standing?.name ?? "NotInLibrary") : (target.standing ?? "NotInLibrary");
    const current = open ? (view.status?.name ?? null) : (target.status ?? null);
    const style = useMenuPlacement(panel, target.opener, spec.kind === "status" ? "start" : "end");
    const focused = useRef(false);
    // Where Tab sends the focus once the menu has closed: the control after its button.
    const handoff = useRef<HTMLElement | null>(null);
    useEffect(() => {
        const button = target.opener;
        const gameId = target.gameId;
        return () => {
            // A menu that is put up again, as React's strict mode does once, gives its first item the focus again.
            focused.current = false;
            const next = handoff.current;
            handoff.current = null;
            if (next?.isConnected) {
                next.focus();
                if (document.activeElement === next) return;
            }
            returnFocus(button, gameId);
        };
    }, [target.opener, target.gameId]);
    // The pill's menu puts the focus on the current status, or the first one, as it opens. More waits on itself until
    // the lists are read, so its first item is the one that stays first, and never the red one under the lists.
    const settled = spec.kind === "status" || view.kind.name !== "Loading";
    useLayoutEffect(() => {
        const menu = panel.current;
        if (focused.current || !menu) return;
        if (!settled) {
            if (!menu.contains(document.activeElement)) menu.focus({ preventScroll: true });
            return;
        }
        focused.current = true;
        const items = menuItems(menu);
        const checked = items.find((item) => item.getAttribute("aria-checked") === "true");
        const first = spec.kind === "status" && checked ? checked : items[0];
        (first ?? menu).focus({ preventScroll: true });
    });
    const pick = (status: LibraryStatusKey) => {
        commit.flush();
        picker.pickStatus(status);
        onClose();
    };
    const remove = (from: "collection" | "wishlist") => {
        commit.flush();
        if (from === "collection") picker.removeFromCollection();
        else picker.removeFromWishlist();
        onClose();
    };
    const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
        const inForm = event.target instanceof HTMLElement && event.target.closest(".bd-row-menu__create") !== null;
        if (event.key === "Tab" && !inForm) {
            // As the WAI-ARIA menu button pattern has it, the menu sits in the tab order just after its button: Tab
            // closes it and goes on to the next control, and Shift+Tab closes it and goes back to the button. In the new
            // list's name field Tab moves between the field and Create, as in any form.
            event.preventDefault();
            handoff.current = event.shiftKey ? null : nextInTabOrder(target.opener, panel.current);
            onClose();
            return;
        }
        if (event.target instanceof HTMLInputElement) return;
        const items = menuItems(panel.current);
        if (items.length === 0) return;
        const index = items.indexOf(document.activeElement as HTMLElement);
        const focus = (at: number) => items[(at + items.length) % items.length]?.focus();
        if (event.key === "ArrowDown") focus(index + 1);
        else if (event.key === "ArrowUp") focus(index < 0 ? -1 : index - 1);
        else if (event.key === "Home") focus(0);
        else if (event.key === "End") focus(-1);
        else if (event.key.length === 1 && event.key.trim() && !event.ctrlKey && !event.metaKey && !event.altKey) {
            const letter = event.key.toLocaleLowerCase();
            const next = [...items.slice(index + 1), ...items.slice(0, index + 1)].find((item) =>
                item.textContent?.trim().toLocaleLowerCase().startsWith(letter),
            );
            next?.focus();
        } else return;
        event.preventDefault();
    };
    const place = spec.place;
    const onThisList =
        place.kind === "list" && open && view.lists.some((list) => list.id === place.id && list.ticked) ? place : null;
    let body: ReactNode;
    if (view.kind.name === "Failed") {
        body = (
            <>
                <p className="bd-row-menu__note" role="alert">
                    {words.failed}
                </p>
                <button
                    type="button"
                    role="menuitem"
                    tabIndex={-1}
                    data-menu-item=""
                    className="bd-row-menu__item"
                    onClick={() => picker.retry()}
                >
                    <MenuIcon name="retry" />
                    <span className="bd-row-menu__label">{words.retry}</span>
                </button>
            </>
        );
    } else if (spec.kind === "status") {
        body = <StatusItems current={current} onPick={pick} />;
    } else {
        const statusGroup =
            place.kind === "wishlist" ? (
                <Group title={words.moveTo} hint={words.leavesWishlist}>
                    <StatusItems current={null} onPick={pick} />
                </Group>
            ) : place.kind === "list" ? (
                <Group title={words.yourStatus} hint={words.pickOne}>
                    <StatusItems current={standing === "InCollection" ? current : null} onPick={pick} />
                </Group>
            ) : null;
        body = (
            <>
                {onThisList && (
                    <>
                        <button
                            type="button"
                            role="menuitem"
                            tabIndex={-1}
                            data-menu-item=""
                            className="bd-row-menu__item"
                            onClick={() => {
                                picker.toggleList(onThisList.id);
                                onClose();
                            }}
                        >
                            <MenuIcon name="minusCircle" />
                            <span className="bd-row-menu__label">{words.removeFromList(onThisList.name)}</span>
                        </button>
                        <Divider />
                    </>
                )}
                {statusGroup}
                {statusGroup && <Divider />}
                <ListItems picker={picker} view={view} />
                {standing === "InCollection" && (
                    <RemoveItem label={words.removeFromCollection} ready={open} onPress={() => remove("collection")} />
                )}
                {standing === "OnWishlist" && (
                    <RemoveItem label={words.removeFromWishlist} ready={open} onPress={() => remove("wishlist")} />
                )}
            </>
        );
    }
    // Drawn in body, at page coordinates, so the table's rows clip nothing of it.
    return createPortal(
        <div
            ref={panel}
            role="menu"
            aria-label={spec.kind === "status" ? words.status : words.more}
            aria-busy={view.kind.name === "Loading" || undefined}
            tabIndex={-1}
            className={classes("bd-row-menu", spec.kind === "status" ? "bd-row-menu--status" : "bd-row-menu--more")}
            style={style}
            onKeyDown={onKeyDown}
        >
            {body}
        </div>,
        document.body,
    );
}
