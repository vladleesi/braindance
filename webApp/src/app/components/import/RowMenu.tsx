// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useCallback, useEffect, useId, useRef, useState } from "react";
import { usePhoneLayout } from "../browse/PageParts";
import { IconButton } from "../ui/Button";
import { Icon, type IconName } from "../ui/Icon";
import { Modal } from "../ui/Modal";
import { useDismiss } from "../ui/useDismiss";
import { importStatuses, importStrings as words } from "./importStrings";

/**
 * The menu of one game of the review: its status or leaving it out, and for a game left out, putting it back. A game of
 * a list can be changed for another one, and one that is in the library already offers only that. On a computer it is a
 * disclosure: Tab moves through it, and Escape or a press outside closes it. A phone shows it as a sheet.
 */
export function RowMenu({
    game,
    leftOut,
    onStatus,
    onPutBack,
    onChangeGame,
}: {
    game: string;
    leftOut: boolean;
    /** The game's new status, or null to leave it out. Nothing for a game nothing can be said about. */
    onStatus: ((status: string | null) => void) | null;
    onPutBack: () => void;
    /** Nothing for a picked game, which the player chose by its cover. */
    onChangeGame: (() => void) | null;
}) {
    const [open, setOpen] = useState(false);
    const [statuses, setStatuses] = useState(false);
    const button = useRef<HTMLButtonElement>(null);
    const panel = useRef<HTMLDivElement>(null);
    const close = useCallback(() => setOpen(false), []);
    const phone = usePhoneLayout();
    const titleId = useId();
    useDismiss(open && !phone, close, button, panel);

    // What the menu shows changes under the focus, so its first choice takes it.
    // biome-ignore lint/correctness/useExhaustiveDependencies: [statuses] is no input of the effect, but its rows are.
    useEffect(() => {
        if (open) panel.current?.querySelector("button")?.focus();
    }, [open, statuses]);

    const item = (icon: IconName, label: string, press: () => void) => (
        <button key={label} type="button" onClick={press}>
            <Icon name={icon} size={16} strokeWidth={1.8} />
            {label}
        </button>
    );
    const done = (change: () => void) => () => {
        setOpen(false);
        button.current?.focus();
        change();
    };
    const another = onChangeGame && item("search", words.review.changeGame, done(onChangeGame));
    const choices = leftOut ? (
        <>
            {item("retry", words.putBack, done(onPutBack))}
            {another}
        </>
    ) : !onStatus ? (
        another
    ) : statuses ? (
        <>
            {importStatuses.map((option) =>
                item(
                    option.icon,
                    option.name,
                    done(() => onStatus?.(option.value)),
                ),
            )}
            {item(
                "close",
                words.dontImport,
                done(() => onStatus?.(null)),
            )}
        </>
    ) : (
        <>
            {another}
            {item("edit", words.changeStatus, () => setStatuses(true))}
            {item(
                "close",
                words.leaveOut,
                done(() => onStatus?.(null)),
            )}
        </>
    );
    return (
        <div className="bd-import-menu">
            <IconButton
                ref={button}
                icon="more"
                iconStrokeWidth={2.4}
                label={words.rowMenu(game)}
                aria-expanded={open}
                onClick={() => {
                    setStatuses(false);
                    setOpen(!open);
                }}
            />
            {open &&
                (phone ? (
                    <Modal
                        labelledBy={titleId}
                        onClose={close}
                        returnFocus={button.current}
                        sheet
                        className="bd-import-sheet"
                    >
                        <h2 id={titleId}>{game}</h2>
                        <div ref={panel} className="bd-import-sheet__choices">
                            {choices}
                        </div>
                    </Modal>
                ) : (
                    <div ref={panel} className="bd-import-menu__panel">
                        {choices}
                    </div>
                ))}
        </div>
    );
}
