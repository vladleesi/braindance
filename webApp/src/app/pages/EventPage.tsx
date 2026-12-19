// SPDX-License-Identifier: MPL-2.0

import type { EventCard, EventScreen, EventView } from "braindance";
import { useId } from "react";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { GameCover } from "../components/browse/cards";
import { usePhoneLayout } from "../components/browse/PageParts";
import { ShareButton } from "../components/browse/ShareButton";
import { FailedPage, GoneBlock } from "../components/browse/StatusBlock";
import { DetailHero, type Fact, HeroFacts, HeroSkeleton, HeroTag, HeroTop } from "../components/detail/DetailParts";
import { ExternalButtonLink } from "../components/ui/Button";
import { CardSkeleton } from "../components/ui/CardSkeleton";
import { useImageRatio } from "../components/ui/CoverCard";
import { classes } from "../components/ui/classes";
import { FallbackImage } from "../components/ui/FallbackImage";
import { Icon } from "../components/ui/Icon";
import { imageSrc } from "../components/ui/images";
import { EmptySection, FailedSection } from "../components/ui/SectionNotice";
import { Skeleton } from "../components/ui/Skeleton";
import { PageHeading } from "../router/PageHeading";
import type { PageProps } from "../router/pages";
import { usePageHolder } from "../router/RouterContext";
import { usePageTitle } from "../router/title";
import { strings } from "../strings";

/**
 * An event's page: the event as the events list has it, with its stream, and the games it featured. Games that failed
 * to load leave the event on screen with Try again; an event nobody knows is unavailable.
 */
export default function EventPage({ page }: PageProps) {
    const app = useApp();
    const holder = usePageHolder("event", () => app.openEvent(page?.id ?? 0));
    const view = useObservable(holder.state);
    usePageTitle(view.title);
    switch (view.phase.name) {
        case "Loading":
            return <EventSkeleton />;
        case "Unavailable":
            return (
                <GoneBlock
                    label={strings.event.unavailableLabel}
                    title={strings.event.unavailable}
                    message={strings.event.unavailableMessage}
                    primary={{ label: strings.event.seeEvents, to: app.routes.events() }}
                    secondary={{ label: strings.status.goHome, to: app.routes.home() }}
                />
            );
        case "Failed":
            if (!view.event) return <FailedPage error={view.error} onRetry={() => holder.retry()} />;
            return <EventContent view={view} holder={holder} />;
        default:
            return <EventContent view={view} holder={holder} />;
    }
}

function EventContent({ view, holder }: { view: EventView; holder: EventScreen }) {
    const app = useApp();
    const phone = usePhoneLayout();
    const event = view.event;
    const name = event?.name ?? strings.event.untitled;
    const share = view.shareUrl ? (
        <ShareButton
            url={view.shareUrl}
            title={name}
            label={strings.detail.shareThis(strings.event.thisEvent)}
            phoneIcon="shareNodes"
        />
    ) : undefined;
    return (
        <div className="bd-detail-page">
            <DetailHero className="bd-detail-hero--art">
                <HeroTop
                    crumbs={[
                        { label: strings.navigation.home, to: app.routes.home() },
                        { label: strings.gamingEvents, to: app.routes.events() },
                        { label: name },
                    ]}
                    share={share}
                />
                <div className="bd-detail-lead bd-detail-lead--art">
                    <EventLogo event={event} name={name} />
                    <div className="bd-detail-lead__text">
                        {event && (
                            <HeroTag live={event.status.name === "Live"}>
                                {strings.event.status[event.status.name]}
                            </HeroTag>
                        )}
                        <PageHeading className="bd-detail-title bd-detail-title--event">{name}</PageHeading>
                        {event && <HeroFacts facts={eventFacts(event, phone)} ruled />}
                        {event?.watchUrl && (
                            <div className={phone ? undefined : "bd-detail-actions-row"}>
                                <ExternalButtonLink
                                    href={event.watchUrl}
                                    variant="primary"
                                    size={phone ? "lg" : "md"}
                                    block={phone}
                                    trailingIcon="external"
                                >
                                    {event.status.name === "Upcoming" ? strings.event.openStream : strings.event.watch}
                                </ExternalButtonLink>
                            </div>
                        )}
                    </div>
                </div>
            </DetailHero>
            <FeaturedGames view={view} onRetry={() => holder.retry()} />
        </div>
    );
}

/**
 * The event's logo as its art, or its name over a calendar when it has none. The art is 16:9 until the logo loads and
 * then takes the logo's own ratio, as the event cards do, so a logo of another shape shows whole.
 */
function EventLogo({ event, name }: { event: EventCard | null | undefined; name: string }) {
    const src = event?.logo ? imageSrc(event.logo) : undefined;
    const ratio = useImageRatio(true, src);
    const placeholder = (
        <span className="bd-detail-art__placeholder" aria-hidden="true">
            <Icon name="calendar" size={26} strokeWidth={1.6} />
            <span className="bd-detail-art__name">{name}</span>
        </span>
    );
    return (
        <div className={classes("bd-detail-art", src && "bd-detail-art--image-ratio")} style={ratio.style}>
            {src ? (
                <FallbackImage
                    src={src}
                    fallback={placeholder}
                    onLoad={ratio.onLoad}
                    alt={`${name} key art`}
                    width={448}
                    height={252}
                    decoding="async"
                    fetchPriority="high"
                />
            ) : (
                placeholder
            )}
        </div>
    );
}

/** The day or days, and the time on desktop in the reader's own zone. */
function eventFacts(event: EventCard, phone: boolean): Fact[] {
    const date = event.endDay ? strings.event.dates(event.startDay, event.endDay) : event.startDay;
    const facts: Fact[] = [{ key: "date", label: strings.event.date, value: date }];
    if (event.timeRange) {
        facts.push({
            key: "time",
            label: strings.event.time,
            value: phone ? event.timeRange : strings.event.yourTime(event.timeRange),
        });
    }
    return facts;
}

/** The games the event showed, its note that they come after the show, or why they failed to load. */
function FeaturedGames({ view, onRetry }: { view: EventView; onRetry: () => void }) {
    const titleId = useId();
    const status = view.event?.status.name;
    const failed = view.phase.name === "Failed";
    return (
        <section className="bd-event-body" aria-labelledby={titleId}>
            <div className="bd-count-header">
                <h2 id={titleId} className="bd-section-header__title">
                    {strings.event.featuredGames}
                </h2>
                {!failed && view.games.length > 0 && (
                    <span className="bd-count-header__count">{view.games.length}</span>
                )}
            </div>
            {failed && <FailedSection error={view.error} onRetry={onRetry} />}
            {!failed && view.games.length > 0 && (
                <ul className="bd-event-games">
                    {view.games.map((game, index) => (
                        <li key={game.id}>
                            <GameCover
                                game={game}
                                sizes="(width < 48em) 50vw, 180px"
                                // Two covers fill a phone's width here, twice the size of a shelf's, so the 540 px
                                // size stays: a 264 px cover would show soft.
                                fullSizeOnPhones
                                showLabel={false}
                                lazy={index >= 8}
                            />
                        </li>
                    ))}
                </ul>
            )}
            {!failed && view.games.length === 0 && status !== "Ended" && (
                <div className="bd-empty-panel">
                    <span className="bd-empty-panel__icon" aria-hidden="true">
                        <Icon name="calendar" size={26} strokeWidth={1.7} />
                    </span>
                    <h3 className="bd-empty-panel__title">{strings.event.afterTheShow}</h3>
                    <p className="bd-empty-panel__text">{strings.event.afterTheShowHint}</p>
                </div>
            )}
            {!failed && view.games.length === 0 && status === "Ended" && <EmptySection />}
        </section>
    );
}

function EventSkeleton() {
    const phone = usePhoneLayout();
    return (
        <div className="bd-detail-page">
            <HeroSkeleton art="art" />
            <div className="bd-event-body" aria-hidden="true">
                <Skeleton className="bd-detail-skeleton__heading" />
                <div className="bd-event-games">
                    {["a", "b", "c", "d", "e", "f", "g", "h"].slice(0, phone ? 4 : 8).map((key) => (
                        <CardSkeleton key={key} shape="coverTitle" />
                    ))}
                </div>
            </div>
        </div>
    );
}
