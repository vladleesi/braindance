// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { EventCard } from "braindance";
import { useId } from "react";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { cardSizes, EventArt } from "../components/browse/cards";
import { CardGrid, GridSkeleton } from "../components/browse/collections";
import { eventsStrings, groupEvents } from "../components/browse/groupEvents";
import { HeadingCount } from "../components/browse/HeadingCount";
import { BackBar, PageTitleRow, PhoneHead, usePhoneLayout } from "../components/browse/PageParts";
import { ShareButton } from "../components/browse/ShareButton";
import { FailedPage } from "../components/browse/StatusBlock";
import { EmptySection } from "../components/ui/SectionNotice";
import type { PageProps } from "../router/pages";
import { usePageHolder } from "../router/RouterContext";
import { usePageTitle } from "../router/title";
import { strings } from "../strings";

/** Gaming events: those live or still to come, then those that ended, in the API's order. */
export default function EventsPage(_: PageProps) {
    const app = useApp();
    const events = usePageHolder("events", () => app.openEvents());
    const view = useObservable(events.state);
    const phone = usePhoneLayout();
    const title = strings.gamingEvents;
    usePageTitle(title);
    if (view.phase.name === "Failed") return <FailedPage error={view.error} onRetry={() => events.retry()} />;
    const { current, past } = groupEvents(view.events);
    const share = view.shareUrl ? <ShareButton url={view.shareUrl} title={title} inTitleRow /> : undefined;
    const trail = [{ label: strings.navigation.home, to: app.routes.home() }, { label: title }];
    return (
        <div className="bd-page bd-list-page bd-events-page">
            {phone ? (
                <>
                    <BackBar title={title} action={share} />
                    <PhoneHead trail={trail} />
                </>
            ) : (
                <PageTitleRow title={title} action={share} trail={trail} />
            )}
            {view.phase.name === "Loading" && (
                <>
                    <p className="bd-visually-hidden" role="status">
                        {eventsStrings.loading}
                    </p>
                    <GridSkeleton kind="art" shape="event" count={phone ? 3 : 8} />
                </>
            )}
            {view.phase.name === "Empty" && <EmptySection />}
            {view.phase.name === "Ready" && (
                <>
                    <EventSection
                        title={eventsStrings.liveAndUpcoming}
                        events={current}
                        emptyMessage={eventsStrings.noLiveOrUpcoming}
                    />
                    {past.length > 0 && <EventSection title={eventsStrings.past} events={past} />}
                </>
            )}
        </div>
    );
}

function EventSection({ title, events, emptyMessage }: { title: string; events: EventCard[]; emptyMessage?: string }) {
    const id = useId();
    return (
        <section className="bd-event-section" aria-labelledby={id}>
            <div className="bd-count-header">
                <h2 id={id} className="bd-section-header__title">
                    {title}
                </h2>
                {events.length > 0 && (
                    <HeadingCount count={events.length} word={eventsStrings.countUnit(events.length)} />
                )}
            </div>
            {events.length > 0 ? (
                <CardGrid items={events} itemKey={(event) => event.id} kind="art">
                    {(event, index) => <EventArt event={event} sizes={cardSizes.eventGrid} lazy={index >= 8} />}
                </CardGrid>
            ) : (
                <EmptySection {...(emptyMessage ? { message: emptyMessage } : {})} />
            )}
        </section>
    );
}
