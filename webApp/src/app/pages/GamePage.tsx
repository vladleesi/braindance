// SPDX-License-Identifier: MPL-2.0

import { type GamePage as GameDetails, type GameScreen, type GameView, ListKind, type VersionChip } from "braindance";
import { Suspense, useEffect, useState } from "react";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { usePhoneLayout } from "../components/browse/PageParts";
import { ShareButton } from "../components/browse/ShareButton";
import { FailedPage, NotFoundBlock } from "../components/browse/StatusBlock";
import { DetailBody, HeroSkeleton } from "../components/detail/DetailParts";
import { GameHero } from "../components/detail/GameHero";
import {
    GameRail,
    hasRail,
    MediaSection,
    Overview,
    Related,
    SimilarGames,
    Storyline,
    Versions,
} from "../components/detail/GameSections";
import { ErrorBoundary } from "../components/shell/ErrorBoundary";
import { useToast } from "../components/shell/Toast";
import type { Crumb } from "../components/ui/Breadcrumb";
import { classes } from "../components/ui/classes";
import { Skeleton } from "../components/ui/Skeleton";
import { useLingering } from "../components/ui/useLingering";
import type { PageProps } from "../router/pages";
import { useLocation, useOverlay, usePageHolder, useRouter } from "../router/RouterContext";
import { retryableLazy } from "../router/retryableLazy";
import { usePageTitle } from "../router/title";
import { strings } from "../strings";

// The viewer is its own chunk, loaded the first time it opens, and again on the next open after a failed load.
const mediaViewer = retryableLazy(() => import("../components/media/MediaViewer"));

/** How long a version switch's shimmer shows at least, so a switch that is quick still shows that it happened. */
const SWITCH_SHOWN_MS = 600;

/** The overlay name of the media viewer in history. */
const MEDIA_OVERLAY = "media";

/**
 * A game's page: the hero, then editions, overview, media, storyline, related releases, and similar games beside the
 * rail. A version switch happens in place. The media viewer opens over the page in a history entry of its own.
 */
export default function GamePage({ page }: PageProps) {
    const app = useApp();
    const holder = usePageHolder("game", () => app.openGame(page?.id ?? 0));
    const view = useObservable(holder.state);
    usePageTitle(view.title);
    switch (view.phase.name) {
        case "Loading":
            return <GameSkeleton />;
        case "NotFound":
            return <NotFoundBlock />;
        case "Failed":
            return <FailedPage error={view.error} onRetry={() => holder.retry()} />;
        default:
            return view.game ? <GameContent game={view.game} view={view} holder={holder} /> : <GameSkeleton />;
    }
}

function GameContent({ game, view, holder }: { game: GameDetails; view: GameView; holder: GameScreen }) {
    const app = useApp();
    const router = useRouter();
    const { from } = useLocation();
    const { overlay, open, close } = useOverlay();
    const toast = useToast();
    const phone = usePhoneLayout();
    const [selected, setSelected] = useState(0);
    const [autoplay, setAutoplay] = useState(false);
    const index = selected < game.media.length ? selected : 0;
    const switching = useLingering(view.switchingVersion, SWITCH_SHOWN_MS);
    // Only a press of play starts a video: reopening the viewer with Forward shows its still again.
    useEffect(() => {
        if (overlay !== MEDIA_OVERLAY) setAutoplay(false);
    }, [overlay]);

    const selectVersion = (chip: VersionChip) => {
        if (chip.selected) return;
        holder.showVersion(chip.id);
        router.replaceAddress(chip.path);
    };
    const openViewer = (at: number, play: boolean) => {
        setSelected(at);
        setAutoplay(play);
        open(MEDIA_OVERLAY);
    };
    // A viewer whose code could not load closes through history, so Back still leaves the page, and the next open
    // loads it again.
    const viewerFailed = () => {
        mediaViewer.retry();
        close();
        toast(strings.media.notLoaded, "info");
    };
    const MediaViewer = mediaViewer.component;

    const share = game.shareUrl ? (
        <ShareButton
            url={game.shareUrl}
            title={game.name}
            label={strings.detail.shareThis(game.name)}
            phoneIcon="shareNodes"
        />
    ) : undefined;
    const rail = hasRail(game) ? <GameRail game={game} /> : null;
    const versions = game.versions.length > 1 && <Versions versions={game.versions} onSelect={selectVersion} />;
    const overview = (game.summary || game.highlights.length > 0 || game.adult) && <Overview game={game} />;
    const media = game.media.length > 0 && (
        <MediaSection game={game} selected={index} onSelect={setSelected} onOpen={openViewer} />
    );
    return (
        <div className={classes("bd-detail-page", switching && "bd-detail-page--switching")}>
            <GameHero game={game} crumbs={gameCrumbs(app.routes, from, game.name)} share={share} />
            <DetailBody
                busy={view.switchingVersion}
                main={
                    <>
                        {view.switchingVersion && (
                            <p className="bd-visually-hidden" role="status">
                                {strings.detail.updating}
                            </p>
                        )}
                        {versions}
                        {overview}
                        {media}
                        {phone && rail && <div className="bd-rail">{rail}</div>}
                        {game.storyline && <Storyline text={game.storyline} />}
                        {game.related.length > 0 && <Related key={game.releaseId} groups={game.related} />}
                        <SimilarGames similar={view.similar} />
                    </>
                }
                aside={phone ? undefined : rail}
            />
            {overlay === MEDIA_OVERLAY && game.media.length > 0 && (
                <ErrorBoundary fallback={() => null} onError={viewerFailed}>
                    <Suspense fallback={null}>
                        <MediaViewer
                            gameName={game.name}
                            items={game.media}
                            index={index}
                            onIndex={setSelected}
                            autoplay={autoplay}
                            onClose={close}
                        />
                    </Suspense>
                </ErrorBoundary>
            )}
        </div>
    );
}

/** Home or Discover, the list the game was opened from when it was Popular, Most anticipated, or all-time, and the game. */
function gameCrumbs(
    routes: { home(): string; discover(): string; list(kind: ListKind): string },
    from: string | null,
    name: string,
) {
    // Popular of all time is reached from Discover, so its trail starts there.
    const fromAllTime = from === routes.list(ListKind.AllTime);
    const crumbs: Crumb[] = [
        fromAllTime
            ? { label: strings.navigation.discover, to: routes.discover() }
            : { label: strings.navigation.home, to: routes.home() },
    ];
    if (from === routes.list(ListKind.Popular)) crumbs.push({ label: strings.popularRightNow, to: from });
    if (from === routes.list(ListKind.Anticipated)) crumbs.push({ label: strings.mostAnticipated, to: from });
    if (from === routes.list(ListKind.AllTime)) crumbs.push({ label: strings.popularAllTime, to: from });
    crumbs.push({ label: name });
    return crumbs;
}

/** The page while it loads: the hero and the sections in their places, so nothing moves when it arrives. */
function GameSkeleton() {
    const phone = usePhoneLayout();
    return (
        <div className="bd-detail-page">
            <HeroSkeleton art="cover" />
            <DetailBody
                main={
                    <>
                        <Skeleton className="bd-detail-skeleton-block" />
                        <Skeleton shape="art" />
                    </>
                }
                aside={phone ? undefined : <Skeleton className="bd-detail-skeleton-block" />}
            />
        </div>
    );
}
