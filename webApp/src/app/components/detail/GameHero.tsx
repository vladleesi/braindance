// SPDX-License-Identifier: MPL-2.0

import "../ui/shimmer.css";
import "./gameHero.css";
import type { GameBadgeView, GamePage, GameScreen, VersionChip } from "braindance";
import { type ReactNode, useState } from "react";
import { Link } from "../../router/Link";
import { PageHeading } from "../../router/PageHeading";
import { strings } from "../../strings";
import { BackLink, usePhoneLayout } from "../browse/PageParts";
import { libraryStrings } from "../library/libraryStrings";
import { Breadcrumb, type Crumb } from "../ui/Breadcrumb";
import { CoverPicture } from "../ui/CoverCard";
import { classes } from "../ui/classes";
import { useImageFailures } from "../ui/FallbackImage";
import { FallbackPlate } from "../ui/FallbackPlate";
import { imageSrc, imageSrcSet } from "../ui/images";
import { Skeleton } from "../ui/Skeleton";
import { GameRow } from "./GameRow";
import { HeroEditions } from "./HeroEditions";
import { MoreToggle } from "./MoreToggle";

/** How many platforms show before "+N more" opens the rest. */
const PLATFORMS_SHOWN = 3;

/** A title over this many characters steps down one size, as the design's long-title boards draw it. */
const LONG_TITLE_LENGTH = 40;

/**
 * A game's hero: the key art across the top with the cover reaching up into it, the trail, the title, the date and
 * developer, the editions, your row, the platforms and genres, and the scores. A game without key art, or whose art
 * cannot be shown, closes the hero up on plain Ink. The apps and a computer draw the same parts in the same order, and
 * a phone puts Back and Share over the picture and the cover beside the title.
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
    const tries = useImageFailures(game.backdrop ? imageSrc(game.backdrop) : "");
    const picture = game.backdrop && !tries.failed ? game.backdrop : null;
    const srcSet = picture ? imageSrcSet(picture) : undefined;
    const tags = heroTags(game.badges);
    const origin = game.origin && (
        <span className="bd-game-origin">
            {strings.game.relation[game.origin.relation.name](strings.game.kinds[game.origin.kind.name])}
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
            {phone && <Scores badges={game.badges} />}
        </div>
    );
    return (
        <div className={classes("bd-game-hero", picture && "bd-game-hero--picture")}>
            {picture && (
                <div className="bd-game-hero__picture" aria-hidden="true">
                    <img
                        key={tries.attempt}
                        className="bd-game-hero__art"
                        src={imageSrc(picture)}
                        srcSet={srcSet}
                        sizes={srcSet ? "100vw" : undefined}
                        alt=""
                        // The page's largest image, so the browser fetches it first.
                        fetchPriority="high"
                        decoding="async"
                        onError={tries.fail}
                    />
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
                        {!phone && <Scores badges={game.badges} />}
                    </div>
                    <div className="bd-game-hero__main">
                        <div className="bd-game-hero__head">
                            <div className="bd-game-hero__headline">
                                {!phone && <Breadcrumb items={crumbs} onHero hideCurrent />}
                                {tags.length > 0 && (
                                    <div className="bd-game-tags">
                                        {tags.map((tag) => (
                                            <span key={tag} className="bd-game-tag bd-slant">
                                                <span className="bd-slant__text">{tag}</span>
                                            </span>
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

/** The cover, or its space in Ink when the game has none, as adult games never do. */
function GameCover({ game }: { game: GamePage }) {
    if (!game.cover) return <FallbackPlate seed={String(game.id)} className="bd-game-cover" />;
    return (
        <CoverPicture
            image={game.cover}
            plateSeed={String(game.id)}
            sizes="(width < 48em) 112px, 204px"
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
        if (badge.kind.name === "Adult") return [strings.game.badges.Adult];
        if (badge.kind.name === "Status" && badge.status) return [strings.game.badges[badge.status.name]];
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

/** The platforms as text, and the genres as outlined chips, in one wrapping row. Keyed by the edition, it starts closed. */
function Facts({ platformNames, genres }: { platformNames: string[]; genres: GamePage["genres"] }) {
    if (platformNames.length === 0 && genres.length === 0) return null;
    return (
        <div className="bd-game-facts">
            {platformNames.length > 0 && <Platforms names={platformNames} />}
            {genres.length > 0 && (
                <div className="bd-game-genres">
                    {genres.map((genre) => (
                        <span key={genre.id} className="bd-game-genre">
                            {genre.name}
                        </span>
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
                    <span className="bd-game-score__value">{badge.score}</span>
                    <span className="bd-game-score__label">
                        {badge.kind.name === "CriticScore" ? strings.game.criticScore : strings.game.playerScore}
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
                {strings.detail.loading}
            </p>
        </div>
    );
}
