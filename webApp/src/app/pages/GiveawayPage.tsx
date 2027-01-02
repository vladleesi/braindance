// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type GiveawayPage as GiveawayDetails, ListKind } from "braindance";
import type { ReactNode } from "react";
import { linkKind } from "../analytics/linkOpens";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { cardStrings, twoDigits } from "../components/browse/formatting";
import { usePhoneLayout } from "../components/browse/PageParts";
import { ShareButton } from "../components/browse/ShareButton";
import { FailedPage, GoneBlock } from "../components/browse/StatusBlock";
import { shareStrings } from "../components/browse/share";
import {
    ArtHero,
    DetailBody,
    DetailSection,
    type Fact,
    HeroFacts,
    HeroSkeleton,
    RailCard,
} from "../components/detail/DetailParts";
import { giveawayStrings } from "../components/detail/detailStrings";
import { Button, ButtonLink, ExternalButtonLink } from "../components/ui/Button";
import { classes } from "../components/ui/classes";
import { FallbackImage } from "../components/ui/FallbackImage";
import { FallbackPlate } from "../components/ui/FallbackPlate";
import { imageSrc } from "../components/ui/images";
import { Skeleton } from "../components/ui/Skeleton";
import { Tag } from "../components/ui/Tag";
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
                    label={giveawayStrings.goneLabel}
                    title={giveawayStrings.goneTitle}
                    message={giveawayStrings.goneMessage}
                    primary={{ label: giveawayStrings.seeCurrent, to: giveaways }}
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
            label={shareStrings.shareThis(giveawayStrings.thisGiveaway)}
        />
    ) : undefined;
    const facts: Fact[] = [];
    if (ends) facts.push({ key: "ends", label: ends.label, value: ends.value });
    facts.push({ key: "price", label: giveawayStrings.price, value: <Price worth={giveaway.worth} /> });
    if (!phone && giveaway.platformNames.length > 0) {
        facts.push({ key: "platforms", label: giveawayStrings.platforms, value: giveaway.platformNames.join(", ") });
    }
    const details = <GiveawayDetailsCard giveaway={giveaway} ends={ends} />;
    const about = giveaway.description && (
        <DetailSection title={giveawayStrings.about} className="bd-detail-section--text">
            <p className="bd-detail-prose">{giveaway.description}</p>
        </DetailSection>
    );
    const steps = giveaway.claimSteps.length > 0 && (
        <DetailSection title={giveawayStrings.howToClaim} className="bd-detail-section--text">
            {giveaway.claimSteps.length === 1 ? (
                <p className="bd-detail-prose">{giveaway.claimSteps[0]}</p>
            ) : (
                <ol className="bd-steps">
                    {giveaway.claimSteps.map((step, index) => (
                        <li key={step} className="bd-step">
                            <span className="bd-numeral bd-step__number" aria-hidden="true">
                                {twoDigits(index + 1)}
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
            <ArtHero
                variant="giveaway"
                crumbs={[
                    { label: strings.navigation.home, to: app.routes.home() },
                    { label: giveawayStrings.latestGiveaways, to: app.routes.list(ListKind.Giveaways) },
                    { label: giveaway.title },
                ]}
                share={share}
                art={<GiveawayArt giveaway={giveaway} ended={ended} />}
                tags={giveawayTags(giveaway, ended)}
                title={giveaway.title}
                facts={<HeroFacts facts={facts} />}
                action={claimAction(giveaway, ended, phone, app.routes.list(ListKind.Giveaways))}
            />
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

/** The giveaway's art at its own 460 by 215, dimmed once it ended, with the wide plate where there is none to show. */
function GiveawayArt({ giveaway, ended }: { giveaway: GiveawayDetails; ended: boolean }) {
    const plate = <FallbackPlate shape="wide" seed={giveaway.title} />;
    return (
        <div className={classes("bd-detail-art", "bd-detail-art--giveaway", ended && "bd-detail-art--ended")}>
            {giveaway.image ? (
                <FallbackImage
                    src={imageSrc(giveaway.image)}
                    fallback={plate}
                    alt={giveaway.title}
                    width={460}
                    height={215}
                    crossOrigin="anonymous"
                    decoding="async"
                    fetchPriority="high"
                />
            ) : (
                plate
            )}
        </div>
    );
}

/**
 * "Ends tomorrow" is yellow and "Ended" is a quiet outline, each before the giveaway's kind. Nothing says "Free". Null
 * when the giveaway has none of the three.
 */
function giveawayTags(giveaway: GiveawayDetails, ended: boolean): ReactNode {
    const endsTomorrow = !ended && giveaway.ending.name === "EndsOn" && giveaway.daysLeft === 1;
    if (!endsTomorrow && !ended && !giveaway.type) return null;
    return (
        <>
            {endsTomorrow && <Tag tone="yellow">{cardStrings.endsTomorrow}</Tag>}
            {ended && <Tag tone="outline">{giveawayStrings.ended}</Tag>}
            {giveaway.type && <Tag tone="outline">{giveaway.type}</Tag>}
        </>
    );
}

/** The giveaway's price: free, with what it is worth struck through. */
function Price({ worth }: { worth: string | null | undefined }) {
    return (
        <>
            {giveawayStrings.free}
            {worth && (
                <s>
                    <span className="bd-visually-hidden">{cardStrings.worth} </span>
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
            return { label: giveawayStrings.ends, value: giveawayStrings.noEndDate, date: null };
        case "Ended":
            return giveaway.endDate ? { label: giveawayStrings.ended, value: giveaway.endDate, date: null } : null;
        default: {
            const days = giveaway.daysLeft ?? 0;
            const value =
                days === 0
                    ? giveawayStrings.today
                    : days === 1
                      ? giveawayStrings.tomorrow
                      : giveawayStrings.inDays(days);
            return { label: giveawayStrings.ends, value, date: giveaway.endDate ?? null };
        }
    }
}

/**
 * Get giveaway while it runs, from the address Kotlin checked. After it ended, a disabled button says so, with the way
 * to the current ones [giveawaysPath] beside it. Null for a running giveaway that has no address.
 */
function claimAction(giveaway: GiveawayDetails, ended: boolean, phone: boolean, giveawaysPath: string): ReactNode {
    if (ended) {
        const buttons = (
            <>
                <Button
                    variant="secondary"
                    size={phone ? "lg" : "md"}
                    block={phone}
                    disabled
                    className="bd-ended-action"
                >
                    {giveawayStrings.giveawayEnded}
                </Button>
                <ButtonLink
                    to={giveawaysPath}
                    variant="text"
                    className="bd-text-link--right"
                    trailingIcon="chevronRight"
                >
                    {giveawayStrings.seeCurrent}
                </ButtonLink>
            </>
        );
        return phone ? <div className="bd-detail-ended">{buttons}</div> : buttons;
    }
    if (!giveaway.openUrl) return null;
    return (
        <ExternalButtonLink
            href={giveaway.openUrl}
            {...linkKind("giveaway")}
            variant="primary"
            size={phone ? "lg" : "md"}
            block={phone}
            trailingIcon="external"
        >
            {giveawayStrings.getGiveaway}
        </ExternalButtonLink>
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
            {giveawayStrings.viewOnGamerPower}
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
            label: giveawayStrings.claimedBy,
            value: giveawayStrings.claimedCount(giveaway.claimedText),
        });
    }
    if (giveaway.addedOn) rows.push({ key: "added", label: giveawayStrings.added, value: giveaway.addedOn });
    if (giveaway.platformNames.length > 0) {
        rows.push({ key: "platforms", label: giveawayStrings.platforms, value: giveaway.platformNames.join(", ") });
    }
    return (
        <RailCard title={giveawayStrings.details} className="bd-rail-card--rows">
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
            <HeroSkeleton giveaway />
            <DetailBody
                className="bd-detail-body--giveaway"
                main={<Skeleton className="bd-detail-skeleton-block" />}
                aside={phone ? undefined : <Skeleton className="bd-detail-skeleton-block" />}
            />
        </div>
    );
}
