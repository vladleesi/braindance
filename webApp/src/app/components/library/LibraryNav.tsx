// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { LibrarySection, type OverviewView } from "braindance";
import { type ReactNode, useEffect, useLayoutEffect, useRef } from "react";
import { useApp } from "../../bridge/AppContext";
import { useObservable } from "../../bridge/useObservable";
import { Link } from "../../router/Link";
import { PageHeading } from "../../router/PageHeading";
import { strings } from "../../strings";
import { IconButton } from "../ui/Button";
import { classes } from "../ui/classes";
import { Icon, type IconName } from "../ui/Icon";
import { Skeleton } from "../ui/Skeleton";
import { useStickyRail } from "../ui/useStickyRail";
import "./library.css";
import { libraryStrings } from "./libraryStrings";

/** Where the player is in the library: a part of it, or one of the lists. */
export type LibraryPlace = { section: LibrarySection } | { listId: string };

type StatusName = "Playing" | "Completed" | "Backlog" | "Paused" | "Dropped";

const statusIcons: Record<StatusName, IconName> = {
    Playing: "play",
    Completed: "check",
    Backlog: "clock",
    Paused: "pause",
    Dropped: "dropped",
};

const STATUS_NAMES: StatusName[] = ["Playing", "Completed", "Backlog", "Paused", "Dropped"];

/** Widths of the side column's list placeholders, as the design draws three. */
const LIST_PLACEHOLDERS = ["96px", "120px", "84px"];

/**
 * The statuses' links. They are the same five before the overview is read, with no counts yet, so the column and the
 * chips keep their places when the counts arrive.
 */
function useStatusLinks(overview: OverviewView | null | undefined) {
    const app = useApp();
    return (
        overview?.statuses.map((status) => ({
            name: status.status.name as StatusName,
            path: status.path,
            countText: status.countText,
        })) ??
        STATUS_NAMES.map((name) => ({ name, path: app.routes.librarySection(LibrarySection[name]), countText: "" }))
    );
}

/** The game count's placeholder beside a title or in a phone's toolbar, while the count is read. */
export function CountSkeleton() {
    return <Skeleton className="bd-lib-count-skeleton" width="72px" />;
}

function isSection(place: LibraryPlace, section: LibrarySection): boolean {
    return "section" in place && place.section === section;
}

/** A count in the side column: an italic numeral in the link's own colour. It keeps its room while it is not known. */
function NavCount({ text }: { text: string }) {
    return <span className="bd-numeral bd-lib-nav__count">{text}</span>;
}

function NavLink({
    to,
    current,
    icon,
    label,
    count,
    named = false,
}: {
    to: string;
    current: boolean;
    icon: IconName;
    label: string;
    count: string;
    /** A name the player chose, which the link cuts with an ellipsis and so carries whole as its title. */
    named?: boolean;
}) {
    return (
        <Link
            to={to}
            className={classes("bd-lib-nav__link", current && "is-current")}
            aria-current={current ? "page" : undefined}
            {...(named ? { title: label } : {})}
        >
            <Icon name={icon} size={18} strokeWidth={1.8} />
            <span className="bd-lib-nav__label">{label}</span> <NavCount text={count} />
        </Link>
    );
}

/**
 * "Library" at the top of the side column. It is the page's heading on a part of the library, and plain text on a
 * list's page, where the list's name is the heading.
 */
function SideTitle({ heading }: { heading: boolean }) {
    return heading ? (
        <PageHeading className="bd-title bd-lib-side__title">{libraryStrings.title}</PageHeading>
    ) : (
        <p className="bd-title bd-lib-side__title">{libraryStrings.title}</p>
    );
}

function ImportLink() {
    const { routes } = useApp();
    return (
        <Link to={routes.libraryImport()} className="bd-lib-profile">
            <Icon name="download" size={16} strokeWidth={1.7} />
            <span className="bd-lib-profile__label">{strings.importGames}</span>
        </Link>
    );
}

/**
 * The way to the player's own public page, under the side column's links. Kotlin knows the path once the username is
 * read. Until then, and for a player without one, it opens the Public profile part of Settings, as the account menu
 * does. Only a signed-in player has the column, so a guest asks for nothing.
 */
function ProfileLink() {
    const { routes, ownProfile } = useApp();
    const profilePath = useObservable(ownProfile.state);
    useEffect(() => ownProfile.refresh(), [ownProfile]);
    return (
        <Link to={profilePath ?? routes.settingsPart("Profile")} className="bd-lib-profile">
            <Icon name="eye" size={16} strokeWidth={1.7} />
            <span className="bd-lib-profile__label">{libraryStrings.viewYourProfile}</span>
            <Icon name="chevronRight" size={15} strokeWidth={2} />
        </Link>
    );
}

/**
 * The library's side column: "Library", the links to its parts and lists, and the ways to the import and the profile. From
 * 900 px it is 224 px wide and stays in view as the page scrolls while it fits the window, and scrolls with the page
 * when it holds more lists than fit. Under 900 px it is the
 * full width above the content, with its links in wrapping rows. [heading] says whether "Library" is the page's h1, as
 * on a part of the library, or plain text, as on a list's page.
 */
export function SideColumn({
    overview,
    place,
    loading,
    heading,
    onNewList,
}: {
    overview: OverviewView | null | undefined;
    place: LibraryPlace;
    /** Whether the overview is being read, so the lists' places show placeholders. */
    loading: boolean;
    heading: boolean;
    onNewList: () => void;
}) {
    const column = useRef<HTMLDivElement>(null);
    // Only used from 900 px, where the column is sticky. It sticks only while it fits the window: a taller one would
    // leave links off screen that Tab can still reach, so it scrolls with the page instead.
    useStickyRail(column, true);
    return (
        <div ref={column} className="bd-lib-side">
            <SideTitle heading={heading} />
            <LibrarySide overview={overview} place={place} loading={loading} onNewList={onNewList} />
            <div className="bd-lib-more">
                <ImportLink />
                <ProfileLink />
            </div>
        </div>
    );
}

/**
 * The part's name at the top of the desktop content, with a quiet note after it and an action at the end. It is a
 * heading under the page's own, except on a list's page, where it is the page's.
 */
export function ContentTitle({
    title,
    note,
    badge,
    action,
    pageHeading = false,
}: {
    title: string;
    note?: ReactNode;
    /** A label after the note, such as a list's Private. */
    badge?: ReactNode;
    action?: ReactNode;
    /** Whether it is the page's heading, as a list's name is, and not a heading under it. */
    pageHeading?: boolean;
}) {
    return (
        <div className="bd-lib-content-title">
            <div className="bd-lib-content-title__main">
                {pageHeading ? (
                    <PageHeading className="bd-lib-content-title__name">{title}</PageHeading>
                ) : (
                    <h2 className="bd-lib-content-title__name">{title}</h2>
                )}
                {note !== undefined && <span>{note}</span>}
                {badge}
            </div>
            {action && <span className="bd-lib-content-title__action">{action}</span>}
        </div>
    );
}

/**
 * The links of the side column: the collection with its statuses, the wishlist, and the player's lists. Every item is a
 * real link, and the current one says so. New list opens the list dialog.
 */
function LibrarySide({
    overview,
    place,
    loading,
    onNewList,
}: {
    overview: OverviewView | null | undefined;
    place: LibraryPlace;
    loading: boolean;
    onNewList: () => void;
}) {
    const app = useApp();
    const words = libraryStrings;
    const statuses = useStatusLinks(overview);
    const sectionPath = (section: LibrarySection) => app.routes.librarySection(section);
    return (
        <nav className="bd-lib-nav" aria-label={words.sectionsNav}>
            <div className="bd-lib-nav__group">
                <h2 className="bd-lib-nav__heading">{words.collection}</h2>
                <ul className="bd-lib-nav__list">
                    <li>
                        <NavLink
                            to={sectionPath(LibrarySection.All)}
                            current={isSection(place, LibrarySection.All)}
                            icon="library"
                            label={words.allGames}
                            count={overview?.collectionCountText ?? ""}
                        />
                    </li>
                    {statuses.map((status) => (
                        <li key={status.name}>
                            <NavLink
                                to={status.path}
                                current={"section" in place && place.section.name === status.name}
                                icon={statusIcons[status.name]}
                                label={strings.libraryNotice.status[status.name]}
                                count={status.countText}
                            />
                        </li>
                    ))}
                </ul>
            </div>
            <ul className="bd-lib-nav__list">
                <li>
                    <NavLink
                        to={sectionPath(LibrarySection.Wishlist)}
                        current={isSection(place, LibrarySection.Wishlist)}
                        icon="heart"
                        label={words.wishlist}
                        count={overview?.wishlistCountText ?? ""}
                    />
                </li>
            </ul>
            <div className="bd-lib-nav__group">
                <div className="bd-lib-nav__row">
                    <h2 className="bd-lib-nav__heading">
                        <Link
                            to={sectionPath(LibrarySection.Lists)}
                            aria-current={isSection(place, LibrarySection.Lists) ? "page" : undefined}
                        >
                            {words.lists}
                        </Link>
                    </h2>
                    <IconButton
                        icon="plus"
                        label={words.newList}
                        iconSize={18}
                        iconStrokeWidth={2}
                        className="bd-lib-nav__add"
                        onClick={onNewList}
                        disabled={overview ? !overview.canCreateList : false}
                    />
                </div>
                <ul className="bd-lib-nav__list">
                    {overview?.lists.map((list) => (
                        <li key={list.id}>
                            <NavLink
                                to={list.path}
                                current={"listId" in place && place.listId === list.id}
                                icon="list"
                                label={list.name}
                                count={list.countText}
                                named
                            />
                        </li>
                    ))}
                    {!overview &&
                        loading &&
                        LIST_PLACEHOLDERS.map((width) => (
                            <li key={width} className="bd-lib-nav__placeholder" aria-hidden="true">
                                <Skeleton className="bd-lib-nav__placeholder-icon" />
                                <Skeleton width={width} />
                            </li>
                        ))}
                    {overview && overview.lists.length === 0 && (
                        <li>
                            <button type="button" className="bd-lib-nav__link" onClick={onNewList}>
                                <Icon name="plus" size={18} strokeWidth={1.8} />
                                <span className="bd-lib-nav__label">{words.newList}</span>
                            </button>
                        </li>
                    )}
                </ul>
            </div>
            {overview && !overview.canCreateList && (
                <p className="bd-lib-nav__note">{words.listCap(String(overview.maxLists))}</p>
            )}
        </nav>
    );
}

/**
 * The phone's navigation: Collection, Wishlist, and Lists as equal links with their counts on one track, and under
 * Collection one link for each status. They are links, not tabs, because each opens its own address. A label that does
 * not fit its third, as at a large text size, widens its link and the track scrolls.
 */
export function LibraryTabs({ overview, place }: { overview: OverviewView | null | undefined; place: LibraryPlace }) {
    const app = useApp();
    const words = libraryStrings;
    const inCollection = "section" in place && place.section.name !== "Wishlist" && place.section.name !== "Lists";
    // With nothing in the collection every chip would count zero, so only the tabs show. A chip chosen before the last
    // game left stays, so the player can go back to All.
    const collectionEmpty = overview != null && overview.collectionCount === 0 && isSection(place, LibrarySection.All);
    const statuses = useStatusLinks(overview);
    const track = useRef<HTMLDivElement>(null);
    // A track that scrolls, as at a large zoom, shows the current link: it is centred without scrolling the page. The
    // labels change size after the first layout when the web font arrives or the text size changes, so it is centred
    // again then.
    // biome-ignore lint/correctness/useExhaustiveDependencies: it runs when the current link changes.
    useLayoutEffect(() => {
        const box = track.current;
        if (!box) return;
        const showCurrent = () => {
            const current = box.querySelector<HTMLElement>(".is-current");
            if (current) box.scrollLeft = current.offsetLeft - (box.clientWidth - current.offsetWidth) / 2;
        };
        showCurrent();
        if (typeof ResizeObserver === "undefined") return;
        const watch = new ResizeObserver(showCurrent);
        watch.observe(box);
        if (box.firstElementChild) watch.observe(box.firstElementChild);
        return () => watch.disconnect();
    }, [place]);
    const tab = (section: LibrarySection, label: string, count: string, current: boolean) => (
        <Link
            to={app.routes.librarySection(section)}
            className={classes("bd-lib-tab", current && "is-current")}
            aria-current={current ? "page" : undefined}
        >
            {label} <span className="bd-numeral bd-lib-tab__count">{count}</span>
        </Link>
    );
    return (
        <nav className="bd-lib-tabs" aria-label={words.sectionsNav}>
            <div ref={track} className="bd-lib-tabs__track">
                <div className="bd-lib-tabs__set">
                    {tab(LibrarySection.All, words.collection, overview?.collectionCountText ?? "", inCollection)}
                    {tab(
                        LibrarySection.Wishlist,
                        words.wishlist,
                        overview?.wishlistCountText ?? "",
                        isSection(place, LibrarySection.Wishlist),
                    )}
                    {tab(
                        LibrarySection.Lists,
                        words.lists,
                        String(overview?.lists.length ?? ""),
                        isSection(place, LibrarySection.Lists) || "listId" in place,
                    )}
                </div>
            </div>
            {inCollection && !collectionEmpty && (
                <div className="bd-lib-tabs__row bd-lib-tabs__row--chips bd-edge-scroll">
                    <Chip
                        to={app.routes.librarySection(LibrarySection.All)}
                        current={isSection(place, LibrarySection.All)}
                    >
                        {words.allGames} <ChipCount text={overview?.collectionCountText ?? ""} />
                    </Chip>
                    {statuses.map((status) => (
                        <Chip
                            key={status.name}
                            to={status.path}
                            current={"section" in place && place.section.name === status.name}
                        >
                            {strings.libraryNotice.status[status.name]} <ChipCount text={status.countText} />
                        </Chip>
                    ))}
                </div>
            )}
        </nav>
    );
}

function ChipCount({ text }: { text: string }) {
    return <span className="bd-numeral bd-lib-chip__count">{text}</span>;
}

/** A status chip as a link: the current one is filled and carries a check, so colour is not all that says it. */
function Chip({ to, current, children }: { to: string; current: boolean; children: ReactNode }) {
    return (
        <Link
            to={to}
            className={classes("bd-chip", current && "is-selected")}
            aria-current={current ? "page" : undefined}
        >
            {current && <Icon name="check" size={16} strokeWidth={2.2} />}
            {children}
        </Link>
    );
}
