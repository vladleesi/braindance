// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { createContext, type ReactNode, useContext, useLayoutEffect } from "react";
import { usePreferences } from "../../bridge/AppContext";
import { ThemeKind } from "../../bridge/preferences";
import { useObservable } from "../../bridge/useObservable";
import { strings } from "../../strings";
import { classes } from "../ui/classes";
import { Icon, type IconName } from "../ui/Icon";
import { Tooltip } from "../ui/Tooltip";
import { useMediaQuery } from "./useMediaQuery";

const DARK_QUERY = "(prefers-color-scheme: dark)";
// The chrome colour of each theme, for the browser's own bars.
const LIGHT_CHROME = "#FFFFFF";
const DARK_CHROME = "#070A10";

const LightContext = createContext(false);

/**
 * Applies the chosen theme to the page: the stored choice from Kotlin, or the system's when it is System. The inline
 * script of index.html applies the same before the first paint, so the page never flashes the other theme.
 */
export function ThemeProvider({ children }: { children: ReactNode }) {
    const preferences = usePreferences();
    const view = useObservable(preferences.theme.state);
    const systemDark = useMediaQuery(DARK_QUERY);
    const light = view.lightOverride ?? !systemDark;
    useLayoutEffect(() => {
        document.documentElement.dataset.theme = light ? "light" : "dark";
        document.querySelector('meta[name="theme-color"]')?.setAttribute("content", light ? LIGHT_CHROME : DARK_CHROME);
    }, [light]);
    return <LightContext.Provider value={light}>{children}</LightContext.Provider>;
}

/** Whether the light theme is showing. */
export function useLightTheme(): boolean {
    return useContext(LightContext);
}

const options: ReadonlyArray<{ kind: ThemeKind; icon: IconName; label: string }> = [
    { kind: ThemeKind.Light, icon: "sun", label: strings.themeLight },
    { kind: ThemeKind.System, icon: "monitor", label: strings.themeSystem },
    { kind: ThemeKind.Dark, icon: "moon", label: strings.themeDark },
];

/** The icon and name of the chosen theme, for the row in the account menu that shows it. */
export function themeChoice(mode: ThemeKind): { icon: IconName; label: string } {
    const found = options.find((option) => option.kind === mode);
    return { icon: found?.icon ?? "monitor", label: found?.label ?? strings.themeSystem };
}

/**
 * The theme picker: three radios that move with the arrow keys and apply at once. [compact] shows icons with
 * tooltips, as in the account menu; otherwise each shows its label, as in the footer.
 */
export function ThemeSwitch({
    name,
    compact = false,
    labelledBy,
}: {
    name: string;
    compact?: boolean;
    labelledBy?: string;
}) {
    const preferences = usePreferences();
    const { mode } = useObservable(preferences.theme.state);
    return (
        <div
            role="radiogroup"
            {...(labelledBy ? { "aria-labelledby": labelledBy } : { "aria-label": strings.theme })}
            className={classes("bd-theme", compact && "bd-theme--compact")}
        >
            {options.map((option) => {
                const kind = option.kind;
                const checked = mode === kind;
                const control = (
                    <ThemeOption
                        key={kind}
                        name={name}
                        kind={kind}
                        icon={option.icon}
                        label={option.label}
                        checked={checked}
                        compact={compact}
                        onChoose={() => preferences.theme.choose(kind)}
                    />
                );
                return compact ? (
                    <Tooltip key={kind} label={option.label}>
                        {control}
                    </Tooltip>
                ) : (
                    <span key={kind} className="bd-theme__slot">
                        {control}
                    </span>
                );
            })}
        </div>
    );
}

function ThemeOption(props: {
    name: string;
    kind: ThemeKind;
    icon: IconName;
    label: string;
    checked: boolean;
    compact: boolean;
    onChoose: () => void;
}) {
    return (
        <label className={classes("bd-theme__option", props.checked && "is-checked")}>
            <input
                className="bd-theme__input"
                type="radio"
                name={props.name}
                value={props.kind}
                checked={props.checked}
                onChange={props.onChoose}
            />
            <Icon name={props.icon} size={props.compact ? 16 : 17} strokeWidth={1.8} />
            <span className={props.compact ? "bd-visually-hidden" : "bd-theme__label"}>{props.label}</span>
        </label>
    );
}
