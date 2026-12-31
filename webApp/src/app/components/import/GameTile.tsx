// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { GameCard } from "braindance";
import { CoverPicture } from "../ui/CoverCard";
import { classes } from "../ui/classes";
import { FallbackPlate } from "../ui/FallbackPlate";
import { Icon } from "../ui/Icon";

/** The cover of a game, or the plate when it has none. */
export function GameCover({ game, sizes }: { game: GameCard; sizes: string }) {
    return game.image ? (
        <CoverPicture image={game.image} alt="" sizes={sizes} plateSeed={game.path} loading="lazy" />
    ) : (
        <FallbackPlate seed={game.path} />
    );
}

/** A game to pick: its cover and a checkbox under it. One that is in the collection cannot be picked. */
export function GameTile({
    game,
    picked,
    owned,
    note,
    onToggle,
}: {
    game: GameCard;
    picked: boolean;
    owned: boolean;
    /** What the tile says of the game under its name. */
    note: string;
    onToggle: (id: number) => void;
}) {
    return (
        <li>
            <label className={classes("bd-import-tile", picked && "is-picked", owned && "is-owned")}>
                <span className="bd-import-tile__cover">
                    <GameCover game={game} sizes="(width < 37.5em) 30vw, 170px" />
                </span>
                <input
                    type="checkbox"
                    className="bd-visually-hidden"
                    checked={picked}
                    disabled={owned}
                    onChange={() => onToggle(game.id)}
                />
                <span className="bd-import-tile__box" aria-hidden="true">
                    {(picked || owned) && <Icon name="check" size={14} strokeWidth={2.6} />}
                </span>
                <span className="bd-import-tile__text">
                    <span className="bd-import-tile__name">{game.title}</span>
                    <span className="bd-import-tile__note">{note}</span>
                </span>
            </label>
        </li>
    );
}
