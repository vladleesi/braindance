// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { libraryStrings } from "../library/libraryStrings";
import { classes } from "../ui/classes";

/**
 * The one control platforms, editions, and a game's lists share when they outgrow their line: "+N more", which opens
 * the rest in place, and "Show less", which closes it. Its name says what it opens, and it keeps the focus.
 */
export function MoreToggle({
    hidden,
    expanded,
    label,
    size = "small",
    onToggle,
}: {
    /** How many items "+N more" brings in. */
    hidden: number;
    expanded: boolean;
    /** What the closed pill does, such as "Show 3 more platforms". */
    label: string;
    size?: "small" | "edition";
    onToggle: () => void;
}) {
    return (
        <button
            type="button"
            className={classes("bd-game-more", size === "edition" && "bd-game-more--edition")}
            aria-expanded={expanded}
            aria-label={expanded ? undefined : label}
            onClick={onToggle}
        >
            {expanded ? libraryStrings.hero.less : libraryStrings.hero.more(hidden)}
        </button>
    );
}
