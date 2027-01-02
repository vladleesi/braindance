// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { GameCard, ImportHolder } from "braindance";
import { GameOption } from "./GameOption";
import { importStrings as words } from "./importStrings";
import { MatchSearch } from "./MatchSearch";

/** Another game for a row of the review: the ones its title was offered with, and the search. */
export function ChangeGame({
    holder,
    name,
    title,
    offered,
    onPick,
    onClose,
}: {
    holder: ImportHolder;
    name: string;
    title: string;
    offered: GameCard[];
    onPick: (game: GameCard) => void;
    onClose: () => void;
}) {
    return (
        <div className="bd-import-row__change">
            {offered.length > 0 && (
                <ul className="bd-import-options">
                    {offered.map((game) => (
                        <li key={game.id}>
                            <GameOption name={name} game={game} onSelect={() => onPick(game)} />
                        </li>
                    ))}
                </ul>
            )}
            <MatchSearch
                holder={holder}
                name={name}
                label={words.match.searchFor(title)}
                onPick={onPick}
                onClose={onClose}
            />
        </div>
    );
}
