// SPDX-License-Identifier: MPL-2.0

import type { GameCard, GamePage, MediaItem, RelatedGroupView, Shelf, VersionChip } from "braindance";
import { type KeyboardEvent, useCallback, useEffect, useId, useLayoutEffect, useRef, useState } from "react";
import { Link } from "../../router/Link";
import { strings } from "../../strings";
import { GameCover } from "../browse/cards";
import { CardSkeleton } from "../browse/collections";
import { usePhoneLayout } from "../browse/PageParts";
import { MediaStill } from "../media/MediaStill";
import { useMediaQuery } from "../shell/useMediaQuery";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { OutlineLink } from "../ui/TextLink";
import { DetailSection, PillLink, PlayGlyph, RailCard } from "./DetailParts";

/** How many related releases show before "Show all". */
const RELATED_SHOWN = 4;

/**
 * The preview's width: the whole column on phones, the column (at most 960 px) with the thumbnails below it, and the
 * column less the thumbnails beside it from 120em.
 */
const PREVIEW_SIZES = "(width < 48em) 100vw, (width < 120em) 960px, 780px";

/**
 * Moves through a row of tabs with the arrow keys, Home, and End, as the role promises, and returns the index to
 * select, or null for any other key.
 */
function rovingIndex(event: KeyboardEvent, current: number, count: number): number | null {
    switch (event.key) {
        case "ArrowRight":
        case "ArrowDown":
            return (current + 1) % count;
        case "ArrowLeft":
        case "ArrowUp":
            return (current - 1 + count) % count;
        case "Home":
            return 0;
        case "End":
            return count - 1;
        default:
            return null;
    }
}

/**
 * Editions and updates as radios drawn as chips. Choosing one shows it in place: Kotlin loads it while the page stays,
 * and the address changes without a new history entry. The arrow keys move between them, as for any radios.
 */
export function Versions({ versions, onSelect }: { versions: VersionChip[]; onSelect: (chip: VersionChip) => void }) {
    const name = useId();
    return (
        <fieldset className="bd-detail-section bd-versions">
            <legend className="bd-detail-label">{strings.game.versions}</legend>
            <div className="bd-choices">
                {versions.map((chip) => (
                    <label key={chip.id} className={classes("bd-chip", "bd-choice", chip.selected && "is-selected")}>
                        <input
                            type="radio"
                            className="bd-visually-hidden"
                            name={name}
                            value={chip.id}
                            checked={chip.selected}
                            onChange={() => onSelect(chip)}
                        />
                        {chip.selected && <Icon name="check" size={16} strokeWidth={2.2} />}
                        {chip.label ?? strings.game.baseGame}
                    </label>
                ))}
            </div>
        </fieldset>
    );
}

/** Text cut to four lines with Read more, which opens and closes it in place. The button shows only when it is cut. */
export function ClampedText({ text }: { text: string }) {
    const paragraph = useRef<HTMLParagraphElement>(null);
    const [open, setOpen] = useState(false);
    const [cut, setCut] = useState(false);
    useLayoutEffect(() => {
        const element = paragraph.current;
        if (!element || open) return;
        const measure = () => setCut(element.scrollHeight > element.clientHeight + 1);
        measure();
        if (typeof ResizeObserver === "undefined") return;
        const observer = new ResizeObserver(measure);
        observer.observe(element);
        return () => observer.disconnect();
    }, [open]);
    return (
        <>
            <p ref={paragraph} className={classes("bd-detail-prose", !open && "bd-detail-prose--clamped")}>
                {text}
            </p>
            {(cut || open) && (
                <button
                    type="button"
                    className="bd-button bd-button--text bd-detail-toggle"
                    aria-expanded={open}
                    onClick={() => setOpen(!open)}
                >
                    {open ? strings.detail.showLess : strings.detail.readMore}
                    <Icon name="chevronDown" size={16} strokeWidth={2} />
                </button>
            )}
        </>
    );
}

/** The overview: the summary, the facts it leads with, and the note that an adult game hides its description. */
export function Overview({ game }: { game: GamePage }) {
    const highlights = game.highlights.map((highlight) => {
        switch (highlight.kind.name) {
            case "PlayStyle":
                return highlight.playStyle ? strings.game.playStyles[highlight.playStyle.name] : "";
            case "MainStory":
                return strings.game.mainStory(highlight.hours ?? 0);
            default:
                return highlight.name ?? "";
        }
    });
    return (
        <DetailSection title={strings.game.overview} className="bd-detail-section--text">
            {game.adult && <p className="bd-detail-prose">{strings.game.adultHidden}</p>}
            {game.summary && <ClampedText text={game.summary} />}
            {highlights.some(Boolean) && (
                <ul className="bd-highlights" aria-label={strings.game.overview}>
                    {highlights.filter(Boolean).map((text) => (
                        <li key={text} className="bd-highlight">
                            {text}
                        </li>
                    ))}
                </ul>
            )}
        </DetailSection>
    );
}

export function Storyline({ text }: { text: string }) {
    return (
        <DetailSection title={strings.game.storyline} className="bd-detail-section--text">
            <ClampedText text={text} />
        </DetailSection>
    );
}

/** The item's name in the gallery, such as "Video 1 of 3". */
export function mediaLabel(item: MediaItem): string {
    return item.kind.name === "Video"
        ? strings.media.video(item.number, item.count)
        : strings.media.screenshot(item.number, item.count);
}

/**
 * The gallery: the selected item large, which opens the full-screen viewer (a video's starts playing there), and every
 * item as a thumbnail that selects it. Nothing from YouTube but its stills loads here.
 */
export function MediaSection({
    game,
    selected,
    onSelect,
    onOpen,
}: {
    game: GamePage;
    selected: number;
    onSelect: (index: number) => void;
    onOpen: (index: number, play: boolean) => void;
}) {
    const phone = usePhoneLayout();
    const list = useRef<HTMLUListElement>(null);
    const reduced = useMediaQuery("(prefers-reduced-motion: reduce)");
    const items = game.media;
    const item = items[selected] ?? items[0];
    const position = item ? items.indexOf(item) : -1;
    // A selection made elsewhere, such as in the viewer, brings its thumbnail into view. Only the strip scrolls.
    useEffect(() => {
        const strip = list.current;
        const thumb = strip?.children[position];
        if (!strip || !thumb) return;
        const box = strip.getBoundingClientRect();
        const at = thumb.getBoundingClientRect();
        strip.scrollBy?.({
            left: strip.scrollWidth > strip.clientWidth ? at.left - box.left - (box.width - at.width) / 2 : 0,
            top: strip.scrollHeight > strip.clientHeight ? at.top - box.top - (box.height - at.height) / 2 : 0,
            behavior: reduced ? "auto" : "smooth",
        });
    }, [position, reduced]);
    if (!item) return null;
    const video = item.kind.name === "Video";
    const index = items.indexOf(item);
    return (
        <DetailSection
            title={strings.game.media}
            after={
                <span className="bd-media-count">
                    {strings.game.mediaPosition(index + 1, items.length)}
                    {!phone && (
                        <button
                            type="button"
                            className="bd-button bd-button--text"
                            onClick={() => onOpen(index, false)}
                        >
                            {strings.game.openFullScreen}
                        </button>
                    )}
                </span>
            }
        >
            <div className="bd-media-layout">
                <button
                    type="button"
                    className="bd-media-preview"
                    aria-label={
                        video
                            ? strings.media.play(item.number, item.count)
                            : `${strings.game.openFullScreen}, ${mediaLabel(item)}`
                    }
                    onClick={() => onOpen(index, video)}
                >
                    <MediaStill
                        key={item.key}
                        item={item}
                        sizes={PREVIEW_SIZES}
                        alt=""
                        width={1280}
                        height={720}
                        lazy
                    />
                    {video && (
                        <>
                            <span className="bd-play" aria-hidden="true">
                                <PlayGlyph size={phone ? 22 : 24} />
                            </span>
                            <span className="bd-media-source" aria-hidden="true">
                                {strings.media.youTube}
                            </span>
                        </>
                    )}
                </button>
                <div className="bd-media-thumbs">
                    <ul ref={list} className="bd-media-thumbs__list">
                        {items.map((thumb, position) => (
                            <li key={thumb.key}>
                                <MediaThumb
                                    item={thumb}
                                    current={position === index}
                                    onClick={() => onSelect(position)}
                                />
                            </li>
                        ))}
                    </ul>
                </div>
            </div>
        </DetailSection>
    );
}

/** A thumbnail that selects its item, marked when it is the selected one, with a play badge on a video. */
export function MediaThumb({
    item,
    current,
    onClick,
    className,
}: {
    item: MediaItem;
    current: boolean;
    onClick: () => void;
    className?: string;
}) {
    return (
        <button
            type="button"
            className={classes("bd-thumb", className)}
            aria-label={mediaLabel(item)}
            aria-current={current ? "true" : undefined}
            onClick={onClick}
        >
            <img src={item.thumb} alt="" width={320} height={180} loading="lazy" decoding="async" />
            {item.kind.name === "Video" && (
                <span className="bd-thumb__play" aria-hidden="true">
                    <PlayGlyph size={10} />
                </span>
            )}
        </button>
    );
}

/** The releases linked to the game, one category at a time as tabs, the first four with Show all for the rest. */
export function Related({ groups }: { groups: RelatedGroupView[] }) {
    const [category, setCategory] = useState(0);
    const [expanded, setExpanded] = useState(false);
    const tabs = useRef<Array<HTMLButtonElement | null>>([]);
    const baseId = useId();
    const group = groups[category] ?? groups[0];
    if (!group) return null;
    const shown = groups.indexOf(group);
    const choose = (index: number) => {
        setCategory(index);
        setExpanded(false);
    };
    const onKeyDown = (event: KeyboardEvent) => {
        const next = rovingIndex(event, shown, groups.length);
        if (next === null) return;
        event.preventDefault();
        tabs.current[next]?.focus();
        choose(next);
    };
    const games = expanded ? group.games : group.games.slice(0, RELATED_SHOWN);
    return (
        <DetailSection title={strings.game.related} className="bd-related">
            <div
                role="tablist"
                aria-label={strings.game.relatedGroup}
                className="bd-choices bd-choices--tabs"
                onKeyDown={onKeyDown}
            >
                {groups.map((item, index) => (
                    <button
                        key={item.category.name}
                        ref={(element) => {
                            tabs.current[index] = element;
                        }}
                        id={`${baseId}-tab-${index}`}
                        type="button"
                        role="tab"
                        aria-selected={index === shown}
                        aria-controls={`${baseId}-panel`}
                        tabIndex={index === shown ? 0 : -1}
                        className={classes("bd-chip", "bd-choice", index === shown && "is-selected")}
                        onClick={() => choose(index)}
                    >
                        {index === shown && <Icon name="check" size={16} strokeWidth={2.2} />}
                        {strings.game.relatedCategories[item.category.name]}
                        <span className="bd-choice__count">{item.games.length}</span>
                    </button>
                ))}
            </div>
            <div id={`${baseId}-panel`} role="tabpanel" aria-labelledby={`${baseId}-tab-${shown}`}>
                <ul className="bd-related__rows">
                    {games.map((game) => (
                        <li key={game.id}>
                            <Link to={game.path} className="bd-related-row">
                                {game.cover ? (
                                    <img
                                        className="bd-related-row__cover"
                                        src={game.cover.src}
                                        alt=""
                                        width={48}
                                        height={64}
                                        loading="lazy"
                                        decoding="async"
                                    />
                                ) : (
                                    <span className="bd-related-row__cover" aria-hidden="true" />
                                )}
                                <span className="bd-related-row__text">
                                    <span className="bd-related-row__title">{game.title}</span>
                                    <span className="bd-related-row__meta">
                                        {[strings.game.kinds[game.kind.name], game.year].filter(Boolean).join(" · ")}
                                    </span>
                                </span>
                                <Icon
                                    className="bd-related-row__chevron"
                                    name="chevronRight"
                                    size={18}
                                    strokeWidth={2}
                                />
                            </Link>
                        </li>
                    ))}
                </ul>
            </div>
            {group.games.length > RELATED_SHOWN && (
                <button
                    type="button"
                    className="bd-button bd-button--text bd-detail-toggle"
                    aria-expanded={expanded}
                    aria-controls={`${baseId}-panel`}
                    onClick={() => setExpanded(!expanded)}
                >
                    {expanded ? strings.game.showFewer : strings.game.showAll(group.games.length)}
                    <Icon name="chevronDown" size={16} strokeWidth={2} />
                </button>
            )}
        </DetailSection>
    );
}

/** Similar games in a row that scrolls sideways, with Previous and Next on desktop. Hidden when there are none. */
export function SimilarGames({ similar }: { similar: Shelf<GameCard> }) {
    const phone = usePhoneLayout();
    const row = useRef<HTMLUListElement | null>(null);
    const reduced = useMediaQuery("(prefers-reduced-motion: reduce)");
    const [observe, edges] = useScrollEdges();
    const rowRef = useCallback(
        (element: HTMLUListElement | null) => {
            row.current = element;
            observe(element);
        },
        [observe],
    );
    const status = similar.status.name;
    if (status === "Empty" || status === "Failed") return null;
    const scroll = (direction: 1 | -1) => {
        const element = row.current;
        if (!element || (direction < 0 ? edges.start : edges.end)) return;
        element.scrollBy({ left: direction * element.clientWidth * 0.8, behavior: reduced ? "auto" : "smooth" });
    };
    return (
        <DetailSection
            title={strings.game.similar}
            className="bd-similar"
            after={
                !phone &&
                status === "Ready" && (
                    <div className="bd-scroll-buttons">
                        <ScrollButton
                            icon="chevronLeft"
                            label={strings.game.previous}
                            atEdge={edges.start}
                            onClick={() => scroll(-1)}
                        />
                        <ScrollButton
                            icon="chevronRight"
                            label={strings.game.next}
                            atEdge={edges.end}
                            onClick={() => scroll(1)}
                        />
                    </div>
                )
            }
        >
            {status === "Loading" ? (
                <div className="bd-side-scroll" aria-hidden="true">
                    {["a", "b", "c", "d", "e", "f", "g"].map((key) => (
                        <span key={key} className="bd-side-scroll__placeholder">
                            <CardSkeleton shape="coverTitle" />
                        </span>
                    ))}
                </div>
            ) : (
                <ul ref={rowRef} className="bd-side-scroll">
                    {similar.items.map((game) => (
                        <li key={game.id}>
                            <GameCover game={game} sizes="128px" showLabel={false} />
                        </li>
                    ))}
                </ul>
            )}
        </DetailSection>
    );
}

/**
 * Previous or Next for a row that scrolls sideways. At the row's end it reads as unavailable but keeps focus, so a
 * keyboard user who pressed it to the end is not dropped to the top of the page.
 */
function ScrollButton({
    icon,
    label,
    atEdge,
    onClick,
}: {
    icon: "chevronLeft" | "chevronRight";
    label: string;
    atEdge: boolean;
    onClick: () => void;
}) {
    return (
        <button
            type="button"
            className="bd-round-button bd-round-button--filled bd-round-button--sm"
            aria-label={label}
            aria-disabled={atEdge || undefined}
            onClick={onClick}
        >
            <Icon name={icon} size={16} strokeWidth={2} />
        </button>
    );
}

/**
 * Whether a row that scrolls sideways shows its start and its end, kept current as it scrolls, resizes, or gains and
 * loses items. Give the returned function the row element from its `ref`.
 */
function useScrollEdges() {
    const [element, setElement] = useState<HTMLElement | null>(null);
    const [edges, setEdges] = useState({ start: true, end: true });
    useEffect(() => {
        if (!element) return;
        const update = () => {
            const start = element.scrollLeft <= 1;
            const end = element.scrollLeft + element.clientWidth >= element.scrollWidth - 1;
            setEdges((shown) => (shown.start === start && shown.end === end ? shown : { start, end }));
        };
        update();
        element.addEventListener("scroll", update, { passive: true });
        const resize = typeof ResizeObserver === "undefined" ? null : new ResizeObserver(update);
        resize?.observe(element);
        const items = new MutationObserver(update);
        items.observe(element, { childList: true });
        return () => {
            element.removeEventListener("scroll", update);
            resize?.disconnect();
            items.disconnect();
        };
    }, [element]);
    return [setElement, edges] as const;
}

/** The rail: where to buy, time to beat, and the facts with the game's links. Each shows only with something in it. */
export function GameRail({ game }: { game: GamePage }) {
    const cards = [];
    if (game.stores.length > 0) {
        cards.push(
            <RailCard key="stores" title={strings.game.whereToBuy}>
                <div className="bd-pills">
                    {game.stores.map((store) => (
                        <PillLink key={store.url} href={store.url}>
                            {store.name}
                        </PillLink>
                    ))}
                </div>
            </RailCard>,
        );
    }
    if (game.playTimes.length > 0) {
        cards.push(
            <RailCard key="time" title={strings.game.timeToBeat}>
                {game.playTimes.map((row) => (
                    <div key={row.label.name} className="bd-play-time">
                        <div className="bd-play-time__line">
                            <span className="bd-play-time__label">{strings.game.playTimes[row.label.name]}</span>
                            <span className="bd-play-time__value">{strings.game.hours(row.hoursText)}</span>
                        </div>
                        <div className="bd-play-time__bar" aria-hidden="true">
                            <div className="bd-play-time__fill" style={{ width: `${Math.round(row.share * 100)}%` }} />
                        </div>
                    </div>
                ))}
                {game.playTimeSamples != null && game.playTimeSamplesText && (
                    <span className="bd-rail-note">
                        {strings.game.basedOn(game.playTimeSamples, game.playTimeSamplesText)}
                    </span>
                )}
            </RailCard>,
        );
    }
    const links = game.websites.length > 0 || game.socials.length > 0;
    if (game.facts.length > 0 || links) {
        cards.push(
            <RailCard key="about" title={strings.game.about}>
                {game.facts.length > 0 && (
                    <dl className="bd-about-facts">
                        {game.facts.map((fact) => (
                            <div key={fact.label.name} className="bd-about-facts__row">
                                <dt>{strings.game.facts[fact.label.name]}</dt>
                                <dd>{fact.value}</dd>
                            </div>
                        ))}
                    </dl>
                )}
                {game.facts.length > 0 && links && <span className="bd-rail-rule" aria-hidden="true" />}
                {game.websites.length > 0 && (
                    <div className="bd-pills">
                        {game.websites.map((site) => (
                            <PillLink key={site.url} href={site.url}>
                                {strings.game.websites[site.kind.name]}
                            </PillLink>
                        ))}
                    </div>
                )}
                {game.socials.length > 0 && (
                    <>
                        <span className="bd-rail-label">{strings.game.community}</span>
                        <div className="bd-pills">
                            {game.socials.map((site) => (
                                <OutlineLink key={site.url} href={site.url}>
                                    {strings.game.websites[site.kind.name]}
                                </OutlineLink>
                            ))}
                        </div>
                    </>
                )}
            </RailCard>,
        );
    }
    return cards.length > 0 ? cards : null;
}

/** Whether the rail has a card to show. */
export function hasRail(game: GamePage): boolean {
    return (
        game.stores.length > 0 ||
        game.playTimes.length > 0 ||
        game.facts.length > 0 ||
        game.websites.length > 0 ||
        game.socials.length > 0
    );
}
