// SPDX-License-Identifier: MPL-2.0

import type { ReactNode } from "react";
import { Link } from "../../router/Link";
import { strings } from "../../strings";
import { classes } from "../ui/classes";
import { Icon, type IconName } from "../ui/Icon";
import { SoonTag } from "./PageParts";

function IconTile({ name, large = false }: { name: IconName; large?: boolean }) {
    return (
        <span className={classes("bd-icon-tile", large && "bd-icon-tile--large")} aria-hidden="true">
            <Icon name={name} size={large ? 26 : 22} strokeWidth={1.7} />
        </span>
    );
}

/** Home's card for a feature on the way: its icon and pill, name, a line, and a link to its tab when it has one. */
export function OnTheWayCard({
    icon,
    title,
    description,
    link,
}: {
    icon: IconName;
    title: string;
    description: string;
    link?: { to: string; label: string };
}) {
    return (
        <li className="bd-soon-card">
            <div className="bd-soon-card__top">
                <IconTile name={icon} />
                <SoonTag />
            </div>
            <h3 className="bd-soon-card__title">{title}</h3>
            <p className="bd-soon-card__text">{description}</p>
            {link && (
                <Link to={link.to} className="bd-text-link bd-text-link--right bd-soon-card__link">
                    {link.label}
                    <Icon name="chevronRight" size={16} strokeWidth={2} />
                </Link>
            )}
        </li>
    );
}

/** The phone's short row for a feature on the way, with the "Soon" pill. */
export function SoonRow({ icon, title, description }: { icon: IconName; title: string; description: string }) {
    return (
        <li className="bd-soon-row">
            <IconTile name={icon} />
            <span className="bd-soon-row__text">
                <span className="bd-soon-row__title">{title}</span>
                <span className="bd-soon-row__description">{description}</span>
            </span>
            <span className="bd-tag bd-tag--xs">{strings.soon.short}</span>
        </li>
    );
}

/** Discover's card for a feature on the way: the icon beside its name, pill, and line. */
export function FeatureCard({ icon, title, description }: { icon: IconName; title: string; description: string }) {
    return (
        <li className="bd-feature-card">
            <IconTile name={icon} />
            <div className="bd-feature-card__text">
                <div className="bd-feature-card__head">
                    <h2 className="bd-feature-card__title">{title}</h2>
                    <SoonTag />
                </div>
                <p className="bd-feature-card__description">{description}</p>
            </div>
        </li>
    );
}

/**
 * The large panel in the space a feature will take, such as the release calendar's agenda or an empty search: a
 * large icon, an optional pill, the title, a line, and an optional action.
 */
export function Panel({
    icon,
    title,
    description,
    soon = false,
    action,
    headingLevel = 2,
}: {
    icon: IconName;
    title: string;
    description: string;
    soon?: boolean;
    action?: ReactNode;
    headingLevel?: 2 | 3;
}) {
    const Heading = headingLevel === 2 ? "h2" : "h3";
    return (
        <div className="bd-panel">
            <IconTile name={icon} large />
            {soon && <SoonTag />}
            <Heading className="bd-panel__title">{title}</Heading>
            <p className="bd-panel__text">{description}</p>
            {action}
        </div>
    );
}
