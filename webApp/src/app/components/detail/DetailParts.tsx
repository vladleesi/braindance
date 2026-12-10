// SPDX-License-Identifier: MPL-2.0

import "./detail.css";
import type { ImageSources } from "braindance";
import { type ReactNode, useId } from "react";
import { strings } from "../../strings";
import { BackLink, usePhoneLayout } from "../browse/PageParts";
import { Breadcrumb, type Crumb } from "../ui/Breadcrumb";
import { classes } from "../ui/classes";
import { ExternalLink } from "../ui/TextLink";

/**
 * The Ink band at the top of a detail page, the same in both themes. With [backdrop] the image fills it behind a scrim;
 * with [coverBackdrop] the cover fades in from the side instead, for a game without key art.
 */
export function DetailHero({
    backdrop,
    coverBackdrop,
    className,
    children,
}: {
    backdrop?: ImageSources | null | undefined;
    coverBackdrop?: ImageSources | null | undefined;
    className?: string;
    children: ReactNode;
}) {
    const image = backdrop ?? coverBackdrop;
    return (
        <div
            className={classes(
                "bd-detail-hero",
                backdrop && "bd-detail-hero--backdrop",
                !backdrop && coverBackdrop && "bd-detail-hero--cover",
                className,
            )}
        >
            {image && (
                <>
                    <img
                        className="bd-detail-hero__backdrop"
                        src={image.src}
                        srcSet={image.srcSet ?? undefined}
                        sizes={image.srcSet ? "100vw" : undefined}
                        alt=""
                        aria-hidden="true"
                        // The page's largest image, so the browser fetches it first.
                        fetchPriority={backdrop ? "high" : "auto"}
                        decoding="async"
                    />
                    <span className="bd-detail-hero__scrim" aria-hidden="true" />
                </>
            )}
            <div className="bd-detail-hero__inner">{children}</div>
        </div>
    );
}

/** The hero's top row: the trail and Share on desktop, Back and Share on phones. */
export function HeroTop({ crumbs, share }: { crumbs: Crumb[]; share?: ReactNode }) {
    const phone = usePhoneLayout();
    return (
        <div className="bd-detail-top">
            {phone ? <BackLink /> : <Breadcrumb items={crumbs} onHero />}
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
    /** "wide" takes the whole row on phones; "clip" keeps one line with an ellipsis on desktop. */
    shape?: "wide" | "clip";
    /** The whole value, for a value cut to one line. */
    title?: string;
}

/** Small labelled facts under a hero's title, such as the release date and the platforms. */
export function HeroFacts({ facts, ruled = false }: { facts: Fact[]; ruled?: boolean }) {
    return (
        <dl className={classes("bd-detail-facts", ruled && "bd-detail-facts--ruled")}>
            {facts.map((fact) => (
                <div
                    key={fact.key}
                    className={classes("bd-detail-fact", fact.shape && `bd-detail-fact--${fact.shape}`)}
                >
                    <dt>{fact.label}</dt>
                    <dd title={fact.title}>{fact.value}</dd>
                </div>
            ))}
        </dl>
    );
}

/** The page under the hero: the main column and, on desktop, the side rail. */
export function DetailBody({
    main,
    aside,
    busy = false,
    className,
}: {
    main: ReactNode;
    aside?: ReactNode;
    busy?: boolean;
    className?: string;
}) {
    return (
        <div className={classes("bd-detail-body", className)} aria-busy={busy || undefined}>
            <div className="bd-detail-main">{main}</div>
            {aside && <aside className="bd-detail-aside">{aside}</aside>}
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
            <svg width="15" height="15" viewBox="0 0 24 24" fill="none" aria-hidden="true" focusable="false">
                <path
                    d="M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18M12 7v5l3 2"
                    stroke="currentColor"
                    strokeWidth="1.8"
                    strokeLinecap="round"
                />
            </svg>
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
                    <span className="bd-skeleton bd-detail-skeleton__crumbs" />
                </div>
                <div className="bd-detail-lead">
                    <span
                        className={classes("bd-skeleton", "bd-detail-skeleton__art", `bd-detail-skeleton__art--${art}`)}
                    />
                    <div className="bd-detail-lead__text">
                        <span className="bd-skeleton bd-detail-skeleton__title" />
                        <span className="bd-skeleton bd-detail-skeleton__facts" />
                        <span className="bd-skeleton bd-detail-skeleton__action" />
                    </div>
                </div>
            </div>
            <p className="bd-visually-hidden" role="status">
                {strings.detail.loading}
            </p>
        </div>
    );
}
