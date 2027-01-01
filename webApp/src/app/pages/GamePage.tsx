// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type GamePage as GameDetails, type GameScreen, type GameView, ListKind, type VersionChip } from "braindance";
import { type ReactNode, Suspense, useEffect, useLayoutEffect, useRef, useState } from "react";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { usePhoneLayout } from "../components/browse/PageParts";
import { ShareButton } from "../components/browse/ShareButton";
import { FailedPage, NotFoundBlock } from "../components/browse/StatusBlock";
import { shareStrings } from "../components/browse/share";
import { detailStrings, mediaStrings } from "../components/detail/detailStrings";
import { GameHero, GameHeroSkeleton } from "../components/detail/GameHero";
import {
    GameRail,
    hasRail,
    MediaSection,
    Overview,
    Related,
    SimilarGames,
    Storyline,
} from "../components/detail/GameSections";
import { useHeroPicture } from "../components/detail/useHeroPicture";
import { ErrorBoundary } from "../components/shell/ErrorBoundary";
import { useToast } from "../components/shell/Toast";
import type { Crumb } from "../components/ui/Breadcrumb";
import { classes } from "../components/ui/classes";
import { FailedSection } from "../components/ui/SectionNotice";
import { Skeleton } from "../components/ui/Skeleton";
import { useDelayed } from "../components/ui/useDelayed";
import { useLingering } from "../components/ui/useLingering";
import type { PageProps } from "../router/pages";
import { useLocation, useOverlay, usePageHolder, useRouter } from "../router/RouterContext";
import { retryableLazy } from "../router/retryableLazy";
import { usePageTitle } from "../router/title";
import { strings } from "../strings";

// The viewer is its own chunk, loaded the first time it opens, and again on the next open after a failed load.
const mediaViewer = retryableLazy(() => import("../components/media/MediaViewer"));

/**
 * How long a version switch may take before the page shows that it is loading: a version the browser has cached
 * arrives sooner and swaps in with no busy state. The same delay as the apps' release skeleton.
 */
const SWITCH_BUSY_AFTER_MS = 150;

/** How long a version switch's shimmer shows at least once it shows, so it never flashes for a frame. */
const SWITCH_SHOWN_MS = 600;

/** The longest a version swap holds the old page on screen for its transition, if the new one never renders. */
const SWAP_TRANSITION_TIMEOUT_MS = 300;

/** Whether a change can cross-fade: the browser has view transitions and the user has not asked for less motion. */
function canCrossFade(): boolean {
    return (
        typeof document.startViewTransition === "function" && !matchMedia("(prefers-reduced-motion: reduce)").matches
    );
}

/** The overlay name of the media viewer in history. */
const MEDIA_OVERLAY = "media";

/**
 * A game's page: the hero with its editions and your row, then the main column (overview, media, storyline, related
 * releases, and similar games) beside the rail. A version switch happens in place. The media viewer opens over the
 * page in a history entry of its own.
 */
export default function GamePage({ page }: PageProps) {
    const app = useApp();
    const holder = usePageHolder("game", () => app.openGame(page?.id ?? 0));
    const view = useObservable(holder.state);
    usePageTitle(view.title);
    if (view.phase.name === "NotFound") return <NotFoundBlock />;
    // One element from the first frame to the loaded page, so the cover and the title stay the same ones.
    if (view.game) return <GameContent game={view.game} view={view} holder={holder} />;
    if (view.phase.name === "Failed") return <FailedPage error={view.error} onRetry={() => holder.retry()} />;
    return <GameSkeleton />;
}

function GameContent({ game, view, holder }: { game: GameDetails; view: GameView; holder: GameScreen }) {
    const app = useApp();
    const router = useRouter();
    const { from } = useLocation();
    const { overlay, open, close } = useOverlay();
    const toast = useToast();
    const phone = usePhoneLayout();
    const picture = useHeroPicture(game.backdrop);
    const [selected, setSelected] = useState(0);
    const [autoplay, setAutoplay] = useState(false);
    const index = selected < game.media.length ? selected : 0;
    const loadingVersion = useDelayed(view.switchingVersion, SWITCH_BUSY_AFTER_MS);
    const switching = useLingering(loadingVersion, SWITCH_SHOWN_MS);
    // A loaded version's swap in progress: the release it shows and the end of its transition, once React renders it.
    const pendingSwap = useRef<{ releaseId: number; finish: () => void } | null>(null);
    useLayoutEffect(() => {
        if (pendingSwap.current?.releaseId === game.releaseId) pendingSwap.current.finish();
    }, [game.releaseId]);
    // Only a press of play starts a video: reopening the viewer with Forward shows its still again.
    useEffect(() => {
        if (overlay !== MEDIA_OVERLAY) setAutoplay(false);
    }, [overlay]);

    const selectVersion = (chip: VersionChip) => {
        if (chip.selected) return;
        router.replaceAddress(chip.path);
        if (!holder.isVersionLoaded(chip.id) || !canCrossFade()) {
            holder.showVersion(chip.id);
            return;
        }
        // A version this page has loaded shows at once, so it cross-fades in instead of flashing a busy state. The
        // browser keeps the old page on screen until React has rendered the new one, or the timeout passes.
        document.startViewTransition(
            () =>
                new Promise<void>((resolve) => {
                    const timer = setTimeout(resolve, SWAP_TRANSITION_TIMEOUT_MS);
                    pendingSwap.current = {
                        releaseId: chip.id,
                        finish: () => {
                            clearTimeout(timer);
                            pendingSwap.current = null;
                            resolve();
                        },
                    };
                    holder.showVersion(chip.id);
                }),
        );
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
        toast(mediaStrings.notLoaded, "info");
    };
    const MediaViewer = mediaViewer.component;

    const share = game.shareUrl ? (
        <ShareButton
            url={game.shareUrl}
            title={game.name}
            label={shareStrings.shareThis(game.name)}
            phoneIcon="shareNodes"
        />
    ) : undefined;
    const waiting = view.phase.name === "Loading";
    const failed = view.phase.name === "Failed";
    const rail = hasRail(game) ? <GameRail game={game} /> : null;
    const overview = (game.summary || game.adult) && <Overview game={game} />;
    const media = game.media.length > 0 && (
        <MediaSection game={game} selected={index} onSelect={setSelected} onOpen={openViewer} />
    );
    return (
        <div
            className={classes(
                "bd-detail-page",
                "bd-game-page",
                // Until the details say otherwise the picture keeps its place, so the cover and the title stay in theirs.
                (picture.shown || game.expectsBackdrop) && "bd-game-page--picture",
                (rail || waiting) && !phone && "bd-game-page--side",
                waiting && "bd-game-page--waiting",
                switching && "bd-detail-page--switching",
            )}
            style={picture.style}
        >
            <GameHero
                game={game}
                picture={picture}
                crumbs={gameCrumbs(app.routes, from, game.name)}
                share={share}
                screen={holder}
                waiting={waiting}
                fold={(compact) => game.foldedVersions(compact)}
                onSelectVersion={selectVersion}
            />
            <GameBody
                busy={loadingVersion || waiting}
                main={
                    <>
                        {waiting && <BodySkeleton />}
                        {failed && <FailedSection error={view.error} onRetry={() => holder.retry()} />}
                        {loadingVersion && (
                            <p className="bd-visually-hidden" role="status">
                                {detailStrings.updating}
                            </p>
                        )}
                        {overview}
                        {media}
                        {game.storyline && <Storyline text={game.storyline} />}
                        {phone && rail && <div className="bd-rail">{rail}</div>}
                        {game.related.length > 0 && <Related key={game.releaseId} groups={game.related} />}
                        {!failed && <SimilarGames similar={view.similar} />}
                    </>
                }
                aside={phone ? undefined : waiting ? <RailSkeleton /> : rail}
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

/**
 * The page under the hero: the main column and, on a computer, the side rail, which scrolls with the page like the rest
 * of it. From 1360 px the rail stands beside the hero's text too.
 */
function GameBody({ main, aside, busy }: { main: ReactNode; aside?: ReactNode; busy: boolean }) {
    return (
        <div className="bd-detail-body" aria-busy={busy || undefined}>
            <div className="bd-detail-main">{main}</div>
            {aside && <aside className="bd-detail-aside">{aside}</aside>}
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

/** The page of a game no list has shown, as after a reload, while it loads: the hero and the sections in their places, so nothing moves when it arrives. */
function GameSkeleton() {
    const phone = usePhoneLayout();
    return (
        <div
            className={classes(
                "bd-detail-page",
                "bd-game-page",
                "bd-game-page--picture",
                !phone && "bd-game-page--side",
            )}
        >
            <GameHeroSkeleton />
            <div className="bd-detail-body">
                <div className="bd-detail-main">
                    <BodySkeleton />
                </div>
                {!phone && (
                    <aside className="bd-detail-aside">
                        <RailSkeleton />
                    </aside>
                )}
            </div>
        </div>
    );
}

/** The overview's and the media's places. */
function BodySkeleton() {
    return (
        <>
            <Skeleton className="bd-detail-skeleton-block" />
            <Skeleton shape="art" />
        </>
    );
}

function RailSkeleton() {
    return <Skeleton className="bd-detail-skeleton-block" />;
}
