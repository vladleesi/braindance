// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type ReactNode, useRef } from "react";
import { useApp } from "../../bridge/AppContext";
import { Link } from "../../router/Link";
import { PageHeading } from "../../router/PageHeading";
import { strings } from "../../strings";
import { BackBar, usePhoneLayout } from "../browse/PageParts";
import { classes } from "../ui/classes";
import { Icon, type IconName } from "../ui/Icon";
import { RunningHead } from "../ui/RunningHead";
import { useStickyRail } from "../ui/useStickyRail";
import "./settings.css";
import { settingsStrings } from "./settingsStrings";

/** The parts of Settings that have a page of their own. */
export type SettingsPartName = "Profile" | "Security" | "Appearance";

const parts: ReadonlyArray<{ name: SettingsPartName; icon: IconName; label: string }> = [
    { name: "Profile", icon: "user", label: settingsStrings.publicProfile },
    { name: "Security", icon: "shield", label: settingsStrings.security },
    { name: "Appearance", icon: "sun", label: settingsStrings.appearance },
];

/**
 * The frame of every part of Settings (WebSettings and WebMSettingsProfile): on a computer the running head over the
 * page's h1 and the list of parts at the left and the part at the right, on a phone Back, the part's name as the h1,
 * the way back to Settings, and the part below. Signed out, only Appearance is a part.
 */
export function SettingsLayout({
    part,
    signedIn,
    title,
    intro,
    action,
    lead,
    close = false,
    children,
}: {
    part: SettingsPartName;
    signedIn: boolean;
    title: string;
    intro?: string;
    /** At the end of the part's heading, such as the phone's link to the profile. */
    action?: ReactNode;
    /** Above the part's heading, such as a guest's invitation to sign in. */
    lead?: ReactNode;
    /** The part is its heading and one body, as Appearance's theme cards are, so they sit close together. */
    close?: boolean;
    children: ReactNode;
}) {
    const phone = usePhoneLayout();
    const { routes } = useApp();
    const aside = useRef<HTMLDivElement>(null);
    // The links stay in view beside the part only while all of them fit the window, so Tab never lands on one that is
    // off screen (small windows, large text). A taller column goes with the page.
    useStickyRail(aside, !phone, true);
    const head = (
        <header className="bd-settings__head">
            <div className="bd-settings__head-text">
                <h2 className="bd-settings__title">{title}</h2>
                {intro && <p className="bd-settings__intro">{intro}</p>}
            </div>
            {action}
        </header>
    );
    if (phone) {
        return (
            <div
                className={classes(
                    "bd-page bd-settings bd-settings--phone",
                    part === "Profile" && "bd-settings--tight",
                )}
            >
                <BackBar title={title} action={action} />
                <RunningHead trail={[{ label: strings.pages.Settings, to: routes.settings() }, { label: title }]} />
                {lead}
                {intro && <p className="bd-settings__intro">{intro}</p>}
                {children}
            </div>
        );
    }
    return (
        <div className="bd-page bd-settings">
            <RunningHead kicker={settingsStrings.kicker} />
            <div ref={aside} className="bd-settings__aside">
                <PageHeading className="bd-title">{strings.pages.Settings}</PageHeading>
                <SettingsNav current={part} signedIn={signedIn} />
            </div>
            <div className="bd-settings__content">
                {lead}
                {close ? (
                    <section className="bd-settings__section">
                        {head}
                        {children}
                    </section>
                ) : (
                    <>
                        {head}
                        {children}
                    </>
                )}
            </div>
        </div>
    );
}

/** The parts a computer lists beside the page. The current one is the page. A guest has only Appearance. */
function SettingsNav({ current, signedIn }: { current: SettingsPartName; signedIn: boolean }) {
    const { routes } = useApp();
    const shown = signedIn ? parts : parts.filter((part) => part.name === "Appearance");
    return (
        <nav className="bd-settings__nav" aria-label={settingsStrings.sections}>
            {shown.map((part) => {
                const isCurrent = part.name === current;
                return (
                    <Link
                        key={part.name}
                        to={routes.settingsPart(part.name)}
                        className={classes("bd-settings__nav-link", isCurrent && "is-current")}
                        aria-current={isCurrent ? "page" : undefined}
                    >
                        <Icon name={part.icon} size={18} strokeWidth={1.7} />
                        {part.label}
                    </Link>
                );
            })}
        </nav>
    );
}
