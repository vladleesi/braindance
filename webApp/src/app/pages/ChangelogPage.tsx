// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useEffect, useId, useRef, useState } from "react";
import { useApp, usePreferences } from "../bridge/AppContext";
import { InfoPage, ReleaseStrip, SlantTag, Strap } from "../components/about/AboutParts";
import { aboutStrings as text } from "../components/about/aboutStrings";
import {
    changeCount,
    dayLabel,
    isBigRelease,
    monthLabel,
    PLATFORMS,
    type Platform,
    platformsOfRelease,
    type Release,
    type ReleaseSection,
    shortDayLabel,
    textParts,
} from "../components/about/changelog";
import { UpNextCard } from "../components/about/NextCards";
import { latestRelease, releases } from "../components/about/releases";
import { usePhoneLayout } from "../components/browse/PageParts";
import { ButtonLink, IconButton } from "../components/ui/Button";
import { classes } from "../components/ui/classes";
import { Icon } from "../components/ui/Icon";
import { Modal } from "../components/ui/Modal";
import { ExternalLink, TextButton } from "../components/ui/TextLink";
import { Link } from "../router/Link";
import { PageHeading } from "../router/PageHeading";
import type { PageProps } from "../router/pages";
import { strings } from "../strings";

type PlatformFilter = Platform | "All";

// The switcher lists this many releases before "Show N older releases", and a section this many changes before
// "Show N more", as the WebChangelog board does.
const RELEASES_SHOWN = 10;
const CHANGES_SHOWN = 6;

/**
 * Every release (WebChangelog, WebChangelogPatch, WebMChangelog): the switcher, by month with a version search and a
 * platform filter, and the release it opens. /changelog opens the latest release and /changelog/0.39.0 that one. A
 * version this build does not know says so and leads to the latest. Phones pick a release in a sheet.
 */
export default function ChangelogPage({ page }: PageProps) {
    const { links, build } = useApp();
    const preferences = usePreferences();
    const phone = usePhoneLayout();
    const [platform, setPlatform] = useState<PlatformFilter>("All");
    // Opening the page, for any release, is what takes the New tag off What's new until the next version.
    useEffect(() => preferences.changelogSeen.markSeen(build.version), [preferences, build.version]);
    const version = page?.version ?? null;
    const release = version === null ? latestRelease : releases.find((known) => known.version === version);
    const title = release && version !== null ? `Braindance ${release.version}` : text.changelogTitle;
    return (
        <InfoPage
            tab="changelog"
            title={title}
            aside={
                <ExternalLink href={links.releaseNotes} className="bd-text-link">
                    {text.githubReleases}
                </ExternalLink>
            }
        >
            <div className="bd-info-intro">
                {!phone && <PageHeading className="bd-info-intro__title">{text.changelogTitle}</PageHeading>}
                <p className="bd-info-intro__lead">{text.changelogLead(releases.length)}</p>
            </div>
            <div className="bd-changelog">
                {phone ? (
                    <div className="bd-changelog__phone-controls">
                        {release && <ReleasePicker current={release} />}
                        <PlatformChoice platform={platform} onChoose={setPlatform} />
                    </div>
                ) : (
                    <aside className="bd-info-card bd-switcher" aria-label={text.chooseRelease}>
                        <PlatformChoice platform={platform} onChoose={setPlatform} />
                        <ReleaseList current={release ?? null} monthHeading="h2" />
                    </aside>
                )}
                <div className="bd-changelog__release">
                    {release ? (
                        <ReleaseNotes
                            key={release.version}
                            release={release}
                            platform={platform}
                            onShowAll={() => setPlatform("All")}
                        />
                    ) : (
                        <UnknownRelease version={version ?? ""} />
                    )}
                    {release === latestRelease && <UpNextCard />}
                </div>
            </div>
        </InfoPage>
    );
}

function PlatformChoice({
    platform,
    onChoose,
}: {
    platform: PlatformFilter;
    onChoose: (next: PlatformFilter) => void;
}) {
    const name = useId();
    const choices: PlatformFilter[] = ["All", ...PLATFORMS];
    return (
        <fieldset className="bd-platform-choice">
            <legend className="bd-platform-choice__legend">{text.platform}</legend>
            <div className="bd-platform-choice__track">
                {choices.map((choice) => (
                    <label
                        key={choice}
                        className={classes("bd-platform-choice__option", choice === platform && "is-selected")}
                    >
                        <input
                            type="radio"
                            className="bd-visually-hidden"
                            name={name}
                            value={choice}
                            checked={choice === platform}
                            onChange={() => onChoose(choice)}
                        />
                        {choice === "All" ? text.platformAll : choice}
                    </label>
                ))}
            </div>
        </fieldset>
    );
}

/**
 * The switcher's list: a search field, then the releases by month, newest first, with the current one marked. The
 * platform filter narrows the open release's changes, not this list, so the open release always stays in it. The months
 * are one level under the heading before them: the page's title, or the sheet's own.
 */
function ReleaseList({
    current,
    onOpen,
    monthHeading: MonthHeading,
}: {
    current: Release | null;
    onOpen?: () => void;
    monthHeading: "h2" | "h3";
}) {
    const { routes } = useApp();
    const [query, setQuery] = useState("");
    const [showAll, setShowAll] = useState(false);
    const trimmed = query.trim().replace(/^v/i, "");
    const matching = releases.filter((release) => trimmed === "" || release.version.startsWith(trimmed));
    const folded = trimmed === "" && !showAll && matching.length > RELEASES_SHOWN;
    const shown = folded ? matching.slice(0, RELEASES_SHOWN) : matching;
    const months = groupByMonth(shown);
    return (
        <div className="bd-switcher__list">
            <label className="bd-switcher__search">
                <Icon name="search" size={18} />
                <input
                    type="search"
                    className="bd-switcher__input"
                    aria-label={text.findVersion}
                    placeholder={text.findVersion}
                    value={query}
                    maxLength={16}
                    onChange={(event) => setQuery(event.target.value)}
                />
            </label>
            {matching.length === 0 ? (
                <p className="bd-switcher__empty" role="status">
                    {text.noVersionFound(query.trim())}
                </p>
            ) : (
                months.map(({ month, items }) => (
                    <div key={month} className="bd-switcher__month">
                        <MonthHeading className="bd-switcher__month-title">{month}</MonthHeading>
                        <ul className="bd-switcher__releases">
                            {items.map((release) => (
                                <li key={release.version}>
                                    <Link
                                        to={routes.changelog(release.version)}
                                        className={classes("bd-switcher__release", release === current && "is-current")}
                                        aria-current={release === current ? "page" : undefined}
                                        onClick={onOpen}
                                    >
                                        <span className="bd-switcher__version">{release.version}</span>
                                        {isBigRelease(release) && (
                                            <i className="bd-big-mark" role="img" aria-label={text.bigRelease} />
                                        )}
                                        <span className="bd-switcher__day">{shortDayLabel(release.isoDate)}</span>
                                        {release === current && <Icon name="check" size={16} strokeWidth={2} />}
                                    </Link>
                                </li>
                            ))}
                        </ul>
                    </div>
                ))
            )}
            {folded && (
                <button
                    type="button"
                    className="bd-button bd-button--outline bd-button--block"
                    onClick={() => setShowAll(true)}
                >
                    <span className="bd-button__label">{text.showOlder(matching.length - RELEASES_SHOWN)}</span>
                </button>
            )}
            <span className="bd-switcher__legend">
                <i className="bd-big-mark" aria-hidden="true" />
                {text.bigRelease}
            </span>
        </div>
    );
}

function groupByMonth(list: readonly Release[]): Array<{ month: string; items: Release[] }> {
    const months: Array<{ month: string; items: Release[] }> = [];
    for (const release of list) {
        const month = monthLabel(release.isoDate);
        const last = months.at(-1);
        if (last?.month === month) last.items.push(release);
        else months.push({ month, items: [release] });
    }
    return months;
}

/** The phone's release button, which opens the switcher in a sheet (WebMChangelogSheet). */
function ReleasePicker({ current }: { current: Release }) {
    const [open, setOpen] = useState(false);
    const button = useRef<HTMLButtonElement>(null);
    const titleId = useId();
    return (
        <>
            <button
                ref={button}
                type="button"
                className="bd-release-picker"
                aria-haspopup="dialog"
                aria-expanded={open}
                onClick={() => setOpen(true)}
            >
                <span className="bd-release-picker__text">
                    <span className="bd-release-picker__label">{text.release}</span>
                    <span className="bd-release-picker__value">
                        {current.version} <span className="bd-release-picker__day">· {dayLabel(current.isoDate)}</span>
                    </span>
                </span>
                {current === latestRelease && <SlantTag small>{text.latest}</SlantTag>}
                <Icon className="bd-release-picker__chevron" name="chevronDown" size={18} strokeWidth={2} />
            </button>
            {open && (
                <Modal
                    labelledBy={titleId}
                    onClose={() => setOpen(false)}
                    returnFocus={button.current}
                    sheet
                    className="bd-release-sheet"
                >
                    <div className="bd-release-sheet__head">
                        <h2 id={titleId} className="bd-info-heading">
                            {text.releases}
                        </h2>
                        <IconButton icon="close" tone="filled" label={strings.close} onClick={() => setOpen(false)} />
                    </div>
                    <ReleaseList current={current} onOpen={() => setOpen(false)} monthHeading="h3" />
                </Modal>
            )}
        </>
    );
}

function ReleaseNotes({
    release,
    platform,
    onShowAll,
}: {
    release: Release;
    platform: PlatformFilter;
    onShowAll: () => void;
}) {
    const sections =
        platform === "All"
            ? release.sections
            : release.sections.filter((section) => section.platforms.includes(platform));
    return (
        <div className="bd-release-notes">
            <section className="bd-info-hero bd-release-hero" aria-labelledby="release-title">
                <Strap onInk>{text.releaseNumber(release.number)}</Strap>
                <div className="bd-release-hero__body">
                    <div className="bd-release-hero__main">
                        <div className="bd-info-tags">
                            {release === latestRelease && <SlantTag>{text.latest}</SlantTag>}
                            <SlantTag tone="outline">{dayLabel(release.isoDate)}</SlantTag>
                        </div>
                        {release.title ? (
                            <>
                                <span className="bd-release-hero__version">{release.version}</span>
                                <h2 id="release-title" className="bd-info-section__title">
                                    {release.title}
                                </h2>
                            </>
                        ) : (
                            // A release without a title is named by its version alone, as WebChangelogPatch draws it.
                            <h2 id="release-title" className="bd-release-hero__version">
                                {release.version}
                            </h2>
                        )}
                        {release.lead && <p className="bd-release-hero__lead">{release.lead}</p>}
                    </div>
                    <div className="bd-release-hero__history">
                        <ReleaseStrip releases={releases} shown={release} />
                        <span className="bd-release-hero__caption">{text.oneBarPerRelease(changeCount(release))}</span>
                        <span className="bd-info-tags">
                            {platformsOfRelease(release).map((name) => (
                                <SlantTag key={name} tone="muted" small>
                                    {name}
                                </SlantTag>
                            ))}
                        </span>
                    </div>
                </div>
            </section>
            {release.highlights.length > 0 && platform === "All" && (
                <section className="bd-release-part" aria-labelledby="highlights-title">
                    <h2 id="highlights-title" className="bd-info-heading">
                        {text.highlights}
                    </h2>
                    <ol className="bd-info-grid bd-info-grid--three">
                        {release.highlights.map((highlight, index) => (
                            <li key={highlight.title} className="bd-info-card bd-release-highlight">
                                <span className="bd-info-numeral bd-info-numeral--small" aria-hidden="true">
                                    {String(index + 1).padStart(2, "0")}
                                </span>
                                <span className="bd-release-highlight__text">
                                    <h3 className="bd-release-highlight__title">{highlight.title}</h3>
                                    <p className="bd-info-card__body">{highlight.body}</p>
                                </span>
                            </li>
                        ))}
                    </ol>
                </section>
            )}
            {platform !== "All" && sections.length === 0 ? (
                <section className="bd-info-card bd-release-empty" aria-labelledby="release-empty-title">
                    <span className="bd-release-empty__mark" aria-hidden="true">
                        <Icon name="square" size={20} />
                    </span>
                    <span className="bd-release-empty__text">
                        <h2 id="release-empty-title" className="bd-info-heading">
                            {text.nothingChangedOn(platform, release.version)}
                        </h2>
                        <p className="bd-info-card__body">
                            {text.releaseWasFor(platformsOfRelease(release), changeCount(release))}
                        </p>
                    </span>
                    <button type="button" className="bd-button bd-button--secondary" onClick={onShowAll}>
                        <span className="bd-button__label">{text.showAllPlatforms}</span>
                    </button>
                </section>
            ) : (
                sections.map((section) => <ChangeSection key={section.heading} section={section} />)
            )}
            <ReleaseSteps release={release} />
        </div>
    );
}

/** The cards to the next older and newer release, which the latest and the first release have one of. */
function ReleaseSteps({ release }: { release: Release }) {
    const { routes } = useApp();
    const index = releases.indexOf(release);
    const older = releases[index + 1];
    const newer = index > 0 ? releases[index - 1] : undefined;
    return (
        <nav className="bd-release-steps" aria-label={text.releases}>
            {older && (
                <Link to={routes.changelog(older.version)} className="bd-release-step">
                    <Icon name="chevronLeft" size={18} strokeWidth={2} />
                    <span className="bd-release-step__text">
                        <span className="bd-release-step__label">{text.older}</span>
                        <span className="bd-release-step__version">
                            {older.version} <span className="bd-release-step__day">· {dayLabel(older.isoDate)}</span>
                        </span>
                    </span>
                </Link>
            )}
            {newer && (
                <Link to={routes.changelog(newer.version)} className="bd-release-step bd-release-step--newer">
                    <span className="bd-release-step__text">
                        <span className="bd-release-step__label">{text.newer}</span>
                        <span className="bd-release-step__version">
                            {newer.version} <span className="bd-release-step__day">· {dayLabel(newer.isoDate)}</span>
                        </span>
                    </span>
                    <Icon name="chevronRight" size={18} strokeWidth={2} />
                </Link>
            )}
        </nav>
    );
}

function ChangeSection({ section }: { section: ReleaseSection }) {
    const [expanded, setExpanded] = useState(false);
    const headingId = useId();
    const folded = !expanded && section.changes.length > CHANGES_SHOWN + 1;
    const changes = folded ? section.changes.slice(0, CHANGES_SHOWN) : section.changes;
    return (
        <section className="bd-release-part" aria-labelledby={headingId}>
            <div className="bd-release-part__head">
                <h2 id={headingId} className="bd-info-heading">
                    {section.heading}
                </h2>
                <span className="bd-release-part__count">{text.changes(section.changes.length)}</span>
            </div>
            <ul className="bd-changes">
                {changes.map((change) => (
                    <li key={change} className="bd-changes__item">
                        <span className="bd-changes__mark" aria-hidden="true" />
                        <span className="bd-changes__text">
                            {textParts(change).map((part, index) =>
                                part.code ? (
                                    // biome-ignore lint/suspicious/noArrayIndexKey: the parts of one change never move.
                                    <code key={index}>{part.text}</code>
                                ) : (
                                    part.text
                                ),
                            )}
                        </span>
                    </li>
                ))}
            </ul>
            {folded && (
                <TextButton className="bd-text-link--down bd-release-part__more" onClick={() => setExpanded(true)}>
                    {text.showMore(section.changes.length - CHANGES_SHOWN)}
                    <Icon name="chevronDown" size={16} strokeWidth={2} />
                </TextButton>
            )}
        </section>
    );
}

function UnknownRelease({ version }: { version: string }) {
    const { routes } = useApp();
    return (
        <section className="bd-info-card bd-unknown-release" aria-labelledby="unknown-release-title">
            <h2 id="unknown-release-title" className="bd-unknown-release__title">
                {text.releaseNotFoundTitle}
            </h2>
            <p className="bd-info-card__body">{text.releaseNotFoundBody(version)}</p>
            <ButtonLink to={routes.changelog(null)} variant="secondary">
                {text.seeLatestRelease}
            </ButtonLink>
        </section>
    );
}
