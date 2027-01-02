// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { GameCard, ImportHolder } from "braindance";
import { useEffect, useRef } from "react";
import { useObservable } from "../../bridge/useObservable";
import { Button } from "../ui/Button";
import { Icon } from "../ui/Icon";
import { GameOption } from "./GameOption";
import { importStrings as words } from "./importStrings";

/** The search that opens under a title or a game: what it finds are games to pick. */
export function MatchSearch({
    holder,
    name,
    label,
    onPick,
    onClose,
}: {
    holder: ImportHolder;
    /** Sets the field apart from the other searches of the page. */
    name: string;
    label: string;
    onPick: (game: GameCard) => void;
    /** Where the search can be given up, the way to do that stands beside its field. */
    onClose?: () => void;
}) {
    const search = useObservable(holder.search.state);
    const field = useRef<HTMLInputElement>(null);
    const answer = useRef<HTMLDivElement>(null);
    const phase = search.phase.name;

    useEffect(() => {
        field.current?.focus();
    }, []);
    // The answer comes under the field, where the bar may cover it. Of a list of games the first is enough: all of
    // them, taller than the window, would push the field out of it while the player types.
    useEffect(() => {
        const shown =
            phase === "Results"
                ? answer.current?.querySelector(".bd-import-option")
                : phase === "Failed" || phase === "Empty"
                  ? answer.current
                  : null;
        shown?.scrollIntoView?.({ block: "nearest" });
    }, [phase]);

    return (
        <div className="bd-import-match__search">
            <form
                className="bd-field bd-import-match__field"
                onSubmit={(event) => {
                    event.preventDefault();
                    holder.search.submit();
                }}
            >
                <label className="bd-visually-hidden" htmlFor={`${name}-search`}>
                    {label}
                </label>
                <div className="bd-import-search">
                    <Icon name="search" size={18} strokeWidth={1.8} />
                    <input
                        ref={field}
                        id={`${name}-search`}
                        className="bd-field__input"
                        type="search"
                        placeholder={words.searchLabel}
                        autoComplete="off"
                        maxLength={holder.search.maxLength}
                        enterKeyHint="search"
                        value={search.text}
                        onChange={(event) => holder.search.setText(event.target.value)}
                    />
                </div>
                {onClose && (
                    <Button variant="text" onClick={onClose}>
                        {words.review.cancel}
                    </Button>
                )}
            </form>
            <div ref={answer}>
                {phase === "Loading" && <p role="status">{words.searching}</p>}
                {phase === "Empty" && <p role="status">{words.noGame(search.query ?? "")}</p>}
                {phase === "Failed" && (
                    <div className="bd-import-missing" role="alert">
                        <p>{navigator.onLine ? words.searchFailed : words.offline}</p>
                        <Button onClick={() => holder.search.retry()}>{words.tryAgain}</Button>
                    </div>
                )}
                {phase === "Results" && (
                    <ul className="bd-import-options" aria-label={label}>
                        {search.games.map((game) => (
                            <li key={game.id}>
                                <GameOption name={name} game={game} onSelect={() => onPick(game)} />
                            </li>
                        ))}
                    </ul>
                )}
            </div>
        </div>
    );
}
