// SPDX-License-Identifier: MPL-2.0

import { type LibraryCard, LibrarySection, LibrarySortKey, type NewListView, type OverviewView } from "braindance";
import { useEffect, useState } from "react";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { BackBar, PageTitleRow, TabBar, usePhoneLayout } from "../components/browse/PageParts";
import { ShareButton } from "../components/browse/ShareButton";
import { FailedPage } from "../components/browse/StatusBlock";
import { EmptyBlock } from "../components/library/EmptyBlock";
import { ContentTitle, CountSkeleton, LibrarySide, LibraryTabs, SideTitle } from "../components/library/LibraryNav";
import { ResultsBody, ResultsToolbar } from "../components/library/LibraryResults";
import type { OpenRowPicker, RowButton } from "../components/library/LibraryTable";
import { DeleteListDialog, ListFormDialog } from "../components/library/ListDialogs";
import { libraryStrings } from "../components/library/libraryStrings";
import { PickerHost, type PickerTarget, usePickerTarget } from "../components/library/PickerParts";
import { CrumbRow } from "../components/ui/Breadcrumb";
import { Button, ButtonLink, IconButton } from "../components/ui/Button";
import { FallbackImage } from "../components/ui/FallbackImage";
import { FallbackPlate } from "../components/ui/FallbackPlate";
import { Icon } from "../components/ui/Icon";
import { imageSrc } from "../components/ui/images";
import { SectionNotice } from "../components/ui/SectionNotice";
import { Skeleton } from "../components/ui/Skeleton";
import { Tag } from "../components/ui/Tag";
import { Link } from "../router/Link";
import type { PageProps } from "../router/pages";
import { usePageHolder, useRouter } from "../router/RouterContext";
import { usePageTitle } from "../router/title";
import { strings } from "../strings";

const words = libraryStrings;

/**
 * The library: a part of it (the collection, a status, the wishlist, the lists overview) or one list, depending on the
 * address. A guest sees an invitation to sign in and nothing is requested. Everything here is data from Kotlin.
 */
export default function LibraryPage({ page }: PageProps) {
    if (page?.kind.name === "LibraryList" && page.listId) return <ListRoute listId={page.listId} />;
    return <SectionRoute section={page?.section ?? LibrarySection.All} />;
}

const sectionSorts = [
    { key: LibrarySortKey.Added, label: words.sortRecent },
    { key: LibrarySortKey.Name, label: words.sortName },
    { key: LibrarySortKey.Release, label: words.sortRelease },
];
const wishlistSorts = [
    { key: LibrarySortKey.Release, label: words.sortRelease },
    { key: LibrarySortKey.Name, label: words.sortName },
    { key: LibrarySortKey.Added, label: words.sortRecent },
];
const listSorts = [
    { key: LibrarySortKey.Added, label: words.sortListOrder },
    { key: LibrarySortKey.Name, label: words.sortName },
    { key: LibrarySortKey.Release, label: words.sortRelease },
];

/** The game a row's button acts for, with what the row knows of it, so the picker opens ready with it. */
function rowTarget(card: LibraryCard, opener: HTMLButtonElement): PickerTarget {
    return {
        gameId: card.id as number,
        name: card.title ?? words.unavailableGame,
        opener,
        image: card.image,
        standing: card.standing.name,
        status: card.standing.name === "InCollection" ? (card.status?.name ?? null) : null,
    };
}

/** The row button that has [target]'s picker open, for the button and its row. */
function openRowPicker(target: PickerTarget | null): OpenRowPicker {
    if (!target?.align) return null;
    return { gameId: target.gameId, kind: target.part === "status" ? "status" : "more" };
}

function SectionRoute({ section }: { section: LibrarySection }) {
    const app = useApp();
    const holder = usePageHolder("library", () => app.openLibrary(section));
    const view = useObservable(holder.state);
    const phone = usePhoneLayout();
    const picker = usePickerTarget(holder.picker);
    const [creating, setCreating] = useState(false);
    // A page shown again, such as through Back, asks whether anything changed. The first show has just loaded.
    useEffect(() => holder.revalidate(), [holder]);
    const title = section.name === "All" ? words.title : words.sections[section.name];
    usePageTitle(title);
    const place = { section };
    const onPick = (card: LibraryCard, opener: HTMLButtonElement) => {
        if (card.id != null) picker.open(rowTarget(card, opener));
    };
    // A row never offers the status twice: where its pill shows the status, More opens the picker without it. The
    // wishlist's rows have no pill, so their More opens all of it.
    const morePart = section.name === "Wishlist" ? "all" : "lists";
    const onRowButton = (card: LibraryCard, opener: HTMLButtonElement, kind: RowButton) => {
        if (card.id == null) return;
        picker.toggle(
            kind === "status"
                ? { ...rowTarget(card, opener), part: "status", align: "start" }
                : { ...rowTarget(card, opener), part: morePart, align: "end" },
        );
    };
    const overview = view.overview;
    // While the first page is read, the count's place holds a placeholder of its size, so nothing moves when it comes.
    const count =
        view.results && view.results.phase.name !== "Loading" ? (
            words.games(view.results.total, view.results.totalText)
        ) : section.name !== "Lists" ? (
            <CountSkeleton />
        ) : undefined;
    const newListAction =
        section.name === "Lists" && view.account.name === "SignedIn" ? (
            <Button
                variant="primary"
                icon="plus"
                disabled={overview ? !overview.canCreateList : false}
                onClick={() => setCreating(true)}
            >
                {words.newList}
            </Button>
        ) : undefined;
    const signedIn = view.account.name === "SignedIn";
    return (
        <div className="bd-page bd-library">
            {phone ? (
                <TabBar
                    title={words.title}
                    actions={
                        signedIn ? <NewListIcon overview={overview} onClick={() => setCreating(true)} /> : undefined
                    }
                />
            ) : (
                !signedIn && <PageTitleRow title={words.title} />
            )}
            {view.account.name === "Unknown" && <LibrarySkeleton />}
            {view.account.name === "Unreadable" && <UnreadableBlock onRetry={() => holder.retry()} />}
            {view.account.name === "SignedOut" && <GuestBlock />}
            {signedIn && (
                <div className="bd-lib-layout">
                    {!phone && (
                        <div className="bd-lib-side">
                            <SideTitle />
                            <LibrarySide
                                overview={overview}
                                place={place}
                                loading={!view.overviewFailed}
                                onNewList={() => setCreating(true)}
                            />
                        </div>
                    )}
                    <div className="bd-lib-content">
                        {!phone && (
                            <ContentTitle
                                title={section.name === "All" ? words.sections.All : title}
                                {...(count ? { note: count } : {})}
                                action={newListAction}
                            />
                        )}
                        {phone && <LibraryTabs overview={overview} place={place} />}
                        {/* One notice for one outage. A page that failed to load says so itself, with its own Try again. */}
                        {view.overviewFailed && !overview && view.results?.phase.name !== "Failed" && (
                            <SectionNotice
                                kind="failed"
                                action={
                                    <Button variant="secondary" onClick={() => holder.retry()}>
                                        {words.retry}
                                    </Button>
                                }
                            >
                                {words.failed}
                            </SectionNotice>
                        )}
                        {section.name === "Lists" ? (
                            <ListsOverview
                                overview={overview}
                                loading={!view.overviewFailed}
                                phone={phone}
                                onNewList={() => setCreating(true)}
                            />
                        ) : (
                            view.results &&
                            (view.overview?.isEmpty && section.name === "All" ? (
                                <EmptyLibrary />
                            ) : (
                                <>
                                    <ResultsToolbar
                                        results={view.results}
                                        sorts={section.name === "Wishlist" ? wishlistSorts : sectionSorts}
                                        count={count}
                                        onSort={(key) => holder.setSort(key)}
                                        onSearch={(text) => holder.setSearch(text)}
                                    />
                                    <ResultsBody
                                        results={view.results}
                                        heading={section.name === "All" ? words.sections.All : title}
                                        empty={emptyText(section)}
                                        onList={false}
                                        showRelease={section.name === "Wishlist"}
                                        onPick={onPick}
                                        intent={picker.prefetch}
                                        openPicker={openRowPicker(picker.target)}
                                        onRowButton={onRowButton}
                                        onLoadMore={() => holder.loadMore()}
                                        onRetry={() => holder.retry()}
                                    />
                                </>
                            ))
                        )}
                    </div>
                </div>
            )}
            <PickerHost picker={holder.picker} commit={picker.commit} target={picker.target} onClose={picker.close} />
            {creating && (
                <NewListDialog onClose={() => setCreating(false)} create={(n, d) => holder.createList(n, d)} />
            )}
        </div>
    );
}

function emptyText(section: LibrarySection): string {
    if (section.name === "Wishlist") return words.emptyWishlist;
    if (section.name === "All") return words.emptyTitle;
    return words.emptyStatus(strings.libraryNotice.status[section.name as keyof typeof strings.libraryNotice.status]);
}

function NewListDialog({
    onClose,
    create,
}: {
    onClose: () => void;
    create: (name: string, description: string) => NewListView;
}) {
    const router = useRouter();
    return (
        <ListFormDialog
            initial={null}
            onClose={onClose}
            onSubmit={(name, description) => {
                const created = create(name, description);
                if (created.path) router.navigate(created.path);
                return created.problem ?? null;
            }}
        />
    );
}

function NewListIcon({ overview, onClick }: { overview: OverviewView | null | undefined; onClick: () => void }) {
    return (
        <IconButton
            icon="plus"
            label={words.newList}
            onClick={onClick}
            disabled={overview ? !overview.canCreateList : false}
        />
    );
}

function LibrarySkeleton() {
    return (
        <div className="bd-lib-skeleton" aria-hidden="true">
            <Skeleton />
            <Skeleton shape="cover" />
        </div>
    );
}

/** What a guest sees at any library address: an invitation, and nothing is requested. */
function GuestBlock() {
    const app = useApp();
    return (
        <EmptyBlock
            title={words.guestTitle}
            titleId="bd-lib-guest-title"
            actions={
                <>
                    <ButtonLink to={app.routes.signIn()} variant="primary" size="lg">
                        {words.signIn}
                    </ButtonLink>
                    <ButtonLink to={app.routes.discover()} variant="secondary" size="lg">
                        {words.discover}
                    </ButtonLink>
                </>
            }
        >
            {words.guestBody}
        </EmptyBlock>
    );
}

/**
 * What a session that cannot be read shows. The web never reaches it today, because the web's library repository
 * always reports the account as readable. It stays as the exhaustive branch for the account kinds the facade maps from
 * the shared view model, which has the kind for the mobile apps' keystore and keychain.
 */
function UnreadableBlock({ onRetry }: { onRetry: () => void }) {
    return (
        <EmptyBlock
            actions={
                <Button variant="secondary" size="lg" onClick={onRetry}>
                    {words.retry}
                </Button>
            }
        >
            {words.sessionUnreadable}
        </EmptyBlock>
    );
}

function EmptyLibrary() {
    const app = useApp();
    return (
        <EmptyBlock
            title={words.emptyTitle}
            titleId="bd-lib-empty-title"
            actions={
                <ButtonLink to={app.routes.discover()} variant="primary" size="lg">
                    {words.discover}
                </ButtonLink>
            }
        >
            {words.emptyBody}
        </EmptyBlock>
    );
}

/** The overview of lists: each one as a card of stacked covers with its name and how many games it holds. */
/** The design's widths of a list card's two placeholder lines, for each of three cards. */
const LIST_PLACEHOLDERS = [
    { name: "72%", count: "40%" },
    { name: "54%", count: "32%" },
    { name: "86%", count: "46%" },
];

/** Three list cards' places while the lists are read: the covers' stack and two lines, in a card's size. */
function ListsSkeleton() {
    return (
        <ul className="bd-lib-lists" aria-hidden="true">
            {LIST_PLACEHOLDERS.map((widths) => (
                <li key={widths.name}>
                    <span className="bd-lib-list-card bd-lib-list-card--placeholder">
                        <Skeleton className="bd-lib-list-card__stack-placeholder" />
                        <span className="bd-lib-list-card__text bd-lib-list-card__text--placeholder">
                            <Skeleton className="bd-lib-list-card__name-placeholder" width={widths.name} />
                            <Skeleton width={widths.count} />
                        </span>
                    </span>
                </li>
            ))}
        </ul>
    );
}

function ListsOverview({
    overview,
    loading,
    phone,
    onNewList,
}: {
    overview: OverviewView | null | undefined;
    loading: boolean;
    phone: boolean;
    onNewList: () => void;
}) {
    if (!overview) return loading ? <ListsSkeleton /> : null;
    if (overview.lists.length === 0) {
        return (
            <EmptyBlock
                actions={
                    <Button
                        variant="primary"
                        size="lg"
                        icon="plus"
                        disabled={!overview.canCreateList}
                        onClick={onNewList}
                    >
                        {words.newList}
                    </Button>
                }
            >
                {words.emptyLists}
            </EmptyBlock>
        );
    }
    return (
        <>
            {!overview.canCreateList && (
                <SectionNotice kind="info">{words.listCap(String(overview.maxLists))}</SectionNotice>
            )}
            <ul className="bd-lib-lists">
                {overview.lists.map((list) => (
                    <li key={list.id}>
                        <Link to={list.path} className="bd-lib-list-card">
                            <span className={`bd-lib-stack bd-lib-stack--${list.covers.length}`} aria-hidden="true">
                                {list.covers.length === 0 && (
                                    <span className="bd-lib-stack__empty">
                                        <Icon name="library" size={20} strokeWidth={1.7} />
                                    </span>
                                )}
                                {list.covers.map((cover, index) => (
                                    <FallbackImage
                                        key={cover.src}
                                        className={`bd-lib-stack__cover bd-lib-stack__cover--${index + 1}`}
                                        src={imageSrc(cover)}
                                        fallback={
                                            <FallbackPlate
                                                seed={cover.src}
                                                className={`bd-lib-stack__cover bd-lib-stack__cover--${index + 1}`}
                                            />
                                        }
                                        alt=""
                                        loading="lazy"
                                        decoding="async"
                                    />
                                ))}
                            </span>
                            <span className="bd-lib-list-card__text">
                                <span className="bd-lib-list-card__name">{list.name}</span>
                                <span className="bd-lib-list-card__count">
                                    {words.gamesOnList(list.count, list.countText)}
                                </span>
                            </span>
                            <span className="bd-lib-list-card__arrow" aria-hidden="true">
                                <Icon name="chevronRight" size={18} strokeWidth={2} />
                            </span>
                        </Link>
                    </li>
                ))}
            </ul>
            <div className="bd-lib-lists-footer">
                {phone && overview.canCreateList && (
                    <Button variant="secondary" block icon="plus" onClick={onNewList}>
                        {words.newList}
                    </Button>
                )}
                <p className="bd-lib-lists-footer__caption">{words.listsCaption}</p>
            </div>
        </>
    );
}

function ListRoute({ listId }: { listId: string }) {
    const app = useApp();
    const router = useRouter();
    const holder = usePageHolder("library-list", () => app.openLibraryList(listId));
    const view = useObservable(holder.state);
    const phone = usePhoneLayout();
    const picker = usePickerTarget(holder.picker);
    const [dialog, setDialog] = useState<"new" | "edit" | "delete" | null>(null);
    useEffect(() => holder.revalidate(), [holder]);
    const header = view.header;
    usePageTitle(view.notFound ? words.listNotFound : (header?.name ?? words.title));
    const overview = view.overview;
    const place = { listId };
    // Every way to the picker on a list starts it with taking the game off this list.
    const fromList = { id: listId, name: header?.name ?? words.title };
    const onPick = (card: LibraryCard, opener: HTMLButtonElement) => {
        if (card.id != null) picker.open({ ...rowTarget(card, opener), fromList });
    };
    const onRowButton = (card: LibraryCard, opener: HTMLButtonElement) => {
        if (card.id != null) picker.toggle({ ...rowTarget(card, opener), fromList, align: "end" });
    };
    const title = view.notFound ? words.listNotFound : (header?.name ?? words.title);
    const share = view.shareUrl ? <ShareButton url={view.shareUrl} title={title} /> : undefined;
    const edit = header && (
        <Button variant="secondary" icon="edit" aria-label={words.editList} onClick={() => setDialog("edit")}>
            {words.editListShort}
        </Button>
    );
    // Every list is private for now: only its owner can open it.
    const privacy = header && (
        <Tag size="sm" className="bd-lib-privacy">
            {words.listPrivate}
        </Tag>
    );
    if (view.results.phase.name === "Failed" && !view.notFound && view.account.name === "SignedIn") {
        return <FailedPage error={view.results.error} onRetry={() => holder.retry()} />;
    }
    const signedIn = view.account.name === "SignedIn";
    const listCount = header ? (
        words.gamesOnList(header.count, header.countText)
    ) : view.notFound ? undefined : (
        <CountSkeleton />
    );
    const crumbs = [{ label: words.title, to: app.routes.library() }, { label: title }];
    return (
        <div className="bd-page bd-library">
            {phone ? (
                <BackBar
                    title={title}
                    action={
                        <>
                            {share}
                            {edit && (
                                <IconButton
                                    icon="edit"
                                    label={words.editList}
                                    tone="filled"
                                    onClick={() => setDialog("edit")}
                                />
                            )}
                        </>
                    }
                />
            ) : signedIn ? (
                // The side column and the title below it carry the headings, so only the way back is added.
                <CrumbRow items={crumbs} />
            ) : (
                <PageTitleRow title={words.title} crumbs={crumbs} />
            )}
            {view.account.name === "Unknown" && <LibrarySkeleton />}
            {view.account.name === "Unreadable" && <UnreadableBlock onRetry={() => holder.retry()} />}
            {view.account.name === "SignedOut" && <GuestBlock />}
            {signedIn && (
                <div className="bd-lib-layout">
                    {!phone && (
                        <div className="bd-lib-side">
                            <SideTitle heading={false} />
                            <LibrarySide
                                overview={overview}
                                place={place}
                                // A list's page is not told when the overview fails, so its placeholders stop when
                                // the list itself fails.
                                loading={view.results.phase.name !== "Failed"}
                                onNewList={() => setDialog("new")}
                            />
                        </div>
                    )}
                    <div className="bd-lib-content">
                        {!phone && (
                            <ContentTitle
                                pageHeading
                                title={title}
                                note={listCount}
                                badge={privacy}
                                action={
                                    (share || edit) && (
                                        <span className="bd-lib-content-title__buttons">
                                            {share}
                                            {edit}
                                        </span>
                                    )
                                }
                            />
                        )}
                        {view.notFound ? (
                            <EmptyBlock
                                title={words.listNotFound}
                                titleId="bd-lib-gone"
                                actions={
                                    <ButtonLink to={app.routes.library()} variant="primary" size="lg">
                                        {words.backToLibrary}
                                    </ButtonLink>
                                }
                            >
                                {words.listNotFoundBody}
                            </EmptyBlock>
                        ) : (
                            <>
                                {phone && header ? (
                                    // An opened list is its own screen on a phone: no tabs, and its label and
                                    // description under the bar.
                                    <div className="bd-lib-list-about">
                                        {privacy}
                                        {header.description && (
                                            <p className="bd-lib-description">{header.description}</p>
                                        )}
                                    </div>
                                ) : (
                                    header?.description && <p className="bd-lib-description">{header.description}</p>
                                )}
                                <ResultsToolbar
                                    results={view.results}
                                    sorts={listSorts}
                                    count={listCount}
                                    onSort={(key) => holder.setSort(key)}
                                    onSearch={(text) => holder.setSearch(text)}
                                />
                                <ResultsBody
                                    results={view.results}
                                    heading={title}
                                    empty={words.emptyList}
                                    onList
                                    showRelease={false}
                                    onPick={onPick}
                                    intent={picker.prefetch}
                                    openPicker={openRowPicker(picker.target)}
                                    onRowButton={onRowButton}
                                    onLoadMore={() => holder.loadMore()}
                                    onRetry={() => holder.retry()}
                                />
                            </>
                        )}
                    </div>
                </div>
            )}
            <PickerHost picker={holder.picker} commit={picker.commit} target={picker.target} onClose={picker.close} />
            {dialog === "new" && (
                <NewListDialog onClose={() => setDialog(null)} create={(n, d) => holder.createList(n, d)} />
            )}
            {dialog === "edit" && header && (
                <ListFormDialog
                    initial={{ name: header.name, description: header.description ?? "" }}
                    onClose={() => setDialog(null)}
                    onSubmit={(name, description) => holder.edit(name, description) ?? null}
                    onDelete={() => setDialog("delete")}
                />
            )}
            {dialog === "delete" && header && (
                <DeleteListDialog
                    name={header.name}
                    onCancel={() => setDialog(null)}
                    onConfirm={() => {
                        setDialog(null);
                        holder.delete();
                        router.navigate(app.routes.librarySection(LibrarySection.Lists), { replace: true });
                    }}
                />
            )}
        </div>
    );
}
