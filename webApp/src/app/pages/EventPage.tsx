// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { EventCard, EventScreen, EventView } from "braindance";
import { useId } from "react";
import { linkKind } from "../analytics/linkOpens";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { GameCover } from "../components/browse/cards";
import { DatePlate } from "../components/browse/DatePlate";
import { HeadingCount } from "../components/browse/HeadingCount";
import { usePhoneLayout } from "../components/browse/PageParts";
import { ShareButton } from "../components/browse/ShareButton";
import { FailedPage, GoneBlock } from "../components/browse/StatusBlock";
import { shareStrings } from "../components/browse/share";
import { ArtHero, type Fact, HeroFacts, HeroSkeleton } from "../components/detail/DetailParts";
import { eventStrings } from "../components/detail/detailStrings";
import { ExternalButtonLink } from "../components/ui/Button";
import { CardSkeleton } from "../components/ui/CardSkeleton";
import { FallbackImage } from "../components/ui/FallbackImage";
import { FallbackPlate } from "../components/ui/FallbackPlate";
import { Icon } from "../components/ui/Icon";
import { imageSrc, imageSrcSet } from "../components/ui/images";
import { EmptySection, FailedSection } from "../components/ui/SectionNotice";
import { Skeleton } from "../components/ui/Skeleton";
import { Tag } from "../components/ui/Tag";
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
                    label={eventStrings.unavailableLabel}
                    title={eventStrings.unavailable}
                    message={eventStrings.unavailableMessage}
                    primary={{ label: eventStrings.seeEvents, to: app.routes.events() }}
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
    const name = event?.name ?? eventStrings.untitled;
    const share = view.shareUrl ? (
        <ShareButton
            url={view.shareUrl}
            title={name}
            label={shareStrings.shareThis(eventStrings.thisEvent)}
            phoneIcon="shareNodes"
        />
    ) : undefined;
    return (
        <div className="bd-detail-page">
            <ArtHero
                variant="event"
                crumbs={[
                    { label: strings.navigation.home, to: app.routes.home() },
                    { label: strings.gamingEvents, to: app.routes.events() },
                    { label: name },
                ]}
                share={share}
                art={<EventArt event={event} name={name} />}
                tags={event && <StatusTag status={event.status.name} />}
                title={name}
                facts={event && <HeroFacts facts={eventFacts(event, phone)} ruled />}
                action={
                    event?.watchUrl && (
                        <ExternalButtonLink
                            href={event.watchUrl}
                            {...linkKind("event")}
                            variant="primary"
                            size={phone ? "lg" : "md"}
                            block={phone}
                            trailingIcon="external"
                        >
                            {event.status.name === "Upcoming" ? eventStrings.openStream : eventStrings.watch}
                        </ExternalButtonLink>
                    )
                }
            />
            <FeaturedGames view={view} onRetry={() => holder.retry()} />
        </div>
    );
}

/** Live is yellow, and an event still to come or over is a quiet outline. */
function StatusTag({ status }: { status: "Live" | "Upcoming" | "Ended" }) {
    return <Tag tone={status === "Live" ? "yellow" : "outline"}>{eventStrings.status[status]}</Tag>;
}

/** The width of the event page's art: the column's on phones, and 448 px beside the title or above it. */
const LOGO_SIZES = "(width < 37.5em) 100vw, 448px";

/**
 * The event's logo as its art, or the date plate when it has none, or the wide plate when the logo cannot be shown or
 * the event is not known. The art is 16:9, as the event cards are, and a logo of another shape shows whole inside it.
 */
function EventArt({ event, name }: { event: EventCard | null | undefined; name: string }) {
    const src = event?.logo ? imageSrc(event.logo) : undefined;
    const srcSet = event?.logo ? imageSrcSet(event.logo) : undefined;
    const plate = <FallbackPlate shape="wide" seed={name} />;
    return (
        <div className="bd-detail-art bd-detail-art--logo">
            {src ? (
                <FallbackImage
                    src={src}
                    srcSet={srcSet}
                    sizes={srcSet && LOGO_SIZES}
                    fallback={plate}
                    alt={`${name} key art`}
                    width={448}
                    height={252}
                    decoding="async"
                    fetchPriority="high"
                />
            ) : event?.startDateIso ? (
                <DatePlate iso={event.startDateIso} />
            ) : (
                plate
            )}
        </div>
    );
}

/** The day or days, and the time on desktop in the reader's own zone. */
function eventFacts(event: EventCard, phone: boolean): Fact[] {
    const date = event.endDay ? eventStrings.dates(event.startDay, event.endDay) : event.startDay;
    const facts: Fact[] = [{ key: "date", label: eventStrings.date, value: date }];
    if (event.timeRange) {
        facts.push({
            key: "time",
            label: eventStrings.time,
            value: phone ? event.timeRange : eventStrings.yourTime(event.timeRange),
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
                    {eventStrings.featuredGames}
                </h2>
                {!failed && view.games.length > 0 && (
                    <HeadingCount count={view.games.length} word={strings.gamesUnit(view.games.length)} />
                )}
            </div>
            {failed && <FailedSection error={view.error} onRetry={onRetry} />}
            {!failed && view.games.length > 0 && (
                <ul className="bd-event-games">
                    {view.games.map((game, index) => (
                        <li key={game.id}>
                            <GameCover
                                game={game}
                                sizes="(width < 37.5em) 50vw, 180px"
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
                    <h3 className="bd-empty-panel__title">{eventStrings.afterTheShow}</h3>
                    <p className="bd-empty-panel__text">{eventStrings.afterTheShowHint}</p>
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
            <HeroSkeleton />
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
