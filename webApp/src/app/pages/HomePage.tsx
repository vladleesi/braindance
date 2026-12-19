// SPDX-License-Identifier: MPL-2.0

import { HomeSection, type ImageSources, ListKind } from "braindance";
import { useEffect, useMemo } from "react";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { OnTheWayCard, SoonRow } from "../components/browse/ComingSoon";
import { cardSizes, EventArt, GameCover, GiveawayArt } from "../components/browse/cards";
import { Shelf } from "../components/browse/collections";
import { heroCoverPicks } from "../components/browse/heroCovers";
import { usePhoneLayout } from "../components/browse/PageParts";
import { ButtonLink } from "../components/ui/Button";
import { CoverPicture } from "../components/ui/CoverCard";
import { PageHeading } from "../router/PageHeading";
import type { PageProps } from "../router/pages";
import { usePageHolder } from "../router/RouterContext";
import { useDocumentTitle } from "../router/title";
import { strings } from "../strings";

/**
 * Home: the welcome hero, then Popular, the week's releases, Most anticipated, giveaways, and events, each loading and
 * failing on its own in the space it takes, and the features on the way. The holder follows the clock, so it hears when
 * the tab is hidden.
 */
export default function HomePage(_: PageProps) {
    const app = useApp();
    const home = usePageHolder("home", () => app.openHome());
    const view = useObservable(home.state);
    const phone = usePhoneLayout();
    // Three covers from both rows, picked once both have finished loading, and the same for as long as the page lives.
    const covers = useMemo(
        () =>
            view.popular.status.name === "Loading" || view.anticipated.status.name === "Loading"
                ? []
                : heroCoverPicks(view.popular.items, view.anticipated.items, view.coverSeed),
        [view.popular, view.anticipated, view.coverSeed],
    );
    useDocumentTitle(strings.homeDocumentTitle);
    useEffect(() => {
        const onVisibility = () => (document.hidden ? home.pageHidden() : home.pageShown());
        document.addEventListener("visibilitychange", onVisibility);
        return () => document.removeEventListener("visibilitychange", onVisibility);
    }, [home]);
    const { routes } = app;
    const firstLoad = [view.popular, view.releasingThisWeek, view.anticipated, view.giveaways, view.events].every(
        (shelf) => shelf.status.name === "Loading",
    );
    return (
        <div className="bd-page bd-home">
            <p className="bd-visually-hidden" aria-live="polite">
                {firstLoad ? strings.home.loading : ""}
            </p>
            <Hero covers={covers} phone={phone} />
            {phone && (
                <ul className="bd-soon-rows">
                    <SoonRow icon="star" title={strings.soon.recommended} description={strings.soon.recommendedShort} />
                </ul>
            )}
            <Shelf
                title={strings.popularRightNow}
                seeAll={routes.list(ListKind.Popular)}
                status={view.popular.status}
                error={view.popular.error}
                items={view.popular.items}
                itemKey={(game) => game.id}
                onRetry={() => home.retry(HomeSection.Popular)}
                size="cover"
                shape="cover"
                placeholders={7}
            >
                {(game, index) => (
                    <GameCover game={game} rank={index + 1} sizes={cardSizes.shelfCover} lazy={index >= 8} />
                )}
            </Shelf>
            {view.showReleasingThisWeek && (
                <Shelf
                    title={strings.releasingThisWeek}
                    viewAll={routes.releases()}
                    status={view.releasingThisWeek.status}
                    error={view.releasingThisWeek.error}
                    items={view.releasingThisWeek.items}
                    itemKey={(game) => game.id}
                    onRetry={() => home.retry(HomeSection.ReleasingThisWeek)}
                    size="cover"
                    shape="cover"
                    placeholders={7}
                >
                    {(game) => <GameCover game={game} sizes={cardSizes.shelfCover} />}
                </Shelf>
            )}
            <Shelf
                title={strings.mostAnticipated}
                seeAll={routes.list(ListKind.Anticipated)}
                status={view.anticipated.status}
                error={view.anticipated.error}
                items={view.anticipated.items}
                itemKey={(game) => game.id}
                onRetry={() => home.retry(HomeSection.Anticipated)}
                size="coverSmall"
                shape="coverTitle"
                placeholders={8}
            >
                {(game) => <GameCover game={game} sizes={cardSizes.shelfCoverSmall} showLabel={false} />}
            </Shelf>
            <Shelf
                title={strings.home.latestGiveaways}
                seeAll={routes.list(ListKind.Giveaways)}
                status={view.giveaways.status}
                error={view.giveaways.error}
                items={view.giveaways.items}
                itemKey={(giveaway) => giveaway.id}
                onRetry={() => home.retry(HomeSection.Giveaways)}
                size="art"
                shape="art"
                placeholders={4}
            >
                {(giveaway) => <GiveawayArt giveaway={giveaway} />}
            </Shelf>
            <Shelf
                title={strings.gamingEvents}
                seeAll={routes.events()}
                status={view.events.status}
                error={view.events.error}
                items={view.events.items}
                itemKey={(event) => event.id}
                onRetry={() => home.retry(HomeSection.Events)}
                size="art"
                shape="event"
                placeholders={4}
            >
                {(event) => <EventArt event={event} />}
            </Shelf>
            {!phone && (
                <section className="bd-on-the-way" aria-labelledby="bd-on-the-way">
                    <h2 id="bd-on-the-way" className="bd-section-header__title">
                        {strings.home.onTheWay}
                    </h2>
                    <ul className="bd-on-the-way__grid">
                        <OnTheWayCard
                            icon="star"
                            title={strings.soon.recommended}
                            description={strings.soon.recommendedDescription}
                        />
                        <OnTheWayCard
                            icon="news"
                            title={strings.soon.latestNews}
                            description={strings.soon.latestNewsDescription}
                            link={{ to: routes.news(), label: strings.soon.openNews }}
                        />
                    </ul>
                </section>
            )}
        </div>
    );
}

/** The welcome: what Braindance is for, the ways in, and a decorative fan of the first Popular covers once loaded. */
function Hero({ covers, phone }: { covers: ImageSources[]; phone: boolean }) {
    const app = useApp();
    return (
        <section className="bd-hero" aria-label={strings.home.heroLabel}>
            <div className="bd-hero__text">
                <span className="bd-hero__eyebrow">{strings.home.eyebrow}</span>
                <PageHeading className="bd-hero__title">{strings.home.title}</PageHeading>
                <p className="bd-hero__lead">{strings.home.lead}</p>
                <div className="bd-hero__actions">
                    <ButtonLink to={app.routes.discover()} variant="primary" size={phone ? "lg" : "md"} block={phone}>
                        {strings.home.exploreGames}
                    </ButtonLink>
                    {!phone && (
                        <ButtonLink to={app.routes.list(ListKind.Giveaways)} variant="ink">
                            {strings.home.seeGiveaways}
                        </ButtonLink>
                    )}
                </div>
            </div>
            <div className="bd-hero__covers" aria-hidden="true">
                {covers
                    .slice(0, 3)
                    .reverse()
                    .map((cover, index, all) => (
                        <CoverPicture
                            key={cover.src}
                            image={cover}
                            sizes="(width < 48em) 94px, 168px"
                            className={`bd-hero__cover bd-hero__cover--${all.length - index}`}
                            alt=""
                            width={168}
                            height={224}
                            decoding="async"
                        />
                    ))}
            </div>
        </section>
    );
}
