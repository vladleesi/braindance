// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import "../ui/shimmer.css";
import "./detail.css";
import { type ReactNode, useId } from "react";
import { strings } from "../../strings";
import { BackLink, usePhoneLayout } from "../browse/PageParts";
import { type Crumb, CrumbRow } from "../ui/Breadcrumb";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { Skeleton } from "../ui/Skeleton";
import { ExternalLink } from "../ui/TextLink";

/** The Ink band at the top of a giveaway's or an event's page, the same in both themes. */
export function DetailHero({ className, children }: { className?: string; children: ReactNode }) {
    return (
        <div className={classes("bd-detail-hero", className)}>
            <div className="bd-detail-hero__inner">{children}</div>
        </div>
    );
}

/** The hero's top row: the trail and Share on desktop, Back and Share on phones. */
export function HeroTop({ crumbs, share }: { crumbs: Crumb[]; share?: ReactNode }) {
    const phone = usePhoneLayout();
    if (!phone) return <CrumbRow className="bd-detail-top" items={crumbs} onHero action={share} />;
    return (
        <div className="bd-detail-top">
            <BackLink />
            {share}
        </div>
    );
}

/** An outlined label on the hero, such as a status or "Free", with the live dot when [live]. */
export function HeroTag({ children, live = false }: { children: ReactNode; live?: boolean }) {
    return (
        <span className="bd-hero-tag">
            {live && <span className="bd-live-dot" aria-hidden="true" />}
            {children}
        </span>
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
 * The page under the hero: the main column and, on desktop, the side rail, then [after] across the page's full width,
 * such as a shelf of other games.
 */
export function DetailBody({
    main,
    aside,
    after,
    busy = false,
    className,
}: {
    main: ReactNode;
    aside?: ReactNode;
    after?: ReactNode;
    busy?: boolean;
    className?: string;
}) {
    return (
        <div className={classes("bd-detail-body", className)} aria-busy={busy || undefined}>
            <div className="bd-detail-main">{main}</div>
            {aside && <aside className="bd-detail-aside">{aside}</aside>}
            {after && <div className="bd-detail-after">{after}</div>}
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

/** A filled link out of the app with an arrow, such as a store. [href] comes from Kotlin. */
export function PillLink({ href, children }: { href: string; children: ReactNode }) {
    return (
        <ExternalLink href={href} className="bd-pill-link">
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

/** A loading hero in the shape of the loaded one: Ink with placeholders for the image, the title, and the facts. */
export function HeroSkeleton({ art }: { art: "cover" | "art" }) {
    return (
        <div className={classes("bd-detail-hero", "bd-detail-hero--skeleton", `bd-detail-hero--${art}-art`)}>
            <div className="bd-detail-hero__inner">
                <div className="bd-detail-top">
                    <Skeleton className="bd-detail-skeleton__crumbs" />
                </div>
                <div className="bd-detail-lead">
                    <Skeleton className={`bd-detail-skeleton__art bd-detail-skeleton__art--${art}`} />
                    <div className="bd-detail-lead__text">
                        <Skeleton className="bd-detail-skeleton__title" />
                        <Skeleton className="bd-detail-skeleton__facts" />
                        <Skeleton className="bd-detail-skeleton__action" />
                    </div>
                </div>
            </div>
            <p className="bd-visually-hidden" role="status">
                {strings.detail.loading}
            </p>
        </div>
    );
}
