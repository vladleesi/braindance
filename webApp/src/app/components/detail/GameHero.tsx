// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import "./gameHero.css";
import type { GameBadgeView, GamePage, GameScreen, VersionChip } from "braindance";
import { type ReactNode, useState } from "react";
import { Link } from "../../router/Link";
import { PageHeading } from "../../router/PageHeading";
import { BackLink, usePhoneLayout } from "../browse/PageParts";
import { libraryStrings } from "../library/libraryStrings";
import { useMediaQuery } from "../shell/useMediaQuery";
import { Breadcrumb, type Crumb } from "../ui/Breadcrumb";
import { CoverPicture } from "../ui/CoverCard";
import { classes } from "../ui/classes";
import { FallbackPlate } from "../ui/FallbackPlate";
import { imageSrc, imageSrcSet } from "../ui/images";
import { Skeleton } from "../ui/Skeleton";
import { Tag } from "../ui/Tag";
import { detailStrings, gameStrings } from "./detailStrings";
import { GameRow } from "./GameRow";
import { HeroEditions } from "./HeroEditions";
import { PICTURE_MAX_WIDTH, type PicturePlacement } from "./heroPicture";
import { MoreToggle } from "./MoreToggle";
import type { HeroPicture } from "./useHeroPicture";

/** How many platforms show before "+N more" opens the rest. */
const PLATFORMS_SHOWN = 3;

/** A title over this many characters steps down one size, as the design's long-title boards draw it. */
const LONG_TITLE_LENGTH = 40;

/** From 1280 px the scores sit under the cover. A narrower window shows them after the genres. */
const SCORES_UNDER_COVER_QUERY = "(min-width: 80em)";

/**
 * A game's hero in the theme's colours: the key art as a plate across the top with the cover standing on it, and under
 * it, on the page's own colour, the trail, the title, the date and developer, the editions, your row, the platforms and
 * genres, and the scores. Nothing is printed on the picture. A game without key art, or whose art cannot be shown,
 * closes the hero up. The apps and a computer draw the same parts in the same order, and a phone puts Back and Share
 * over the picture, each on its own plate, and the cover beside the title. It stands in an element with the class
 * `bd-game-page`, which holds its sizes.
 */
export function GameHero({
    game,
    picture,
    crumbs,
    share,
    screen,
    waiting = false,
    fold,
    onSelectVersion,
}: {
    game: GamePage;
    picture: HeroPicture;
    crumbs: Crumb[];
    share?: ReactNode;
    screen: GameScreen;
    /** The details are on their way, and [game] holds only its name and cover. */
    waiting?: boolean;
    /** Kotlin's folded row of editions for a phone or a wider window. */
    fold: (phone: boolean) => VersionChip[];
    onSelectVersion: (chip: VersionChip) => void;
}) {
    const phone = usePhoneLayout();
    const scoresUnderCover = useMediaQuery(SCORES_UNDER_COVER_QUERY);
    const { art, placement } = picture;
    const srcSet = art ? imageSrcSet(art) : undefined;
    const tags = heroTags(game.badges);
    const origin = game.origin && (
        <span className="bd-game-origin">
            {gameStrings.relation[game.origin.relation.name](gameStrings.kinds[game.origin.kind.name])}
            <Link to={game.origin.path}>{game.origin.gameName}</Link>
        </span>
    );
    const info = (
        <div className="bd-game-hero__info">
            {waiting ? (
                <Skeleton className="bd-game-skeleton__strap" />
            ) : (
                <Strap releaseDate={game.releaseDate} developer={game.developer} />
            )}
            {game.versions.length > 1 && (
                <HeroEditions versions={game.versions} fold={fold} onSelect={onSelectVersion} />
            )}
            <GameRow screen={screen} name={game.name} image={game.cover} share={share} />
            {waiting ? (
                <Skeleton className="bd-game-skeleton__facts" />
            ) : (
                <Facts key={game.releaseId} platformNames={game.platformNames} genres={game.genres} />
            )}
            {!scoresUnderCover && <Scores badges={game.badges} />}
        </div>
    );
    return (
        <div className="bd-game-hero">
            {art && (
                <div
                    ref={picture.band}
                    // A picture that does not fit keeps its band measured, so a wider window can show it again.
                    className={classes("bd-game-hero__band", !picture.shown && "bd-game-hero__band--off")}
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
                            key={picture.attempt}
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
                            onLoad={picture.onLoad}
                            onError={picture.onError}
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
            {waiting && (
                <p className="bd-visually-hidden" role="status">
                    {detailStrings.loading}
                </p>
            )}
        </div>
    );
}

function boxStyle(placement: PicturePlacement) {
    return {
        left: `${placement.boxLeft}px`,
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

/** The cover, or a plate in its place when the game has none, as adult games never do. */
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
            <span className="bd-visually-hidden">{detailStrings.platforms}: </span>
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
            <Skeleton className="bd-game-skeleton__facts" />
        </div>
    );
    return (
        <div className="bd-game-hero bd-game-hero--skeleton">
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
                {detailStrings.loading}
            </p>
        </div>
    );
}
