// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { HomeSection, ListKind } from "braindance";
import { type RefObject, useEffect, useMemo, useRef, useState } from "react";
import { useApp, usePreferences } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { OnTheWayCard, SoonRow } from "../components/browse/ComingSoon";
import { cardSizes, EventArt, GameCover, GiveawayArt } from "../components/browse/cards";
import { Shelf } from "../components/browse/collections";
import { DevelopmentNote } from "../components/browse/DevelopmentNote";
import { developmentStage } from "../components/browse/developmentNoteStrings";
import { HomeHero } from "../components/browse/HomeHero";
import { type HomeHeroModel, homeHeroOf } from "../components/browse/heroModel";
import { usePhoneLayout } from "../components/browse/PageParts";
import { ReleasingThisWeek } from "../components/browse/ReleasingThisWeek";
import { LastScene } from "../components/ui/LastScene";
import type { PageProps } from "../router/pages";
import { usePageHolder } from "../router/RouterContext";
import { useDocumentTitle } from "../router/title";
import { strings } from "../strings";

/** Puts focus on the page's heading without scrolling. */
function focusHeading(page: RefObject<HTMLElement | null>) {
    page.current?.querySelector("h1")?.focus({ preventScroll: true });
}

/**
 * Home: the welcome hero with today's counts, the development note until it is closed, then Popular, the week's
 * releases, Most anticipated, giveaways, and events, each loading and failing on its own in the space it takes, the
 * features on the way, and the closing scene. The holder follows the clock, so it hears when the tab is hidden.
 */
export default function HomePage(_: PageProps) {
    const app = useApp();
    const home = usePageHolder("home", () => app.openHome());
    const view = useObservable(home.state);
    const phone = usePhoneLayout();
    const page = useRef<HTMLDivElement>(null);
    // The note does not wait for the sections: it is read from the browser when the page is drawn, so a closed note is
    // never drawn, and an open one holds its place in its final size while the rest loads.
    const note = usePreferences().developmentNote;
    const noteShown = useObservable(note.state) !== developmentStage;
    // Set when the note was closed while the banner's placeholder stood in, whose heading is replaced by the real one.
    const refocus = useRef(false);
    const hideNote = () => {
        note.hide(developmentStage);
        // The close button leaves with the note, so focus goes to the heading it sat under, without scrolling.
        focusHeading(page);
        refocus.current = hero === null;
    };
    useDocumentTitle(strings.homeDocumentTitle);
    useEffect(() => {
        const onVisibility = () => (document.hidden ? home.pageHidden() : home.pageShown());
        document.addEventListener("visibilitychange", onVisibility);
        return () => document.removeEventListener("visibilitychange", onVisibility);
    }, [home]);
    const { routes } = app;
    // A refresh puts the hero's sections back to loading: the hero shown before stays until they answer again.
    const readyHero = useMemo(() => homeHeroOf(view), [view]);
    const [hero, setHero] = useState<HomeHeroModel | null>(readyHero);
    if (readyHero && readyHero !== hero) setHero(readyHero);
    // The placeholder's heading went with the placeholder, and focus fell to the page. It goes to the real heading
    // unless someone has moved it elsewhere since.
    useEffect(() => {
        if (!hero || !refocus.current) return;
        refocus.current = false;
        if (document.activeElement === document.body) focusHeading(page);
    }, [hero]);
    const firstLoad = [view.popular, view.releasingThisWeek, view.anticipated, view.giveaways, view.events].every(
        (shelf) => shelf.status.name === "Loading",
    );
    return (
        <div ref={page} className="bd-page bd-home">
            <p className="bd-visually-hidden" aria-live="polite">
                {firstLoad ? strings.home.loading : ""}
            </p>
            <HomeHero hero={hero} phone={phone} />
            {noteShown && <DevelopmentNote phone={phone} onHide={hideNote} />}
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
                <ReleasingThisWeek
                    status={view.releasingThisWeek.status}
                    error={view.releasingThisWeek.error}
                    days={view.releasingThisWeek.items}
                    total={view.outThisWeek ?? null}
                    onRetry={() => home.retry(HomeSection.ReleasingThisWeek)}
                />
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
            <LastScene />
        </div>
    );
}
