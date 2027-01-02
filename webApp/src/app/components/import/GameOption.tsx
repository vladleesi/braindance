// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { GameCard } from "braindance";
import { classes } from "../ui/classes";
import { GameCover } from "./GameTile";
import { importStrings as words } from "./importStrings";

/**
 * One game offered for a title: a row with its cover, its name and its year. With [checked] it is one of the answers
 * of a radio group. Without it the row is a button, for a pick that closes what it is in: an arrow key moves to the
 * next radio and takes it at once.
 */
export function GameOption({
    name,
    game,
    checked,
    onSelect,
}: {
    name: string;
    game: GameCard;
    checked?: boolean;
    onSelect: () => void;
}) {
    const content = (
        <>
            <span className="bd-import-row__cover">
                <GameCover game={game} sizes="48px" />
            </span>
            <span className="bd-import-option__text">
                <span className="bd-import-row__name">{game.title}</span>
                <span className="bd-import-row__note">{game.labelValue ?? words.yearUnknown}</span>
            </span>
        </>
    );
    if (checked === undefined) {
        return (
            <button type="button" className="bd-import-option bd-import-option--pick" onClick={onSelect}>
                {content}
            </button>
        );
    }
    return (
        <label className={classes("bd-import-option", checked && "is-selected")}>
            {content}
            <input type="radio" name={name} checked={checked} onChange={onSelect} />
        </label>
    );
}
