// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { VersionChip } from "braindance";
import { useId, useState } from "react";
import { usePhoneLayout } from "../browse/PageParts";
import { libraryStrings } from "../library/libraryStrings";
import { classes } from "../ui/classes";
import { gameStrings } from "./detailStrings";
import { MoreToggle } from "./MoreToggle";

/**
 * What follows an edition's name: the kind of an update or add-on ("Update", "DLC"), which the base game and plain
 * editions need none of, and the year when another edition has the same name, so the two tell apart.
 */
function detailWords(chip: VersionChip): string | null {
    const kind = chip.kind.name;
    const words = [kind === "GAME" || kind === "EDITION" ? null : gameStrings.kinds[kind], chip.year];
    return words.filter((word) => word != null).join(" ") || null;
}

/**
 * A game's editions and updates as pills in the hero, one radio group. The chosen one is a ring and cannot be pressed
 * again. Choosing another shows it in place: Kotlin loads it while the page stays, and the address changes without a
 * new history entry. The arrow keys move between the radios, as for any radios.
 *
 * A long row folds as the apps fold it, by Kotlin's rule: two pills on a phone and four on a wider window, the chosen
 * one always among them, and "+N more" for the rest, which opens them in place. Open, the row wraps and "Show less" is
 * last, and the pills it opened fade in. A row that would hide only one pill folds nothing.
 */
export function HeroEditions({
    versions,
    fold,
    onSelect,
}: {
    versions: VersionChip[];
    /** Kotlin's folded row for a phone or a wider window. */
    fold: (phone: boolean) => VersionChip[];
    onSelect: (chip: VersionChip) => void;
}) {
    const name = useId();
    const phone = usePhoneLayout();
    const [open, setOpen] = useState(false);
    const folded = fold(phone);
    const hidden = versions.length - folded.length;
    const shown = open || hidden === 0 ? versions : folded;
    const foldedIds = new Set(folded.map((chip) => chip.id));
    return (
        <div role="radiogroup" aria-label={gameStrings.versions} className="bd-game-editions">
            {shown.map((chip) => {
                const label = chip.label ?? gameStrings.baseGame;
                const detail = detailWords(chip);
                return (
                    <label
                        key={chip.id}
                        className={classes(
                            "bd-game-edition",
                            chip.selected && "is-selected",
                            hidden > 0 && !foldedIds.has(chip.id) && "bd-game-edition--revealed",
                        )}
                        title={detail ? `${label}, ${detail}` : label}
                    >
                        <input
                            type="radio"
                            className="bd-visually-hidden"
                            name={name}
                            value={chip.id}
                            checked={chip.selected}
                            onChange={() => onSelect(chip)}
                        />
                        <span className="bd-game-edition__name">{label}</span>
                        {detail && <span className="bd-game-edition__detail">{detail}</span>}
                    </label>
                );
            })}
            {hidden > 0 && (
                <MoreToggle
                    hidden={hidden}
                    expanded={open}
                    label={libraryStrings.hero.moreEditions(hidden)}
                    size="edition"
                    onToggle={() => setOpen(!open)}
                />
            )}
        </div>
    );
}
