// SPDX-License-Identifier: MPL-2.0

import type { GameBadgeView, GameListLink, GamePage, GameScreen, ImageSources } from "braindance";
import { Fragment, type ReactNode, useRef, useState } from "react";
import { useApp } from "../../bridge/AppContext";
import { useObservable } from "../../bridge/useObservable";
import { Link } from "../../router/Link";
import { PageHeading } from "../../router/PageHeading";
import { strings } from "../../strings";
import { usePhoneLayout } from "../browse/PageParts";
import { PickerHost, type Standing, usePickerTarget } from "../library/PickerParts";
import type { Crumb } from "../ui/Breadcrumb";
import { Button, ButtonLink } from "../ui/Button";
import { CoverPicture } from "../ui/CoverCard";
import { classes } from "../ui/classes";
import { FallbackPlate } from "../ui/FallbackPlate";
import { Icon } from "../ui/Icon";
import { DetailHero, type Fact, HeroFacts, HeroTag, HeroTop } from "./DetailParts";

/** How many platforms show before "+N" opens the rest. */
const PLATFORMS_SHOWN = 3;

/**
 * A game's hero: its key art behind Ink (or its cover from the side when it has none), the cover, the title with the
 * game a release belongs to, the facts, genres, scores, and the library actions that are coming soon.
 */
export function GameHero({
    game,
    crumbs,
    share,
    screen,
}: {
    game: GamePage;
    crumbs: Crumb[];
    share?: ReactNode;
    screen: GameScreen;
}) {
    const phone = usePhoneLayout();
    const tags = heroTags(game.badges);
    const facts = gameFacts(game);
    const cover = <GameCoverImage game={game} />;
    const heading = <PageHeading className="bd-detail-title">{game.name}</PageHeading>;
    const origin = game.origin && (
        <span className="bd-detail-origin">
            {strings.game.relation[game.origin.relation.name](strings.game.kinds[game.origin.kind.name])}
            <Link to={game.origin.path}>{game.origin.gameName}</Link>
        </span>
    );
    const genres = game.genres.length > 0 && (
        <div className="bd-genres">
            {game.genres.map((genre) => (
                <span key={genre.id} className="bd-genre">
                    {genre.name}
                </span>
            ))}
        </div>
    );
    return (
        <DetailHero backdrop={game.backdrop} coverBackdrop={game.backdrop ? null : game.cover}>
            <HeroTop crumbs={crumbs} share={share} />
            {phone ? (
                <>
                    <div className="bd-detail-lead bd-detail-lead--game">
                        {cover}
                        <div className="bd-detail-lead__text">
                            {tags.map((tag) => (
                                <span key={tag} className="bd-hero-tag bd-hero-tag--phone-small">
                                    {tag}
                                </span>
                            ))}
                            {heading}
                        </div>
                    </div>
                    {origin}
                    {facts.length > 0 && <HeroFacts facts={facts} ruled />}
                    {genres}
                    <Scores badges={game.badges} />
                    <LibraryActions screen={screen} name={game.name} image={game.cover} phone />
                </>
            ) : (
                <div className="bd-detail-lead bd-detail-lead--game">
                    {cover}
                    <div className="bd-detail-lead__text">
                        {tags.map((tag) => (
                            <HeroTag key={tag}>{tag}</HeroTag>
                        ))}
                        <div className="bd-detail-heading">
                            {heading}
                            {origin}
                        </div>
                        {facts.length > 0 && <HeroFacts facts={facts} />}
                        {genres}
                        <div className="bd-detail-actions-row">
                            <Scores badges={game.badges} />
                            <div className="bd-detail-actions">
                                <LibraryActions screen={screen} name={game.name} image={game.cover} phone={false} />
                            </div>
                        </div>
                    </div>
                </div>
            )}
        </DetailHero>
    );
}

/** The cover, or its space in Ink when the game has none, as adult games never do. */
function GameCoverImage({ game }: { game: GamePage }) {
    if (!game.cover) return <FallbackPlate seed={String(game.id)} className="bd-detail-cover" />;
    return (
        <CoverPicture
            image={game.cover}
            plateSeed={String(game.id)}
            sizes="(width < 48em) 112px, 204px"
            className="bd-detail-cover"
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

function gameFacts(game: GamePage): Fact[] {
    const facts: Fact[] = [];
    if (game.releaseDate) facts.push({ key: "release", label: strings.detail.release, value: game.releaseDate });
    if (game.developer) {
        facts.push({
            key: "developer",
            label: strings.detail.developer,
            value: game.developer,
            shape: "clip",
            title: game.developer,
        });
    }
    if (game.platformNames.length > 0) {
        facts.push({
            key: "platforms",
            label: strings.detail.platforms,
            value: <Platforms names={game.platformNames} />,
            shape: "wide",
        });
    }
    return facts;
}

/**
 * The first platforms by name, and "+N" for the rest, which opens them in place. The rest stay in the page while
 * closed, so opening only reveals them: the line keeps its first names and its button, and the new names fade in.
 */
export function Platforms({ names }: { names: string[] }) {
    const [open, setOpen] = useState(false);
    const extra = names.length - PLATFORMS_SHOWN;
    if (extra <= 0) return <>{names.join(", ")}</>;
    return (
        <>
            {names.slice(0, PLATFORMS_SHOWN).join(", ")}
            <span className="bd-platforms__rest" hidden={!open}>
                , {names.slice(PLATFORMS_SHOWN).join(", ")}
            </span>{" "}
            <button
                type="button"
                className="bd-more-toggle"
                aria-expanded={open}
                aria-label={open ? undefined : strings.detail.morePlatformsLabel(extra)}
                onClick={() => setOpen(!open)}
            >
                {open ? strings.detail.platformsLess : strings.detail.morePlatforms(extra)}
            </button>
        </>
    );
}

/** The critics' and players' scores, with a rule between them when both are known. */
function Scores({ badges }: { badges: GameBadgeView[] }) {
    const scores = badges.filter(
        (badge) => (badge.kind.name === "CriticScore" || badge.kind.name === "UserScore") && badge.score != null,
    );
    if (scores.length === 0) return null;
    return (
        <div className="bd-scores">
            {scores.map((badge, index) => (
                <ScoreItem key={badge.kind.name} badge={badge} rule={index > 0} />
            ))}
        </div>
    );
}

function ScoreItem({ badge, rule }: { badge: GameBadgeView; rule: boolean }) {
    return (
        <>
            {rule && <span className="bd-scores__rule" aria-hidden="true" />}
            <div className="bd-score">
                <span className="bd-score__value">{badge.score}</span>
                <span className="bd-score__label">
                    {badge.kind.name === "CriticScore" ? strings.game.criticScore : strings.game.playerScore}
                </span>
            </div>
        </>
    );
}

/** How many lists "On your lists" names before it counts the rest. */
const NAMED_LISTS = 2;

/**
 * The player's lists the game is on, under the library buttons: each a link to its list, the first two by name and the
 * rest as "N more", which opens the picker, where every list the game is on is ticked.
 */
function OnYourLists({ lists, onMore }: { lists: GameListLink[]; onMore: (opener: HTMLButtonElement) => void }) {
    const words = strings.game;
    const named = lists.slice(0, NAMED_LISTS);
    const rest = lists.length - named.length;
    return (
        <p className="bd-on-lists">
            <Icon name="list" size={16} strokeWidth={1.8} />
            <span>
                {words.onLists}{" "}
                {named.map((list, index) => (
                    <Fragment key={list.id}>
                        <Link to={list.path} className="bd-on-lists__link">
                            {list.name}
                        </Link>
                        {index < named.length - 1 ? ", " : rest > 0 ? ` ${words.onListsAnd} ` : ""}
                    </Fragment>
                ))}
                {rest > 0 && (
                    <button
                        type="button"
                        className="bd-on-lists__link bd-on-lists__more"
                        aria-haspopup="dialog"
                        onClick={(event) => onMore(event.currentTarget)}
                    >
                        {words.onListsMore(rest)}
                    </button>
                )}
            </span>
        </p>
    );
}

/**
 * The library buttons. A guest's buttons lead to sign-in. A signed-in player adds the game to the collection through
 * the picker, or toggles the wishlist. A game in the collection shows its status instead, which opens the picker again.
 */
function LibraryActions({
    screen,
    name,
    image,
    phone,
}: {
    screen: GameScreen;
    name: string;
    image: ImageSources | null | undefined;
    phone: boolean;
}) {
    const app = useApp();
    const library = useObservable(screen.library);
    const lists = useObservable(screen.lists);
    const picker = usePickerTarget(screen.picker);
    // The picker hangs under the row of buttons on a computer, as the design draws it, so it stays where it opened
    // when the button's label changes from "Add to collection" to a status.
    const row = useRef<HTMLDivElement>(null);
    const standing: Standing =
        library.kind.name === "InCollection" || library.kind.name === "OnWishlist" ? library.kind.name : "NotInLibrary";
    const status = library.kind.name === "InCollection" ? (library.status?.name ?? null) : null;
    const open = (opener: HTMLButtonElement) =>
        picker.open({ gameId: screen.libraryGameId, name, opener, image, standing, status, row: row.current });
    const intent = picker.prefetch(screen.libraryGameId);
    const size = phone ? "lg" : "md";
    let buttons: ReactNode;
    switch (library.kind.name) {
        case "Unknown":
            buttons = <span className="bd-hero-library-wait" aria-hidden="true" />;
            break;
        case "SignedOut":
            buttons = (
                <>
                    <ButtonLink to={app.routes.signIn()} variant="primary" size={size}>
                        {strings.game.addToCollection}
                    </ButtonLink>
                    {phone ? (
                        <Link
                            to={app.routes.signIn()}
                            className="bd-wish-round"
                            aria-label={strings.game.addToWishlist}
                        >
                            <Icon name="heart" size={20} strokeWidth={1.8} />
                        </Link>
                    ) : (
                        <ButtonLink to={app.routes.signIn()} variant="ink" icon="heart">
                            {strings.game.wishlist}
                        </ButtonLink>
                    )}
                </>
            );
            break;
        case "Failed":
            buttons = (
                <Button variant="ink" icon="retry" onClick={() => screen.retryLibrary()}>
                    {strings.game.libraryUnavailable}
                </Button>
            );
            break;
        case "InCollection":
            buttons = (
                <Button
                    variant="inverse"
                    size={size}
                    icon="check"
                    trailingIcon="chevronDown"
                    aria-haspopup="dialog"
                    aria-label={strings.game.changeStatus(
                        library.status
                            ? strings.libraryNotice.status[library.status.name]
                            : strings.game.addToCollection,
                    )}
                    onClick={(event) => open(event.currentTarget)}
                    {...intent}
                >
                    {library.status ? strings.libraryNotice.status[library.status.name] : strings.game.addToCollection}
                </Button>
            );
            break;
        default: {
            const wished = library.kind.name === "OnWishlist";
            buttons = (
                <>
                    <Button
                        variant="primary"
                        size={size}
                        aria-haspopup="dialog"
                        onClick={(event) => open(event.currentTarget)}
                        {...intent}
                    >
                        {strings.game.addToCollection}
                    </Button>
                    {phone ? (
                        <button
                            type="button"
                            className={classes("bd-wish-round", wished && "is-selected")}
                            aria-label={wished ? strings.game.onWishlist : strings.game.addToWishlist}
                            aria-pressed={wished}
                            onClick={() => screen.toggleWishlist()}
                        >
                            <Icon name="heart" size={20} strokeWidth={1.8} />
                        </button>
                    ) : (
                        <Button
                            variant="ink"
                            icon="heart"
                            aria-pressed={wished}
                            onClick={() => screen.toggleWishlist()}
                        >
                            {wished ? strings.game.onWishlist : strings.game.wishlist}
                        </Button>
                    )}
                </>
            );
        }
    }
    return (
        <>
            <div
                ref={row}
                className={
                    phone ? "bd-detail-phone-actions" : "bd-detail-actions__buttons bd-detail-actions__buttons--tight"
                }
            >
                {buttons}
            </div>
            {lists.length > 0 && library.kind.name !== "SignedOut" && <OnYourLists lists={lists} onMore={open} />}
            <PickerHost picker={screen.picker} commit={picker.commit} target={picker.target} onClose={picker.close} />
        </>
    );
}
