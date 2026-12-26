// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import "./gameHero.css";
import type { GameBadgeView, GamePage, GameScreen, VersionChip } from "braindance";
import { type CSSProperties, type ReactNode, type SyntheticEvent, useLayoutEffect, useRef, useState } from "react";
import { Link } from "../../router/Link";
import { PageHeading } from "../../router/PageHeading";
import { strings } from "../../strings";
import { BackLink, usePhoneLayout } from "../browse/PageParts";
import { libraryStrings } from "../library/libraryStrings";
import { useMediaQuery } from "../shell/useMediaQuery";
import { Breadcrumb, type Crumb } from "../ui/Breadcrumb";
import { CoverPicture } from "../ui/CoverCard";
import { classes } from "../ui/classes";
import { useImageFailures } from "../ui/FallbackImage";
import { FallbackPlate } from "../ui/FallbackPlate";
import { imageSrc, imageSrcSet } from "../ui/images";
import { Skeleton } from "../ui/Skeleton";
import { Tag } from "../ui/Tag";
import { gameStrings } from "./detailStrings";
import { GameRow } from "./GameRow";
import { HeroEditions } from "./HeroEditions";
import {
    type HeroMeasures,
    ownSize,
    PICTURE_MAX_WIDTH,
    type PicturePlacement,
    placePicture,
    plateRoom,
} from "./heroPicture";
import { MoreToggle } from "./MoreToggle";

/** How many platforms show before "+N more" opens the rest. */
const PLATFORMS_SHOWN = 3;

/** A title over this many characters steps down one size, as the design's long-title boards draw it. */
const LONG_TITLE_LENGTH = 40;

/** From 1280 px the scores sit under the cover. A narrower window shows them after the genres. */
const SCORES_UNDER_COVER_QUERY = "(min-width: 80em)";

/**
 * A game's hero: the key art as a plate across the top with the cover standing on it, and under it, on Ink, the trail,
 * the title, the date and developer, the editions, your row, the platforms and genres, and the scores. Nothing is printed
 * on the picture. A game without key art, or whose art cannot be shown, closes the hero up on plain Ink. The apps and a
 * computer draw the same parts in the same order, and a phone puts Back and Share over the picture, each on its own
 * plate, and the cover beside the title.
 */
export function GameHero({
    game,
    crumbs,
    share,
    screen,
    fold,
    onSelectVersion,
}: {
    game: GamePage;
    crumbs: Crumb[];
    share?: ReactNode;
    screen: GameScreen;
    /** Kotlin's folded row of editions for a phone or a wider window. */
    fold: (phone: boolean) => VersionChip[];
    onSelectVersion: (chip: VersionChip) => void;
}) {
    const phone = usePhoneLayout();
    const scoresUnderCover = useMediaQuery(SCORES_UNDER_COVER_QUERY);
    const tries = useImageFailures(game.backdrop ? imageSrc(game.backdrop) : "");
    const art = game.backdrop && !tries.failed ? game.backdrop : null;
    const srcSet = art ? imageSrcSet(art) : undefined;
    const { band, placement, onLoad } = usePicturePlacement(art ? imageSrc(art) : "", phone);
    // Until the picture has loaded the hero keeps its place, as most pictures fit. One that does not fit closes the
    // hero up as a failed one does.
    const picture = art && placement?.mode !== "none" ? art : null;
    const tags = heroTags(game.badges);
    const origin = game.origin && (
        <span className="bd-game-origin">
            {gameStrings.relation[game.origin.relation.name](gameStrings.kinds[game.origin.kind.name])}
            <Link to={game.origin.path}>{game.origin.gameName}</Link>
        </span>
    );
    const info = (
        <div className="bd-game-hero__info">
            <Strap releaseDate={game.releaseDate} developer={game.developer} />
            {game.versions.length > 1 && (
                <HeroEditions versions={game.versions} fold={fold} onSelect={onSelectVersion} />
            )}
            <GameRow screen={screen} name={game.name} image={game.cover} share={share} />
            <Facts key={game.releaseId} platformNames={game.platformNames} genres={game.genres} />
            {!scoresUnderCover && <Scores badges={game.badges} />}
        </div>
    );
    return (
        <div
            className={classes("bd-game-hero", picture && "bd-game-hero--picture")}
            style={
                placement?.plateWidth
                    ? ({ "--bd-game-plate": `${placement.plateWidth}px` } as CSSProperties)
                    : undefined
            }
        >
            {art && (
                <div
                    ref={band}
                    // A picture that does not fit keeps its band measured, so a wider window can show it again.
                    className={classes("bd-game-hero__band", !picture && "bd-game-hero__band--off")}
                    aria-hidden="true"
                >
                    <div
                        className={classes(
                            "bd-game-hero__picture",
                            placement && `bd-game-hero__picture--${placement.mode}`,
                            placement?.capped && "bd-game-hero__picture--capped",
                        )}
                        style={placement ? boxStyle(placement) : undefined}
                    >
                        <img
                            key={tries.attempt}
                            className="bd-game-hero__art"
                            src={imageSrc(art)}
                            srcSet={srcSet}
                            sizes={srcSet ? `min(100vw, ${PICTURE_MAX_WIDTH}px)` : undefined}
                            alt=""
                            // The page's largest image, so the browser fetches it first.
                            fetchPriority="high"
                            decoding="async"
                            // A picture that does not fit stays hidden. A visible child would show through its hidden band.
                            style={placement && placement.mode !== "none" ? artStyle(placement) : undefined}
                            onLoad={onLoad}
                            onError={tries.fail}
                        />
                    </div>
                </div>
            )}
            <div className="bd-game-hero__inner">
                {phone && (
                    <div className="bd-game-top">
                        <BackLink />
                        {share}
                    </div>
                )}
                <div className="bd-game-hero__lead">
                    <div className="bd-game-hero__side">
                        <GameCover game={game} />
                        {scoresUnderCover && <Scores badges={game.badges} />}
                    </div>
                    <div className="bd-game-hero__main">
                        <div className="bd-game-hero__head">
                            <div className="bd-game-hero__headline">
                                {!phone && <Breadcrumb items={crumbs} hideCurrent />}
                                {tags.length > 0 && (
                                    <div className="bd-game-tags">
                                        {tags.map((tag) => (
                                            <Tag key={tag}>{tag}</Tag>
                                        ))}
                                    </div>
                                )}
                                <PageHeading
                                    className={classes(
                                        "bd-game-title",
                                        game.name.length > LONG_TITLE_LENGTH && "bd-game-title--long",
                                    )}
                                    title={game.name}
                                >
                                    {game.name}
                                </PageHeading>
                                {origin}
                            </div>
                        </div>
                        {!phone && info}
                    </div>
                </div>
                {phone && info}
            </div>
        </div>
    );
}

/** The queries where the hero's custom properties change, in em as the stylesheet's are. */
const MEASURE_QUERIES = ["(width < 80em)", "(width < 56.25em)", "(width < 37.5em)", "(width < 22.5em)"];

/** The hero's side padding, cover width and column gap as the stylesheet sets them for this window. */
function readMeasures(band: HTMLElement): HeroMeasures {
    const style = getComputedStyle(band);
    const read = (name: string) => Number.parseFloat(style.getPropertyValue(name)) || 0;
    return {
        padding: read("--bd-game-pad"),
        coverWidth: read("--bd-game-cover-width"),
        gap: read("--bd-game-gap"),
        grows: style.getPropertyValue("--bd-game-grows").trim() === "1",
    };
}

/**
 * Where the picture goes in the hero's band, by the hero scaling guide: measured from the loaded file, the band's size
 * and the stylesheet's own padding, cover and gap, and again when the window changes. Those come from the band's
 * computed custom properties and not from widths in code, because the stylesheet switches them in em and a larger text
 * size moves the switch without moving the band. Until the picture loads there is no placement and the image stays
 * hidden. A retry's new image reports its own load.
 */
function usePicturePlacement(source: string, phone: boolean) {
    const band = useRef<HTMLDivElement>(null);
    const [natural, setNatural] = useState<{ source: string; width: number; height: number } | null>(null);
    const [size, setSize] = useState<{
        width: number;
        height: number;
        room: number;
        measures: HeroMeasures;
    } | null>(null);
    const hasArt = source !== "";
    useLayoutEffect(() => {
        const element = band.current;
        if (!element || !hasArt) return;
        const measure = () =>
            setSize((before) => {
                const next = {
                    width: element.clientWidth,
                    height: element.clientHeight,
                    room: plateRoom(window.innerHeight),
                    measures: readMeasures(element),
                };
                const same =
                    before?.width === next.width &&
                    before.height === next.height &&
                    before.room === next.room &&
                    before.measures.grows === next.measures.grows &&
                    before.measures.padding === next.measures.padding &&
                    before.measures.coverWidth === next.measures.coverWidth &&
                    before.measures.gap === next.measures.gap;
                return same ? before : next;
            });
        measure();
        // Every browser the app supports has it. The guard is for test runners without one.
        const observer = typeof ResizeObserver === "undefined" ? undefined : new ResizeObserver(measure);
        observer?.observe(element);
        const lists = MEASURE_QUERIES.map((query) => window.matchMedia(query));
        for (const list of lists) list.addEventListener("change", measure);
        // A taller window can give the picture more room without changing the band it has now.
        window.addEventListener("resize", measure);
        return () => {
            observer?.disconnect();
            for (const list of lists) list.removeEventListener("change", measure);
            window.removeEventListener("resize", measure);
        };
    }, [hasArt]);
    const onLoad = (event: SyntheticEvent<HTMLImageElement>) => {
        const image = event.currentTarget;
        const drawnFor = Math.min(window.innerWidth, PICTURE_MAX_WIDTH);
        const { width, height } = image.srcset
            ? ownSize(image.naturalWidth, image.naturalHeight, drawnFor)
            : { width: image.naturalWidth, height: image.naturalHeight };
        setNatural({ source, width, height });
    };
    const loaded = natural?.source === source ? natural : null;
    const placement: PicturePlacement | null =
        loaded && size
            ? placePicture({
                  width: size.width,
                  band: size.height,
                  room: size.room,
                  pictureWidth: loaded.width,
                  pictureHeight: loaded.height,
                  phone,
                  measures: size.measures,
              })
            : null;
    return { band, placement, onLoad };
}

function boxStyle(placement: PicturePlacement) {
    return {
        left: `${placement.boxLeft}px`,
        top: `${placement.boxTop}px`,
        width: `${placement.boxWidth}px`,
        height: `${placement.boxHeight}px`,
    };
}

function artStyle(placement: PicturePlacement) {
    return {
        left: `${placement.left}px`,
        top: `${placement.top}px`,
        width: `${placement.width}px`,
        height: `${placement.height}px`,
        visibility: "visible" as const,
    };
}

/** The cover, or its space in Ink when the game has none, as adult games never do. */
function GameCover({ game }: { game: GamePage }) {
    if (!game.cover) return <FallbackPlate seed={String(game.id)} className="bd-game-cover" />;
    return (
        <CoverPicture
            image={game.cover}
            plateSeed={String(game.id)}
            sizes="(width < 22.5em) 96px, (width < 37.5em) 112px, (width < 56.25em) 150px, (width < 80em) 180px, 204px"
            className="bd-game-cover"
            alt={`${game.name} cover`}
            width={204}
            height={272}
            decoding="async"
        />
    );
}

/** The labels over the title: adult, and a development or store status such as Early access. */
function heroTags(badges: GameBadgeView[]): string[] {
    return badges.flatMap((badge) => {
        if (badge.kind.name === "Adult") return [gameStrings.badges.Adult];
        if (badge.kind.name === "Status" && badge.status) return [gameStrings.badges[badge.status.name]];
        return [];
    });
}

/**
 * The date and the developer in capitals, then a rule to the end of the line. Either alone shows alone, and a game
 * with neither shows no line. Screen readers read a sentence instead of the capitals and the slash.
 */
function Strap({
    releaseDate,
    developer,
}: {
    releaseDate: string | null | undefined;
    developer: string | null | undefined;
}) {
    const words = libraryStrings.hero;
    if (!releaseDate && !developer) return null;
    const text = [releaseDate, developer].filter(Boolean).join(" / ");
    const spoken =
        releaseDate && developer
            ? words.releasedDeveloped(releaseDate, developer)
            : releaseDate
              ? words.released(releaseDate)
              : words.developedBy(developer ?? "");
    return (
        <p className="bd-game-strap">
            <span className="bd-visually-hidden">{spoken}</span>
            <span className="bd-game-strap__text" title={text} aria-hidden="true">
                {text}
            </span>
            <span className="bd-game-strap__rule" aria-hidden="true" />
        </p>
    );
}

/** The platforms as text, and the genres as outline tags, in one wrapping row. Keyed by the edition, it starts closed. */
function Facts({ platformNames, genres }: { platformNames: string[]; genres: GamePage["genres"] }) {
    if (platformNames.length === 0 && genres.length === 0) return null;
    return (
        <div className="bd-game-facts">
            {platformNames.length > 0 && <Platforms names={platformNames} />}
            {genres.length > 0 && (
                <div className="bd-game-genres">
                    {genres.map((genre) => (
                        <Tag key={genre.id}>{genre.name}</Tag>
                    ))}
                </div>
            )}
        </div>
    );
}

/**
 * The first platforms by name, and "+N more" for the rest, which opens them in place as more text, with "Show less"
 * after the last name. The focus stays on the pill.
 */
export function Platforms({ names }: { names: string[] }) {
    const [open, setOpen] = useState(false);
    const hidden = names.length - PLATFORMS_SHOWN;
    const shown = open || hidden <= 0 ? names : names.slice(0, PLATFORMS_SHOWN);
    return (
        <p className="bd-game-platforms">
            <span className="bd-visually-hidden">{strings.detail.platforms}: </span>
            {shown.join(", ")}
            {hidden > 0 && (
                <MoreToggle
                    hidden={hidden}
                    expanded={open}
                    label={libraryStrings.hero.morePlatforms(hidden)}
                    onToggle={() => setOpen(!open)}
                />
            )}
        </p>
    );
}

/** The critics' and players' scores in italic numbers, with a rule between them when both are known. */
function Scores({ badges }: { badges: GameBadgeView[] }) {
    const scores = badges.filter(
        (badge) => (badge.kind.name === "CriticScore" || badge.kind.name === "UserScore") && badge.score != null,
    );
    if (scores.length === 0) return null;
    return (
        <div className="bd-game-scores">
            {scores.map((badge) => (
                <div key={badge.kind.name} className="bd-game-score">
                    <span className="bd-numeral bd-game-score__value">{badge.score}</span>
                    <span className="bd-game-score__label">
                        {badge.kind.name === "CriticScore" ? gameStrings.criticScore : gameStrings.playerScore}
                    </span>
                </div>
            ))}
        </div>
    );
}

/** The page while it loads: the hero's shape in placeholders, so nothing moves when the page arrives. */
export function GameHeroSkeleton() {
    const phone = usePhoneLayout();
    const info = (
        <div className="bd-game-hero__info">
            <Skeleton className="bd-game-skeleton__strap" />
            <div className="bd-game-row__pills">
                <span className="bd-skeleton bd-game-wait" />
                <span className="bd-skeleton bd-game-wait bd-game-wait--short" />
            </div>
        </div>
    );
    return (
        <div className="bd-game-hero bd-game-hero--skeleton bd-game-hero--picture">
            <div className="bd-game-hero__inner">
                {phone && <div className="bd-game-top" />}
                <div className="bd-game-hero__lead">
                    <div className="bd-game-hero__side">
                        <Skeleton className="bd-game-skeleton__cover" />
                    </div>
                    <div className="bd-game-hero__main">
                        <div className="bd-game-hero__head">
                            <div className="bd-game-hero__headline">
                                <Skeleton className="bd-game-skeleton__title" />
                            </div>
                        </div>
                        {!phone && info}
                    </div>
                </div>
                {phone && info}
            </div>
            <p className="bd-visually-hidden" role="status">
                {strings.detail.loading}
            </p>
        </div>
    );
}
