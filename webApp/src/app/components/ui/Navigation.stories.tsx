// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import preview from "#storybook/preview";
import { Breadcrumb, CrumbRow } from "./Breadcrumb";
import { Button } from "./Button";
import { Icon } from "./Icon";
import { SectionHeader } from "./SectionHeader";
import { ExternalTextLink, TextButton, TextLink } from "./TextLink";

const meta = preview.meta({
    title: "UI/Navigation",
    component: Breadcrumb,
});

/** Where a page sits. The last crumb is the page itself and is not a link. */
export const Breadcrumbs = meta.story({
    render: () => <Breadcrumb items={[{ label: "Home", to: "/" }, { label: "Cyberpunk 2077: Collector's Edition" }]} />,
});

/** The row a page shows its trail in, first on the page, with Share or another action at its end. */
export const CrumbRows = meta.story({
    render: () => (
        <CrumbRow
            items={[{ label: "Library", to: "/library" }, { label: "Co-op nights" }]}
            action={
                <Button variant="secondary" icon="share">
                    Share
                </Button>
            }
        />
    ),
});

/** A section's title, with See all when the section has a page of its own and a short note beside it on wide screens. */
export const SectionHeaders = meta.story({
    render: () => (
        <div className="sb-stack">
            <SectionHeader title="Popular right now" seeAll="/popular" />
            <SectionHeader title="Releasing this week" note="Dec 11 – 17 · 10 games" seeAll="/releases" />
            <SectionHeader title="Storyline" />
        </div>
    ),
});

/** Quiet text links to app pages, as in the footer, and the button that sits among them, as the header's Close. */
export const TextLinks = meta.story({
    render: () => (
        <div className="sb-row">
            <TextLink to="/popular">Popular right now</TextLink>
            <TextLink to="/discover" chevron>
                Explore
            </TextLink>
            <TextButton>
                <Icon name="close" size={16} strokeWidth={2} />
                Close
            </TextButton>
        </div>
    ),
});

/** Links that leave the app open in a new tab with the arrow, and say so to screen readers. */
export const ExternalLinks = meta.story({
    render: () => (
        <div className="sb-row">
            <ExternalTextLink href="https://www.igdb.com/">Data from IGDB</ExternalTextLink>
        </div>
    ),
});
