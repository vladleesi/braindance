// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import preview from "#storybook/preview";
import { StoryApp } from "../../design/storyApp";
import { aboutStrings } from "../about/aboutStrings";
import { homeStrings } from "../browse/heroModel";
import { PosterHeading } from "./PosterHeading";

const meta = preview.meta({
    title: "UI/Poster headline",
    component: PosterHeading,
    decorators: [
        (Story) => (
            <StoryApp>
                {/* The plate is the page's: Ink in both themes, since the echo never sits on a light surface. */}
                <div style={{ padding: 32, background: "var(--bd-ink)" }}>
                    <Story />
                </div>
            </StoryApp>
        ),
    ],
});

/** Home's headline: three lines broken by hand, the last with the echo, as the page's one h1. */
export const Home = meta.story({ args: { lines: homeStrings.titleLines } });

/** About's headline has the longest line, "Your backlog", which the container caps so it never wraps. */
export const About = meta.story({
    args: { lines: aboutStrings.heroTitleLines, className: "bd-about-hero__title" },
});
