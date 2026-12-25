// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type GiveawayPage as GiveawayDetails, ListKind } from "braindance";
import type { ReactNode } from "react";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { usePhoneLayout } from "../components/browse/PageParts";
import { ShareButton } from "../components/browse/ShareButton";
import { FailedPage, GoneBlock } from "../components/browse/StatusBlock";
import {
    DetailBody,
    DetailHero,
    DetailSection,
    type Fact,
    HeroFacts,
    HeroSkeleton,
    HeroTag,
    HeroTop,
    RailCard,
} from "../components/detail/DetailParts";
import { ButtonLink, ExternalButtonLink } from "../components/ui/Button";
import { classes } from "../components/ui/classes";
import { FallbackImage } from "../components/ui/FallbackImage";
import { FallbackPlate } from "../components/ui/FallbackPlate";
import { imageSrc } from "../components/ui/images";
import { Skeleton } from "../components/ui/Skeleton";
import { PageHeading } from "../router/PageHeading";
import type { PageProps } from "../router/pages";
import { usePageHolder } from "../router/RouterContext";
import { usePageTitle } from "../router/title";
import { strings } from "../strings";

/**
 * A giveaway's page: the art, what it is, until when, and the way to claim it, with the details beside. An ended one
 * says so and points to the current ones; one the source no longer has is gone.
 */
export default function GiveawayPage({ page }: PageProps) {
    const app = useApp();
    const holder = usePageHolder("giveaway", () => app.openGiveaway(page?.id ?? 0));
    const view = useObservable(holder.state);
    usePageTitle(view.title);
    const giveaways = app.routes.list(ListKind.Giveaways);
    switch (view.phase.name) {
        case "Loading":
            return <GiveawaySkeleton />;
        case "NotFound":
            return (
                <GoneBlock
                    label={strings.giveaway.goneLabel}
                    title={strings.giveaway.goneTitle}
                    message={strings.giveaway.goneMessage}
                    primary={{ label: strings.giveaway.seeCurrent, to: giveaways }}
                    secondary={{ label: strings.status.goHome, to: app.routes.home() }}
                />
            );
        case "Failed":
            return <FailedPage error={view.error} onRetry={() => holder.retry()} />;
        default:
            return view.giveaway ? <GiveawayContent giveaway={view.giveaway} /> : <GiveawaySkeleton />;
    }
}

function GiveawayContent({ giveaway }: { giveaway: GiveawayDetails }) {
    const app = useApp();
    const phone = usePhoneLayout();
    const ended = giveaway.ending.name === "Ended";
    const ends = endsFact(giveaway);
    const share = giveaway.shareUrl ? (
        <ShareButton
            url={giveaway.shareUrl}
            title={giveaway.title}
            label={strings.detail.shareThis(strings.giveaway.thisGiveaway)}
        />
    ) : undefined;
    const facts: Fact[] = [];
    if (ends) facts.push({ key: "ends", label: ends.label, value: ends.value });
    facts.push({ key: "price", label: strings.giveaway.price, value: <Price worth={giveaway.worth} /> });
    if (!phone && giveaway.platformNames.length > 0) {
        facts.push({ key: "platforms", label: strings.giveaway.platforms, value: giveaway.platformNames.join(", ") });
    }
    const details = <GiveawayDetailsCard giveaway={giveaway} ends={ends} />;
    const about = giveaway.description && (
        <DetailSection title={strings.giveaway.about} className="bd-detail-section--text">
            <p className="bd-detail-prose">{giveaway.description}</p>
        </DetailSection>
    );
    const steps = giveaway.claimSteps.length > 0 && (
        <DetailSection title={strings.giveaway.howToClaim} className="bd-detail-section--text">
            {giveaway.claimSteps.length === 1 ? (
                <p className="bd-detail-prose">{giveaway.claimSteps[0]}</p>
            ) : (
                <ol className="bd-steps">
                    {giveaway.claimSteps.map((step, index) => (
                        <li key={step} className="bd-step">
                            <span className="bd-step__number" aria-hidden="true">
                                {index + 1}
                            </span>
                            <span className="bd-step__text">{step}</span>
                        </li>
                    ))}
                </ol>
            )}
        </DetailSection>
    );
    return (
        <div className="bd-detail-page">
            <DetailHero className="bd-detail-hero--art">
                <HeroTop
                    crumbs={[
                        { label: strings.navigation.home, to: app.routes.home() },
                        { label: strings.giveaway.latestGiveaways, to: app.routes.list(ListKind.Giveaways) },
                        { label: giveaway.title },
                    ]}
                    share={share}
                />
                <div className="bd-detail-lead bd-detail-lead--art">
                    <div
                        className={classes("bd-detail-art", "bd-detail-art--giveaway", ended && "bd-detail-art--ended")}
                    >
                        {giveaway.image && (
                            <FallbackImage
                                src={imageSrc(giveaway.image)}
                                fallback={<FallbackPlate shape="wide" seed={giveaway.title} label={giveaway.title} />}
                                alt={giveaway.title}
                                width={460}
                                height={215}
                                crossOrigin="anonymous"
                                decoding="async"
                                fetchPriority="high"
                            />
                        )}
                    </div>
                    <div className="bd-detail-lead__text">
                        <div className="bd-hero-tags">
                            <HeroTag>{ended ? strings.giveaway.ended : strings.giveaway.free}</HeroTag>
                            {giveaway.type && <HeroTag>{giveaway.type}</HeroTag>}
                        </div>
                        <PageHeading className="bd-detail-title bd-detail-title--giveaway">
                            {giveaway.title}
                        </PageHeading>
                        <HeroFacts facts={facts} />
                        <ClaimActions giveaway={giveaway} ended={ended} phone={phone} />
                    </div>
                </div>
            </DetailHero>
            <DetailBody
                className="bd-detail-body--giveaway"
                main={
                    <>
                        {phone && details}
                        {about}
                        {steps}
                        {phone && giveaway.sourceUrl && <SourceLink href={giveaway.sourceUrl} block />}
                    </>
                }
                aside={phone ? undefined : details}
            />
        </div>
    );
}

/** The giveaway's price: free, with what it is worth struck through. */
function Price({ worth }: { worth: string | null | undefined }) {
    return (
        <>
            {strings.giveaway.free}
            {worth && (
                <s>
                    <span className="bd-visually-hidden">{strings.worth} </span>
                    {worth}
                </s>
            )}
        </>
    );
}

interface Ends {
    label: string;
    value: string;
    /** The date under a relative value, such as "Dec 9, 2026" under "Tomorrow". */
    date: string | null;
}

/** When it ends, as Kotlin decided on the day it loaded: today, tomorrow, in some days, no end, or ended on a date. */
function endsFact(giveaway: GiveawayDetails): Ends | null {
    switch (giveaway.ending.name) {
        case "OpenEnded":
            return { label: strings.giveaway.ends, value: strings.giveaway.noEndDate, date: null };
        case "Ended":
            return giveaway.endDate ? { label: strings.giveaway.ended, value: giveaway.endDate, date: null } : null;
        default: {
            const days = giveaway.daysLeft ?? 0;
            const value =
                days === 0
                    ? strings.giveaway.today
                    : days === 1
                      ? strings.giveaway.tomorrow
                      : strings.giveaway.inDays(days);
            return { label: strings.giveaway.ends, value, date: giveaway.endDate ?? null };
        }
    }
}

/** Get giveaway while it runs, from the address Kotlin checked; after it ended, the way to the current ones. */
function ClaimActions({ giveaway, ended, phone }: { giveaway: GiveawayDetails; ended: boolean; phone: boolean }) {
    const app = useApp();
    if (ended) {
        return (
            <div className="bd-detail-actions-row">
                <div className="bd-detail-actions__buttons">
                    <span className="bd-ended-action" aria-disabled="true">
                        {strings.giveaway.giveawayEnded}
                    </span>
                    <ButtonLink
                        to={app.routes.list(ListKind.Giveaways)}
                        variant="text"
                        className="bd-text-link--right"
                        trailingIcon="chevronRight"
                    >
                        {strings.giveaway.seeCurrent}
                    </ButtonLink>
                </div>
            </div>
        );
    }
    if (!giveaway.openUrl) return null;
    return (
        <div className={phone ? undefined : "bd-detail-actions-row"}>
            <ExternalButtonLink
                href={giveaway.openUrl}
                variant="primary"
                size={phone ? "lg" : "md"}
                block={phone}
                trailingIcon="external"
                className="bd-detail-cta"
            >
                {strings.giveaway.getGiveaway}
            </ExternalButtonLink>
        </div>
    );
}

function SourceLink({ href, block = false }: { href: string; block?: boolean }) {
    return (
        <ExternalButtonLink
            href={href}
            variant="secondary"
            block={block}
            trailingIcon="external"
            {...(block ? { className: "bd-source-link" } : {})}
        >
            {strings.giveaway.viewOnGamerPower}
        </ExternalButtonLink>
    );
}

/** The details card: until when, how many claimed it, when it was added, the platforms, and the source. */
function GiveawayDetailsCard({ giveaway, ends }: { giveaway: GiveawayDetails; ends: Ends | null }) {
    const phone = usePhoneLayout();
    const rows: Array<{ key: string; label: string; value: ReactNode }> = [];
    if (ends) {
        rows.push({
            key: "ends",
            label: ends.label,
            value: (
                <>
                    {ends.value}
                    {ends.date && <span className="bd-detail-row__sub">{ends.date}</span>}
                </>
            ),
        });
    }
    if (giveaway.claimedCount > 0) {
        rows.push({
            key: "claimed",
            label: strings.giveaway.claimedBy,
            value: strings.giveaway.claimedCount(giveaway.claimedText),
        });
    }
    if (giveaway.addedOn) rows.push({ key: "added", label: strings.giveaway.added, value: giveaway.addedOn });
    if (giveaway.platformNames.length > 0) {
        rows.push({ key: "platforms", label: strings.giveaway.platforms, value: giveaway.platformNames.join(", ") });
    }
    return (
        <RailCard title={strings.giveaway.details} className="bd-rail-card--rows">
            <dl className="bd-detail-rows">
                {rows.map((row) => (
                    <div key={row.key} className="bd-detail-row">
                        <dt>{row.label}</dt>
                        <dd>{row.value}</dd>
                    </div>
                ))}
            </dl>
            {!phone && giveaway.sourceUrl && <SourceLink href={giveaway.sourceUrl} />}
        </RailCard>
    );
}

function GiveawaySkeleton() {
    const phone = usePhoneLayout();
    return (
        <div className="bd-detail-page">
            <HeroSkeleton art="art" />
            <DetailBody
                className="bd-detail-body--giveaway"
                main={<Skeleton className="bd-detail-skeleton-block" />}
                aside={phone ? undefined : <Skeleton className="bd-detail-skeleton-block" />}
            />
        </div>
    );
}
