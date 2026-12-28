// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { ListKind } from "braindance";
import { useApp } from "../../bridge/AppContext";
import { Link } from "../../router/Link";
import { strings } from "../../strings";
import { ButtonLink } from "../ui/Button";
import { CoverPicture } from "../ui/CoverCard";
import { PosterHeading } from "../ui/PosterHeading";
import { Tag } from "../ui/Tag";
import { cardStrings, twoDigits } from "./formatting";
import type { HeroCover, HomeHeroModel } from "./heroModel";
import { homeStrings } from "./heroModel";

/**
 * Home's welcome, as the WebHome and WebMHome boards draw it: what Braindance is for, the ways in, what is on it
 * today, and three covers from Popular and Most anticipated, each opening its game and numbered with its real place in
 * its list. The banner is an Ink plate in both themes, so the poster headline's echo never sits on a light surface.
 * The words and the buttons need no data, so they show at once, and only the covers and the counts wait for the
 * sections, in the room they will take. With no cover to show, the covers' block is left out.
 *
 * `webApp/home-frame.html` holds this banner's text while it loads, so the first page shows it before the code arrives.
 * A test keeps the two the same.
 */
export function HomeHero({ hero, phone }: { hero: HomeHeroModel | null; phone: boolean }) {
    return (
        <section className="bd-hero" aria-label={homeStrings.heroLabel}>
            <div className="bd-hero__text">
                <div className="bd-hero__eyebrow">
                    <span>{homeStrings.eyebrow}</span>
                    <span className="bd-hero__rule" aria-hidden="true" />
                </div>
                <HeroLead />
                {hero ? <Today hero={hero} /> : <TodayPlaceholder />}
            </div>
            {!hero && <CoversPlaceholder phone={phone} />}
            {hero && hero.covers.length > 0 && <HeroCovers covers={hero.covers} phone={phone} />}
        </section>
    );
}

function HeroLead() {
    const app = useApp();
    return (
        <div className="bd-hero__lead-block">
            <PosterHeading lines={homeStrings.titleLines} />
            <p className="bd-hero__lead">{homeStrings.lead}</p>
            <div className="bd-hero__actions">
                <ButtonLink to={app.routes.discover()} variant="primary">
                    {homeStrings.exploreGames}
                </ButtonLink>
                <ButtonLink to={app.routes.list(ListKind.Giveaways)} variant="secondary" className="bd-hero__secondary">
                    {homeStrings.seeGiveaways}
                </ButtonLink>
                <div className="bd-hero__about-row">
                    <Link to={app.routes.about()} className="bd-hero__about">
                        {homeStrings.whatIsBraindance}
                    </Link>
                </div>
            </div>
        </div>
    );
}

/** "On Braindance today" with a pulsing plate in the size of each number and label, until the sections answer. */
function TodayPlaceholder() {
    const labels = [homeStrings.outThisWeek, homeStrings.freeGiveaways(0), homeStrings.liveEvents(0)];
    return (
        <div className="bd-hero__today bd-hero__today--loading" aria-hidden="true">
            <span className="bd-hero__today-title">{homeStrings.today}</span>
            <ul className="bd-hero__counts">
                {labels.map((label) => (
                    <li key={label}>
                        <span className="bd-hero__count">
                            <span className="bd-numeral bd-hero__number">{twoDigits(0)}</span>
                            <CountLabel label={label} />
                        </span>
                    </li>
                ))}
            </ul>
        </div>
    );
}

/** The three covers' plates, each with the room of its title and shelf from 600px, until the sections answer. */
function CoversPlaceholder({ phone }: { phone: boolean }) {
    return (
        <ol className="bd-hero__covers" aria-hidden="true">
            {[1, 2, 3].map((place) => (
                <li key={place} className="bd-hero__cover-item">
                    <span className="bd-hero__cover">
                        <span className="bd-hero__art" />
                        {!phone && (
                            <span className="bd-hero__cover-text">
                                <span className="bd-hero__cover-title">&nbsp;</span>
                                <span className="bd-hero__cover-shelf">&nbsp;</span>
                            </span>
                        )}
                    </span>
                </li>
            ))}
        </ol>
    );
}

/**
 * "On Braindance today": the week's releases, the free giveaways and the live events, each opening its page. A count
 * that is unknown or zero is left out, and the row with it when none is left.
 */
function Today({ hero }: { hero: HomeHeroModel }) {
    const { routes } = useApp();
    const counts = [
        { key: "week", count: hero.outThisWeek, label: homeStrings.outThisWeek, to: routes.releases() },
        {
            key: "giveaways",
            count: hero.freeGiveaways,
            label: homeStrings.freeGiveaways(hero.freeGiveaways ?? 0),
            to: routes.list(ListKind.Giveaways),
        },
        {
            key: "events",
            count: hero.liveEvents,
            label: homeStrings.liveEvents(hero.liveEvents ?? 0),
            to: routes.events(),
        },
    ].filter((item) => (item.count ?? 0) > 0);
    if (counts.length === 0) return null;
    return (
        <div className="bd-hero__today">
            <span className="bd-hero__today-title">{homeStrings.today}</span>
            <ul className="bd-hero__counts">
                {counts.map(({ key, count, label, to }) => (
                    <li key={key}>
                        <Link to={to} className="bd-hero__count" aria-label={`${count} ${label}`}>
                            <span className="bd-numeral bd-hero__number">{twoDigits(count ?? 0)}</span>
                            <CountLabel label={label} />
                        </Link>
                    </li>
                ))}
            </ul>
        </div>
    );
}

/** A count's label, with a break after its first word that only phones show, as the WebMHome board writes them. */
function CountLabel({ label }: { label: string }) {
    const space = label.indexOf(" ");
    if (space < 0) return <span className="bd-hero__count-label">{label}</span>;
    return (
        <span className="bd-hero__count-label">
            {label.slice(0, space)}
            <br className="bd-hero__count-break" /> {label.slice(space + 1)}
        </span>
    );
}

/**
 * The three covers, each lower than the one before, with its place in its list and, from 600px, its title and shelf.
 */
function HeroCovers({ covers, phone }: { covers: HeroCover[]; phone: boolean }) {
    return (
        <ol className="bd-hero__covers">
            {covers.map((cover) => {
                const { game, rank } = cover;
                const shelf = cover.anticipated ? strings.mostAnticipated : strings.popularRightNow;
                return (
                    <li key={game.id} className="bd-hero__cover-item">
                        <Link
                            to={game.path}
                            className="bd-hero__cover"
                            aria-label={`${game.title}, ${shelf}, ${cardStrings.rank(rank)}`}
                        >
                            <span className="bd-hero__art">
                                {game.image && (
                                    <CoverPicture
                                        image={game.image}
                                        sizes="(width < 37.5em) 33vw, (width < 56.25em) 116px, (width < 80em) 140px, 176px"
                                        className="bd-hero__image"
                                        alt=""
                                        width={176}
                                        height={235}
                                        decoding="async"
                                    />
                                )}
                                <Tag tone="yellow" rank decorative className="bd-hero__place">
                                    {twoDigits(rank)}
                                </Tag>
                            </span>
                            {!phone && (
                                <span className="bd-hero__cover-text" aria-hidden="true">
                                    <span className="bd-hero__cover-title">{game.title}</span>
                                    <span className="bd-hero__cover-shelf">{shelf}</span>
                                </span>
                            )}
                        </Link>
                    </li>
                );
            })}
        </ol>
    );
}
