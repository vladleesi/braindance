// SPDX-License-Identifier: MPL-2.0

import { ListKind } from "braindance";
import { useApp } from "../../bridge/AppContext";
import { Link } from "../../router/Link";
import { PageHeading } from "../../router/PageHeading";
import { strings } from "../../strings";
import { ButtonLink } from "../ui/Button";
import { CoverPicture } from "../ui/CoverCard";
import { ExternalLink } from "../ui/TextLink";
import type { HeroCover, HomeHeroModel } from "./heroModel";
import "./homeHero.css";

/** A count as the hero writes it, in two digits: 06, 10. */
const twoDigits = (count: number) => String(count).padStart(2, "0");

/**
 * Home's welcome, as the WebHome and WebMHome boards draw it: what Braindance is for, the ways in, what is on it
 * today, and three covers from Popular and Most anticipated, each opening its game. The banner follows the theme. Until
 * its sections answer, it holds its place as one placeholder, as the loading board does.
 */
export function HomeHero({ hero, phone }: { hero: HomeHeroModel | null; phone: boolean }) {
    if (!hero) {
        return (
            <div className="bd-hero-placeholder bd-skeleton">
                <PageHeading className="bd-visually-hidden">{strings.home.title}</PageHeading>
            </div>
        );
    }
    return (
        <section className="bd-hero" aria-label={strings.home.heroLabel}>
            <div className="bd-hero__text">
                <div className="bd-hero__eyebrow">
                    <span>{strings.home.eyebrow}</span>
                    <span className="bd-hero__rule" aria-hidden="true" />
                </div>
                <HeroLead phone={phone} />
                <Today hero={hero} />
            </div>
            <HeroCovers covers={hero.covers} phone={phone} />
        </section>
    );
}

function HeroLead({ phone }: { phone: boolean }) {
    const app = useApp();
    const about = (
        <ExternalLink href={app.links.about} arrow={false} className="bd-hero__about">
            {strings.home.whatIsBraindance}
        </ExternalLink>
    );
    return (
        <div className="bd-hero__lead-block">
            <PageHeading className="bd-hero__title">{strings.home.title}</PageHeading>
            <p className="bd-hero__lead">{strings.home.lead}</p>
            <div className="bd-hero__actions">
                <ButtonLink to={app.routes.discover()} variant="primary">
                    {strings.home.exploreGames}
                </ButtonLink>
                <ButtonLink to={app.routes.list(ListKind.Giveaways)} variant="secondary" className="bd-hero__secondary">
                    {strings.home.seeGiveaways}
                </ButtonLink>
                {!phone && about}
            </div>
            {phone && <div className="bd-hero__about-row">{about}</div>}
        </div>
    );
}

/**
 * "On Braindance today": the week's releases, the free giveaways and the live events, each opening its page. A count
 * that is unknown or zero is left out, and the row with it when none is left.
 */
function Today({ hero }: { hero: HomeHeroModel }) {
    const { routes } = useApp();
    const counts = [
        { key: "week", count: hero.outThisWeek, label: strings.home.outThisWeek, to: routes.releases() },
        {
            key: "giveaways",
            count: hero.freeGiveaways,
            label: strings.home.freeGiveaways(hero.freeGiveaways ?? 0),
            to: routes.list(ListKind.Giveaways),
        },
        {
            key: "events",
            count: hero.liveEvents,
            label: strings.home.liveEvents(hero.liveEvents ?? 0),
            to: routes.events(),
        },
    ].filter((item) => (item.count ?? 0) > 0);
    if (counts.length === 0) return null;
    return (
        <div className="bd-hero__today">
            <span className="bd-hero__today-title">{strings.home.today}</span>
            <ul className="bd-hero__counts">
                {counts.map(({ key, count, label, to }) => (
                    <li key={key}>
                        <Link to={to} className="bd-hero__count" aria-label={`${count} ${label}`}>
                            <span className="bd-hero__number">{twoDigits(count ?? 0)}</span>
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

/** The three covers, each lower than the one before, with its place and, on wider screens, its title and shelf. */
function HeroCovers({ covers, phone }: { covers: HeroCover[]; phone: boolean }) {
    return (
        <ol className="bd-hero__covers">
            {covers.map((cover, index) => {
                const { game } = cover;
                const shelf = cover.anticipated ? strings.mostAnticipated : strings.popularRightNow;
                return (
                    <li key={game.id} className="bd-hero__cover-item">
                        <Link to={game.path} className="bd-hero__cover" aria-label={`${game.title}, ${shelf}`}>
                            <span className="bd-hero__art">
                                {game.image && (
                                    <CoverPicture
                                        image={game.image}
                                        sizes="(width < 48em) 33vw, 176px"
                                        className="bd-hero__image"
                                        alt=""
                                        width={176}
                                        height={235}
                                        decoding="async"
                                    />
                                )}
                                <span className="bd-hero__place bd-slant" aria-hidden="true">
                                    <span className="bd-slant__text">{twoDigits(index + 1)}</span>
                                </span>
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
