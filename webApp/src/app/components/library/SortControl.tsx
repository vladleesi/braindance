// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { LibrarySortKey } from "braindance";
import { type KeyboardEvent, type RefObject, useCallback, useId, useLayoutEffect, useRef, useState } from "react";
import { usePhoneLayout } from "../browse/PageParts";
import { IconButton } from "../ui/Button";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { Modal } from "../ui/Modal";
import { useDismiss } from "../ui/useDismiss";
import { libraryStrings } from "./libraryStrings";

const words = libraryStrings;

type Sort = { key: LibrarySortKey; label: string };

/**
 * The design's sort: a pill with "Sort", the choice, and a chevron. A computer opens a list of the sorts under it,
 * lined up on its right. A phone opens a sheet, "Sort by", with the sorts as its choices. Either closes on a choice.
 */
export function SortControl({
    sorts,
    current,
    onSort,
}: {
    sorts: Sort[];
    current: LibrarySortKey;
    onSort: (key: LibrarySortKey) => void;
}) {
    const phone = usePhoneLayout();
    const [open, setOpen] = useState(false);
    const button = useRef<HTMLButtonElement>(null);
    const listId = useId();
    const chosen = sorts.find((sort) => sort.key.name === current.name);
    const close = useCallback(() => setOpen(false), []);
    const choose = (sort: Sort) => {
        setOpen(false);
        button.current?.focus({ preventScroll: true });
        if (sort.key.name !== current.name) onSort(sort.key);
    };
    return (
        <div className="bd-lib-sort">
            <button
                ref={button}
                type="button"
                className="bd-lib-sort__button"
                aria-haspopup={phone ? "dialog" : "listbox"}
                aria-expanded={open}
                aria-controls={open && !phone ? listId : undefined}
                onClick={() => setOpen((was) => !was)}
                onKeyDown={(event) => {
                    if (phone || (event.key !== "ArrowDown" && event.key !== "ArrowUp")) return;
                    event.preventDefault();
                    setOpen(true);
                }}
            >
                <span className="bd-lib-sort__label">{words.sortLabel}</span>
                <span className="bd-lib-sort__value">{chosen?.label}</span>
                <Icon className="bd-lib-sort__chevron" name="chevronDown" size={16} strokeWidth={2} />
            </button>
            {open &&
                (phone ? (
                    <SortSheet
                        sorts={sorts}
                        current={current}
                        button={button}
                        onChoose={choose}
                        onSort={(sort) => onSort(sort.key)}
                        onClose={close}
                    />
                ) : (
                    <SortList
                        id={listId}
                        sorts={sorts}
                        current={current}
                        button={button}
                        onChoose={choose}
                        onClose={close}
                    />
                ))}
        </div>
    );
}

function optionsOf(panel: HTMLElement | null) {
    return [...(panel?.querySelectorAll<HTMLElement>('[role="option"]') ?? [])];
}

/** The computer's list of sorts, 272px wide, under the pill and lined up on its right. */
function SortList({
    id,
    sorts,
    current,
    button,
    onChoose,
    onClose,
}: {
    id: string;
    sorts: Sort[];
    current: LibrarySortKey;
    button: RefObject<HTMLButtonElement | null>;
    onChoose: (sort: Sort) => void;
    onClose: () => void;
}) {
    const panel = useRef<HTMLDivElement>(null);
    useDismiss(true, onClose, button, panel);
    const options = () => optionsOf(panel.current);
    useLayoutEffect(() => {
        const all = optionsOf(panel.current);
        (all.find((option) => option.getAttribute("aria-selected") === "true") ?? all[0])?.focus({
            preventScroll: true,
        });
    }, []);
    const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
        const all = options();
        const at = all.indexOf(document.activeElement as HTMLElement);
        const go = (index: number) => {
            event.preventDefault();
            all[(index + all.length) % all.length]?.focus();
        };
        if (event.key === "ArrowDown") go(at + 1);
        else if (event.key === "ArrowUp") go(at - 1);
        else if (event.key === "Home") go(0);
        else if (event.key === "End") go(all.length - 1);
        else if (event.key === "Tab") onClose();
    };
    return (
        <div
            ref={panel}
            id={id}
            role="listbox"
            aria-label={words.sortBy}
            className="bd-lib-sort__list"
            onKeyDown={onKeyDown}
            tabIndex={-1}
        >
            {sorts.map((sort) => {
                const selected = sort.key.name === current.name;
                return (
                    <div
                        key={sort.key.name}
                        role="option"
                        aria-selected={selected}
                        tabIndex={-1}
                        className={classes("bd-lib-sort__option", selected && "is-selected")}
                        onClick={() => onChoose(sort)}
                        onKeyDown={(event) => {
                            if (event.key !== "Enter" && event.key !== " ") return;
                            event.preventDefault();
                            onChoose(sort);
                        }}
                    >
                        <span className="bd-lib-sort__option-name">{sort.label}</span>
                        {selected && <Icon name="check" size={16} strokeWidth={2.2} />}
                    </div>
                );
            })}
        </div>
    );
}

/** The phone's sheet: "Sort by" and Close, then the sorts as radios, each on a line of its own. */
function SortSheet({
    sorts,
    current,
    button,
    onChoose,
    onSort,
    onClose,
}: {
    sorts: Sort[];
    current: LibrarySortKey;
    button: RefObject<HTMLButtonElement | null>;
    onChoose: (sort: Sort) => void;
    /** Sorts without closing, for an arrow key's move. */
    onSort: (sort: Sort) => void;
    onClose: () => void;
}) {
    const titleId = useId();
    const name = useId();
    const chosen = useRef<HTMLInputElement>(null);
    // An arrow key moves the radios' choice, which sorts at once and leaves the sheet open: only a press, Enter, or
    // Space is a decision that closes it.
    const arrowing = useRef(false);
    return (
        <Modal
            labelledBy={titleId}
            onClose={onClose}
            initialFocus={chosen}
            returnFocus={button.current}
            sheet
            className="bd-sort-sheet"
        >
            <div className="bd-sort-sheet__head">
                <h2 id={titleId} className="bd-sort-sheet__title">
                    {words.sortBy}
                </h2>
                <IconButton icon="close" label={words.form.close} tone="filled" onClick={onClose} />
            </div>
            <fieldset
                className="bd-sort-sheet__choices"
                onKeyDown={(event) => {
                    if (event.key.startsWith("Arrow")) arrowing.current = true;
                    else if (event.key === "Enter") {
                        const sort = sorts.find((each) => each.key.name === current.name);
                        if (sort) onChoose(sort);
                    }
                }}
                onKeyUp={() => {
                    arrowing.current = false;
                }}
            >
                <legend className="bd-visually-hidden">{words.sortBy}</legend>
                {sorts.map((sort) => {
                    const selected = sort.key.name === current.name;
                    return (
                        <label
                            key={sort.key.name}
                            className={classes("bd-sort-sheet__option", selected && "is-selected")}
                        >
                            <input
                                ref={selected ? chosen : undefined}
                                type="radio"
                                name={name}
                                className="bd-visually-hidden"
                                checked={selected}
                                // A press on the sort already chosen closes the sheet too, as a choice.
                                onChange={() => (arrowing.current ? onSort(sort) : onChoose(sort))}
                                onClick={() => selected && !arrowing.current && onChoose(sort)}
                            />
                            <span className="bd-sort-sheet__name">{sort.label}</span>
                            {selected && <Icon name="check" size={20} strokeWidth={2.2} />}
                        </label>
                    );
                })}
            </fieldset>
        </Modal>
    );
}
