// SPDX-License-Identifier: MPL-2.0

import type { GameBadgeView, GamePage } from "braindance";
import { type ReactNode, useId, useState } from "react";
import { Link } from "../../router/Link";
import { PageHeading } from "../../router/PageHeading";
import { strings } from "../../strings";
import { usePhoneLayout } from "../browse/PageParts";
import { useToast } from "../shell/Toast";
import type { Crumb } from "../ui/Breadcrumb";
import { Button } from "../ui/Button";
import { Icon } from "../ui/Icon";
import { DetailHero, type Fact, HeroFacts, HeroNote, HeroTag, HeroTop } from "./DetailParts";

/** How many platforms show before "+N" opens the rest. */
const PLATFORMS_SHOWN = 3;

/**
 * A game's hero: its key art behind Ink (or its cover from the side when it has none), the cover, the title with the
 * game a release belongs to, the facts, genres, scores, and the library actions that are coming soon.
 */
export function GameHero({ game, crumbs, share }: { game: GamePage; crumbs: Crumb[]; share?: ReactNode }) {
    const phone = usePhoneLayout();
    const noteId = useId();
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
                    <LibraryActions noteId={noteId} phone />
                    <HeroNote id={noteId}>{strings.game.collectionsSoon}</HeroNote>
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
                                <LibraryActions noteId={noteId} phone={false} />
                                <HeroNote id={noteId}>{strings.game.collectionsSoon}</HeroNote>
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
    if (!game.cover) return <span className="bd-detail-cover" aria-hidden="true" />;
    return (
        <img
            className="bd-detail-cover"
            src={game.cover.src}
            srcSet={game.cover.srcSet ?? undefined}
            sizes={game.cover.srcSet ? "(width < 48em) 112px, 204px" : undefined}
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
function Platforms({ names }: { names: string[] }) {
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
                {open ? strings.detail.showLess : strings.detail.morePlatforms(extra)}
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

/** Add to collection and Wishlist: enabled so they can be found, and each says it is coming soon. */
function LibraryActions({ noteId, phone }: { noteId: string; phone: boolean }) {
    const toast = useToast();
    const collection = (
        <Button
            variant="primary"
            size={phone ? "lg" : "md"}
            aria-describedby={noteId}
            onClick={() => toast(strings.game.collectionToast)}
        >
            {strings.game.addToCollection}
        </Button>
    );
    if (phone) {
        return (
            <div className="bd-detail-phone-actions">
                {collection}
                <button
                    type="button"
                    className="bd-wish-round"
                    aria-label={strings.game.addToWishlist}
                    aria-describedby={noteId}
                    onClick={() => toast(strings.game.wishlistToast)}
                >
                    <Icon name="heart" size={20} strokeWidth={1.8} />
                </button>
            </div>
        );
    }
    return (
        <div className="bd-detail-actions__buttons bd-detail-actions__buttons--tight">
            {collection}
            <button
                type="button"
                className="bd-button bd-button--ink"
                aria-describedby={noteId}
                onClick={() => toast(strings.game.wishlistToast)}
            >
                <Icon name="heart" size={18} strokeWidth={1.8} />
                <span className="bd-button__label">{strings.game.wishlist}</span>
            </button>
        </div>
    );
}
