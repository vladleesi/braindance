// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useApp } from "../../bridge/AppContext";
import { NextCard, SlantTag } from "./AboutParts";
import { aboutStrings as text } from "./aboutStrings";
import { dayLabel } from "./changelog";
import { latestRelease } from "./releases";
import { milestones } from "./roadmap";

/** The card that leads to the latest release's notes, from the About and Roadmap pages. */
export function LatestReleaseCard() {
    const { routes } = useApp();
    const release = latestRelease;
    const day = dayLabel(release.isoDate);
    return (
        <NextCard
            to={routes.changelog(null)}
            eyebrow={text.latestRelease}
            tag={<SlantTag>{release.version}</SlantTag>}
            title={release.title ?? `Braindance ${release.version}`}
            body={release.lead ? `${day}. ${firstSentence(release.lead)}` : `${day}.`}
            action={text.readChangelog}
        />
    );
}

/** The card that leads to the roadmap's current milestone, from the About and Changelog pages. */
export function UpNextCard() {
    const { routes } = useApp();
    const current = milestones.find((milestone) => milestone.current) ?? milestones[0];
    if (!current) return null;
    return (
        <NextCard
            to={routes.roadmap()}
            eyebrow={text.upNext}
            tag={<SlantTag tone="outline">{text.inProgress}</SlantTag>}
            title={current.title}
            body={current.teaser}
            action={text.seeRoadmap}
        />
    );
}

function firstSentence(lead: string): string {
    return /^.+?\.(?=\s|$)/.exec(lead)?.[0] ?? lead;
}
