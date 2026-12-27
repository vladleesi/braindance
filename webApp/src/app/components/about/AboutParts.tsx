// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ReactNode } from "react";
import { useApp } from "../../bridge/AppContext";
import { Link } from "../../router/Link";
import { usePageTitle } from "../../router/title";
import { BackBar, usePhoneLayout } from "../browse/PageParts";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { aboutStrings as text } from "./aboutStrings";
import { changeCount, type Release } from "./changelog";
import "./about.css";

export type InfoTab = "about" | "changelog" | "roadmap";

export type SlantTone = "yellow" | "outline" | "muted";

/**
 * The frame of the About, Changelog, and Roadmap pages: one section with three tabs, each its own address. Phones get
 * a top bar with Back and the tab's name as the page's heading, then the tabs. Computers show the tabs at the top with
 * [aside], such as the FAQ link, at their end, and the page draws its own heading. [head], such as About's hero, sits
 * close under the tabs. [sections] spaces the rest further apart, as About's numbered sections are. [posterHeading]
 * says the page's hero draws its h1, so the phone's top bar names the page without being a second heading.
 */
export function InfoPage({
    tab,
    title,
    aside,
    phoneAction,
    head,
    sections = false,
    posterHeading = false,
    children,
}: {
    tab: InfoTab;
    /** The browser tab's title, and on phones the top bar's heading. */
    title: string;
    aside?: ReactNode;
    phoneAction?: ReactNode;
    head?: ReactNode;
    sections?: boolean;
    posterHeading?: boolean;
    children: ReactNode;
}) {
    const phone = usePhoneLayout();
    usePageTitle(title);
    return (
        <div className={classes("bd-page bd-info", sections && "bd-info--sections")}>
            {phone && <BackBar title={tabName(tab)} action={phoneAction} heading={!posterHeading} />}
            <div className="bd-info__head">
                <div className="bd-info__top">
                    <InfoTabs current={tab} />
                    {!phone && aside && <div className="bd-info__aside">{aside}</div>}
                </div>
                {head}
            </div>
            {children}
        </div>
    );
}

function tabName(tab: InfoTab): string {
    return { about: text.tabAbout, changelog: text.tabChangelog, roadmap: text.tabRoadmap }[tab];
}

/** The three tabs, as links, since each tab is its own page. The current one is marked for screen readers too. */
export function InfoTabs({ current }: { current: InfoTab }) {
    const { routes } = useApp();
    const tabs: Array<{ tab: InfoTab; to: string }> = [
        { tab: "about", to: routes.about() },
        { tab: "changelog", to: routes.changelog(null) },
        { tab: "roadmap", to: routes.roadmap() },
    ];
    return (
        <nav className="bd-info-tabs" aria-label={text.tabsLabel}>
            {tabs.map(({ tab, to }) => (
                <Link
                    key={tab}
                    to={to}
                    className={classes("bd-info-tabs__tab", tab === current && "is-current")}
                    aria-current={tab === current ? "page" : undefined}
                >
                    {tabName(tab)}
                </Link>
            ))}
        </nav>
    );
}

/**
 * A section's label as the print design sets it: small spaced capitals, a rule to the end of the line, and the four
 * colour squares of the trail and the text. [onInk] uses the hero's colours.
 */
export function Strap({
    children,
    onInk = false,
    as = "span",
}: {
    children: ReactNode;
    onInk?: boolean;
    as?: "span" | "h2";
}) {
    const Label = as;
    return (
        <div className={classes("bd-strap", onInk && "bd-strap--ink")}>
            <Label className="bd-strap__label">{children}</Label>
            <span className="bd-strap__rule" aria-hidden="true" />
            <span className="bd-strap__squares" aria-hidden="true">
                <i className="bd-strap__square bd-strap__square--cyan" />
                <i className="bd-strap__square bd-strap__square--magenta" />
                <i className="bd-strap__square bd-strap__square--yellow" />
                <i className="bd-strap__square bd-strap__square--text" />
            </span>
        </div>
    );
}

/** A section of an info page: its strap, its heading, an optional lead, then its content. */
export function InfoSection({
    id,
    strap,
    title,
    lead,
    children,
}: {
    id?: string;
    strap: string;
    title: string;
    lead?: ReactNode;
    children: ReactNode;
}) {
    const headingId = `${id ?? strap.replace(/\W+/g, "-").toLowerCase()}-title`;
    return (
        <section id={id} className="bd-info-section" aria-labelledby={headingId}>
            <Strap>{strap}</Strap>
            <div className="bd-info-section__head">
                <h2 id={headingId} className="bd-info-section__title">
                    {title}
                </h2>
                {lead && <p className="bd-info-section__lead">{lead}</p>}
            </div>
            {children}
        </section>
    );
}

/**
 * The design's slanted tag at its larger size: yellow for what to notice, such as Latest or In development, or
 * outlined in the current colour for a plain fact, such as a date.
 */
export function SlantTag({
    children,
    tone = "yellow",
    small = false,
}: {
    children: ReactNode;
    tone?: SlantTone;
    small?: boolean;
}) {
    return (
        <span className={classes("bd-info-slant", `bd-info-slant--${tone}`, small && "bd-info-slant--small")}>
            <span className="bd-info-slant__text">{children}</span>
        </span>
    );
}

/**
 * The release strip: one bar per release, oldest first, its height the release's number of changes against the
 * largest one. The release [shown] is yellow and wider. It is one image for screen readers, named by its count.
 */
export function ReleaseStrip({
    releases,
    shown,
    className,
}: {
    releases: readonly Release[];
    shown: Release;
    className?: string;
}) {
    const oldestFirst = [...releases].reverse();
    return (
        <span
            role="img"
            aria-label={text.releaseHistory(releases.length, shown.number)}
            className={classes("bd-release-strip", className)}
        >
            {oldestFirst.map((release, index) => (
                <i
                    key={release.version}
                    className={classes(
                        "bd-release-strip__bar",
                        release === shown && "is-shown",
                        index > oldestFirst.indexOf(shown) && "is-newer",
                    )}
                    style={{ width: `${barWidth(changeCount(release))}px` }}
                />
            ))}
        </span>
    );
}

// A bar's width in pixels, from 1 for a release with one change to 6 for one with 15 or more, as the boards draw the
// strip: a bigger release reads as a heavier line, like a barcode.
function barWidth(changes: number): number {
    if (changes >= 15) return 6;
    if (changes >= 13) return 5;
    if (changes >= 8) return 4;
    if (changes >= 4) return 3;
    return changes >= 2 ? 2 : 1;
}

/** The card at the end of a page that leads to the next one in the section. */
export function NextCard({
    to,
    eyebrow,
    tag,
    title,
    body,
    action,
}: {
    to: string;
    eyebrow: string;
    tag: ReactNode;
    title: string;
    body: string;
    action: string;
}) {
    return (
        <Link to={to} className="bd-info-card bd-info-next">
            <span className="bd-info-next__top">
                <span className="bd-info-eyebrow">{eyebrow}</span>
                {tag}
            </span>
            <span className="bd-info-next__text">
                <span className="bd-info-heading">{title}</span>
                <span className="bd-info-card__body">{body}</span>
            </span>
            <span className="bd-info-next__action">
                {action}
                <Icon name="chevronRight" size={16} strokeWidth={2} />
            </span>
        </Link>
    );
}
