// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useApp } from "../bridge/AppContext";
import { InfoPage, SlantTag, type SlantTone, Strap } from "../components/about/AboutParts";
import { aboutStrings as text } from "../components/about/aboutStrings";
import { LatestReleaseCard } from "../components/about/NextCards";
import { releases } from "../components/about/releases";
import { isDone, type Milestone, type MilestoneStatus, milestones, RELEASE_TARGET } from "../components/about/roadmap";
import { usePhoneLayout } from "../components/browse/PageParts";
import { ExternalButtonLink } from "../components/ui/Button";
import { classes } from "../components/ui/classes";
import { Icon } from "../components/ui/Icon";
import { ExternalLink } from "../components/ui/TextLink";
import { Link } from "../router/Link";
import { PageHeading } from "../router/PageHeading";
import type { PageProps } from "../router/pages";

// Work in progress wears the yellow tag, testing the outlined one, and planned work the quiet one, as WebRoadmap does.
const statusTone: Record<MilestoneStatus, SlantTone> = { progress: "yellow", testing: "outline", planned: "muted" };

const releasedVersions: ReadonlySet<string> = new Set(releases.map((release) => release.version));

/**
 * What is done and what comes next (WebRoadmap, WebMRoadmap): the road to 1.0, each milestone as a checklist whose
 * done items link to the release that shipped them, the platforms, and a way to suggest a feature.
 */
export default function RoadmapPage(_: PageProps) {
    const { links } = useApp();
    const phone = usePhoneLayout();
    return (
        <InfoPage
            tab="roadmap"
            title={text.roadmapTitle}
            aside={
                <ExternalLink href={links.reddit} className="bd-text-link">
                    {text.suggestFeature}
                </ExternalLink>
            }
        >
            <div className="bd-info-intro">
                {!phone && <PageHeading className="bd-info-intro__title">{text.roadmapTitle}</PageHeading>}
                <p className="bd-info-intro__lead">{text.roadmapLead}</p>
            </div>
            <RoadToOne />
            <section className="bd-info-section bd-info-section--tight" aria-labelledby="milestones-title">
                <Strap as="h2">
                    <span id="milestones-title">{text.milestones}</span>
                </Strap>
                <ol className="bd-milestones">
                    {milestones.map((milestone, index) => (
                        <MilestoneCard key={milestone.title} milestone={milestone} number={index + 1} />
                    ))}
                </ol>
            </section>
            <Platforms />
            <div className="bd-info-card bd-suggest">
                <div className="bd-suggest__text">
                    <h2 className="bd-suggest__title">{text.missingSomething}</h2>
                    <p className="bd-info-card__body">{text.missingSomethingBody}</p>
                </div>
                <div className="bd-suggest__actions">
                    <ExternalButtonLink href={links.reddit} variant="primary" trailingIcon="external">
                        {text.suggestFeature}
                    </ExternalButtonLink>
                    <ExternalButtonLink
                        href={links.discord}
                        variant="secondary"
                        trailingIcon="external"
                        className="bd-suggest__second"
                    >
                        {text.joinDiscord}
                    </ExternalButtonLink>
                </div>
            </div>
            <LatestReleaseCard />
        </InfoPage>
    );
}

function number(value: number): string {
    return String(value).padStart(2, "0");
}

function RoadToOne() {
    const currentIndex = milestones.findIndex((milestone) => milestone.current);
    const current = milestones[currentIndex];
    return (
        <section className="bd-info-hero bd-road" aria-labelledby="road-title">
            <Strap onInk>{text.roadToOne}</Strap>
            <div className="bd-road__body">
                <div className="bd-road__target">
                    <span className="bd-road__numeral" aria-hidden="true">
                        1.0
                    </span>
                    <h2 id="road-title" className="bd-road__title">
                        {text.targeting(RELEASE_TARGET)}
                    </h2>
                    <p className="bd-road__note">{text.targetNote}</p>
                </div>
                <ol className="bd-road__steps">
                    {milestones.map((milestone, index) => (
                        <li
                            key={milestone.title}
                            className={classes(
                                "bd-road__step",
                                index <= currentIndex && "is-reached",
                                milestone.current && "is-current",
                            )}
                            aria-current={milestone.current ? "step" : undefined}
                        >
                            <span className="bd-road__step-number" aria-hidden="true">
                                {number(index + 1)}
                            </span>
                            <span className="bd-road__step-bar" aria-hidden="true" />
                            <span className="bd-road__step-text">
                                <span className="bd-road__step-title">{milestone.title}</span>
                                <span className="bd-road__step-status">
                                    {milestone.current ? text.youAreHere : text.status[milestone.status]}
                                </span>
                            </span>
                        </li>
                    ))}
                </ol>
                {current && (
                    // Phones show the step numbers alone, so they name the current milestone under them.
                    <p className="bd-road__here" aria-hidden="true">
                        <span className="bd-road__here-label">{text.youAreHere}:</span> {number(currentIndex + 1)},{" "}
                        {current.title}
                    </p>
                )}
            </div>
        </section>
    );
}

function MilestoneCard({ milestone, number: position }: { milestone: Milestone; number: number }) {
    const { routes } = useApp();
    const done = milestone.items.filter((item) => isDone(item, releasedVersions)).length;
    const headingId = `milestone-${position}-title`;
    return (
        <li
            className={classes("bd-info-card bd-milestone", milestone.current && "is-current")}
            aria-labelledby={headingId}
        >
            <div className="bd-milestone__head">
                <div className="bd-milestone__marks">
                    <span className="bd-info-numeral bd-info-numeral--large" aria-hidden="true">
                        {number(position)}
                    </span>
                    <span className="bd-info-tags">
                        <SlantTag tone={statusTone[milestone.status]}>{text.status[milestone.status]}</SlantTag>
                        {milestone.current && <SlantTag tone="outline">{text.youAreHere}</SlantTag>}
                    </span>
                </div>
                <div className="bd-milestone__text">
                    <h3 id={headingId} className="bd-milestone__title">
                        {milestone.title}
                    </h3>
                    <p className="bd-milestone__summary">{milestone.summary}</p>
                </div>
                <span className="bd-milestone__count">{text.doneCount(done, milestone.items.length)}</span>
            </div>
            <ul className="bd-checklist">
                {milestone.items.map((item) => {
                    const itemDone = isDone(item, releasedVersions);
                    return (
                        <li key={item.text} className={classes("bd-checklist__item", itemDone && "is-done")}>
                            <span className="bd-visually-hidden">{itemDone ? text.done : text.toDo}</span>
                            <span className="bd-checklist__box" aria-hidden="true">
                                {itemDone && <Icon name="check" size={14} strokeWidth={2.6} />}
                            </span>
                            <span className="bd-checklist__text">
                                {item.text}
                                {itemDone && item.shippedIn && (
                                    <>
                                        {" "}
                                        <Link to={routes.changelog(item.shippedIn)} className="bd-checklist__release">
                                            {text.shippedIn(item.shippedIn)}
                                        </Link>
                                    </>
                                )}
                            </span>
                        </li>
                    );
                })}
            </ul>
        </li>
    );
}

function Platforms() {
    const { links } = useApp();
    return (
        <section className="bd-info-section bd-info-section--tight" aria-labelledby="platforms-title">
            <Strap as="h2">
                <span id="platforms-title">{text.platformsTitle}</span>
            </Strap>
            <ul className="bd-info-grid bd-info-grid--three">
                {text.platforms.map((platform) => (
                    <li key={platform.name} className="bd-info-card bd-platform">
                        <span className="bd-platform__text">
                            <span className="bd-info-eyebrow">{platform.name}</span>
                            <h3 className="bd-platform__status">{platform.status}</h3>
                            <p className="bd-info-card__body">{platform.note}</p>
                        </span>
                        {platform.name === "Android" && (
                            <ExternalButtonLink href={links.discord} variant="outline" trailingIcon="external">
                                {text.joinAndroidAlpha}
                            </ExternalButtonLink>
                        )}
                    </li>
                ))}
            </ul>
        </section>
    );
}
