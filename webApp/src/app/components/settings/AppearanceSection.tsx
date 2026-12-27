// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { usePreferences } from "../../bridge/AppContext";
import { ThemeKind } from "../../bridge/preferences";
import { useObservable } from "../../bridge/useObservable";
import { strings } from "../../strings";
import { classes } from "../ui/classes";

const themeOptions: ReadonlyArray<{ kind: ThemeKind; label: string; look: "light" | "system" | "dark" }> = [
    { kind: ThemeKind.Light, label: strings.themeLight, look: "light" },
    { kind: ThemeKind.System, label: strings.themeSystem, look: "system" },
    { kind: ThemeKind.Dark, label: strings.themeDark, look: "dark" },
];

/**
 * The theme, as three previews that are radios: they move with the arrow keys and apply at once. [label] names the
 * group.
 */
export function ThemeCards({ label }: { label: string }) {
    const preferences = usePreferences();
    const { mode } = useObservable(preferences.theme.state);
    return (
        <div className="bd-theme-cards" role="radiogroup" aria-label={label}>
            {themeOptions.map((option) => {
                const kind = option.kind;
                const checked = mode === kind;
                return (
                    <label key={kind} className={classes("bd-theme-card", checked && "is-checked")}>
                        <input
                            className="bd-theme-card__input"
                            type="radio"
                            name="theme-settings"
                            value={kind}
                            checked={checked}
                            onChange={() => preferences.theme.choose(kind)}
                        />
                        <span
                            className={`bd-theme-card__preview bd-theme-card__preview--${option.look}`}
                            aria-hidden="true"
                        >
                            {option.look === "system" ? (
                                <>
                                    <PreviewHalf look="light" />
                                    <PreviewHalf look="dark" />
                                </>
                            ) : (
                                <PreviewHalf look={option.look} />
                            )}
                        </span>
                        <span className="bd-theme-card__label">
                            <span className="bd-theme-card__dot" aria-hidden="true" />
                            {option.label}
                        </span>
                    </label>
                );
            })}
        </div>
    );
}

/** A miniature page in one theme: a side bar, a title line, a hero, and three tiles. */
function PreviewHalf({ look }: { look: "light" | "dark" }) {
    return (
        <span className={`bd-mini bd-mini--${look}`}>
            <span className="bd-mini__side" />
            <span className="bd-mini__main">
                <span className="bd-mini__line" />
                <span className="bd-mini__hero" />
                <span className="bd-mini__tiles">
                    <span />
                    <span />
                    <span />
                </span>
            </span>
        </span>
    );
}
