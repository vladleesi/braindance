// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { detailStrings } from "./detailStrings";
import "./detail.css";
import { type ReactNode, useId, useRef } from "react";
import { type LinkKind, linkKind } from "../../analytics/linkOpens";
import { PageHeading } from "../../router/PageHeading";
import { BackLink, usePhoneLayout } from "../browse/PageParts";
import { Breadcrumb, type Crumb } from "../ui/Breadcrumb";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { Skeleton } from "../ui/Skeleton";
import { ExternalLink } from "../ui/TextLink";
import { useStickyRail } from "../ui/useStickyRail";

/**
 * The top of an event's or a giveaway's page, in the theme's colours, with a line at its end. Phones show Back and
 * Share in a row, then the [art], then [tags], the title, [facts] and [action]. From 600px the art stands beside the
 * text, or above it where both do not fit, and the text column starts with the trail, parents only, and ends with the
 * action and Share side by side. Share stays out of the row on phones, and the action is the page's one sliced button,
 * if it has one.
 */
export function ArtHero({
    variant,
    crumbs,
    share,
    art,
    tags,
    title,
    facts,
    action,
}: {
    variant: "event" | "giveaway";
    crumbs: Crumb[];
    share?: ReactNode;
    art: ReactNode;
    tags?: ReactNode;
    title: string;
    facts?: ReactNode;
    action?: ReactNode;
}) {
    const phone = usePhoneLayout();
    return (
        <div className={classes("bd-detail-hero", `bd-detail-hero--${variant}`)}>
            <div className="bd-detail-hero__inner">
                {phone && (
                    <div className="bd-detail-top">
                        <BackLink />
                        {share}
                    </div>
                )}
                <div className="bd-detail-lead">
                    {art}
                    <div className="bd-detail-lead__text">
                        {!phone && <Breadcrumb items={crumbs} hideCurrent />}
                        {tags && <div className="bd-hero-tags">{tags}</div>}
                        <PageHeading className="bd-detail-title">{title}</PageHeading>
                        {facts}
                        {phone
                            ? action
                            : (action || share) && (
                                  <div className="bd-detail-actions-row">
                                      {action}
                                      {share}
                                  </div>
                              )}
                    </div>
                </div>
            </div>
        </div>
    );
}

export interface Fact {
    key: string;
    label: string;
    value: ReactNode;
}

/** Small labelled facts under a hero's title, such as the release date and the platforms. */
export function HeroFacts({ facts, ruled = false }: { facts: Fact[]; ruled?: boolean }) {
    return (
        <dl className={classes("bd-detail-facts", ruled && "bd-detail-facts--ruled")}>
            {facts.map((fact) => (
                <div key={fact.key} className="bd-detail-fact">
                    <dt>{fact.label}</dt>
                    <dd>{fact.value}</dd>
                </div>
            ))}
        </dl>
    );
}

/**
 * The page under the hero: the main column and, on desktop, the side column. From 1012px a side column that fits the
 * window stays in view while the main one scrolls. Under that width it is under the text, and on a phone it is in the
 * main column.
 */
export function DetailBody({ main, aside, className }: { main: ReactNode; aside?: ReactNode; className?: string }) {
    const rail = useRef<HTMLElement>(null);
    useStickyRail(rail, aside != null);
    return (
        <div className={classes("bd-detail-body", className)}>
            <div className="bd-detail-main">{main}</div>
            {aside && (
                <aside ref={rail} className="bd-detail-aside bd-detail-aside--sticky">
                    {aside}
                </aside>
            )}
        </div>
    );
}

/** A section of the main column, named by its h2. */
export function DetailSection({
    title,
    after,
    className,
    children,
}: {
    title: string;
    /** Something on the heading's line, such as a count or a link. */
    after?: ReactNode;
    className?: string;
    children: ReactNode;
}) {
    const id = useId();
    return (
        <section className={classes("bd-detail-section", className)} aria-labelledby={id}>
            <div className="bd-detail-section__header">
                <h2 id={id} className="bd-section-header__title">
                    {title}
                </h2>
                {after}
            </div>
            {children}
        </section>
    );
}

/** A card of the side rail, such as Where to buy. */
export function RailCard({ title, className, children }: { title: string; className?: string; children: ReactNode }) {
    const id = useId();
    return (
        <section className={classes("bd-rail-card", className)} aria-labelledby={id}>
            <h2 id={id} className="bd-rail-card__title">
                {title}
            </h2>
            {children}
        </section>
    );
}

/** A filled link out of the app with an arrow, such as a store. [href] comes from Kotlin, and [kind] says what it is. */
export function PillLink({ href, kind, children }: { href: string; kind: LinkKind; children: ReactNode }) {
    return (
        <ExternalLink href={href} className="bd-pill-link" {...linkKind(kind)}>
            {children}
        </ExternalLink>
    );
}

/** The quiet line under the hero's actions, such as "Collections and wishlist are coming soon". */
export function HeroNote({ id, children }: { id?: string; children: ReactNode }) {
    return (
        <span id={id} className="bd-hero-note">
            <Icon name="clock" size={15} strokeWidth={1.8} />
            {children}
        </span>
    );
}

/** The filled triangle of the play buttons. */
export function PlayGlyph({ size }: { size: number }) {
    return (
        <svg width={size} height={size} viewBox="0 0 24 24" aria-hidden="true" focusable="false">
            <path d="M8 5v14l11-7z" fill="currentColor" />
        </svg>
    );
}

/**
 * A loading hero in the shape of the loaded one: placeholders for the art, the trail, the title, the facts and
 * the button, so nothing moves when the page arrives. A giveaway's art is 460 by 215.
 */
export function HeroSkeleton({ giveaway = false }: { giveaway?: boolean }) {
    const phone = usePhoneLayout();
    return (
        <div className="bd-detail-hero bd-detail-hero--skeleton">
            <div className="bd-detail-hero__inner">
                {phone && (
                    <div className="bd-detail-top">
                        <Skeleton className="bd-detail-skeleton__crumbs" />
                    </div>
                )}
                <div className="bd-detail-lead">
                    <Skeleton
                        className={classes("bd-detail-skeleton__art", giveaway && "bd-detail-skeleton__art--giveaway")}
                    />
                    <div className="bd-detail-lead__text">
                        {!phone && <Skeleton className="bd-detail-skeleton__crumbs" />}
                        <Skeleton className="bd-detail-skeleton__tags" />
                        <Skeleton className="bd-detail-skeleton__title" />
                        <Skeleton className="bd-detail-skeleton__facts" />
                        <Skeleton className="bd-detail-skeleton__action" />
                    </div>
                </div>
            </div>
            <p className="bd-visually-hidden" role="status">
                {detailStrings.loading}
            </p>
        </div>
    );
}
