// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import {
    type LibraryCard,
    LibrarySection,
    LibrarySortKey,
    type ListHeaderView,
    type ListSaveView,
    type NewListView,
    type OverviewView,
} from "braindance";
import { type ReactNode, useEffect, useState } from "react";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { BackBar, TabHead, usePhoneLayout } from "../components/browse/PageParts";
import { ShareButton } from "../components/browse/ShareButton";
import { FailedPage } from "../components/browse/StatusBlock";
import { EmptyBlock } from "../components/library/EmptyBlock";
import { ContentTitle, CountSkeleton, LibraryTabs, SideColumn } from "../components/library/LibraryNav";
import { ResultsBody, ResultsToolbar } from "../components/library/LibraryResults";
import type { OpenRowPicker, RowButton } from "../components/library/LibraryTable";
import { EditListDialog, type ListDraft, ListFormDialog, saveNotice } from "../components/library/ListDialogs";
import { ListStack } from "../components/library/ListStack";
import { libraryStrings } from "../components/library/libraryStrings";
import { PickerHost, type PickerTarget, usePickerTarget } from "../components/library/PickerParts";
import { useToast } from "../components/shell/Toast";
import { Button, ButtonLink, IconButton } from "../components/ui/Button";
import { Count } from "../components/ui/Count";
import { Icon } from "../components/ui/Icon";
import { RunningHead, type WayBackLevel } from "../components/ui/RunningHead";
import { SectionNotice } from "../components/ui/SectionNotice";
import { Skeleton } from "../components/ui/Skeleton";
import { Tag } from "../components/ui/Tag";
import { Link } from "../router/Link";
import { PageHeading } from "../router/PageHeading";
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
    // Kotlin starts to read as a screen is made, so a tab opened in the background makes none until it is seen.
    if (!useSeen()) return <Unseen />;
    if (page?.kind.name === "LibraryList" && page.listId) return <ListRoute listId={page.listId} />;
    return <SectionRoute section={page?.section ?? LibrarySection.All} />;
}

/** Whether the tab was visible at least once since the page opened. */
function useSeen(): boolean {
    const [seen, setSeen] = useState(() => document.visibilityState === "visible");
    useEffect(() => {
        if (seen) return;
        const look = () => {
            if (document.visibilityState === "visible") setSeen(true);
        };
        look();
        document.addEventListener("visibilitychange", look);
        // A page can be shown again, as a restored one, with no word of its visibility.
        window.addEventListener("pageshow", look);
        return () => {
            document.removeEventListener("visibilitychange", look);
            window.removeEventListener("pageshow", look);
        };
    }, [seen]);
    return seen;
}

/** A page nobody saw yet has its name in the tab bar, and nothing else. */
function Unseen() {
    usePageTitle(words.title);
    return null;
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

/** An open page that the player comes back to is checked at most this often. */
const RETURN_CHECK_MS = 15_000;

/** A library page as the checks of a return need it. */
interface CheckedPage {
    state: { get(): { overview?: OverviewView | null | undefined }; subscribe(listener: () => void): () => void };
    revalidate(): void;
    hide(): void;
}

/** Every number of games the overview gives, to tell whether one changed. */
const countsOf = ({ statuses, wishlistCount, lists }: OverviewView) =>
    JSON.stringify([statuses.map(({ count }) => count), wishlistCount, lists.map(({ id, count }) => [id, count])]);

/**
 * A page shown again, such as through Back, asks whether anything changed. The first show has just loaded. An open page
 * asks the same when the player comes back to its tab or window, at most once in [RETURN_CHECK_MS]: a return inside
 * that time is checked when the time is over, if the page is still visible. A page that left the screen is told so, and
 * reads nothing until it is back. A page with its counts is told the same when its tab is hidden, so it reads no games
 * for an overview that answers then. Counts that change from then to the next check came with no games, so that check
 * is made as soon as the page is visible.
 *
 * The page cache guard listens for the same events from the start of the app, so it has looked at the account before
 * this asks anything.
 */
function useShown(holder: CheckedPage) {
    useEffect(() => {
        let checkedAt = 0;
        let later: number | undefined;
        let away = document.visibilityState !== "visible";
        // The counts when Kotlin was told that the tab is hidden, until the next check. Null otherwise.
        let hiddenWith: string | null = null;
        const check = () => {
            window.clearTimeout(later);
            later = undefined;
            hiddenWith = null;
            checkedAt = performance.now();
            holder.revalidate();
        };
        const catchUp = () => {
            const { overview } = holder.state.get();
            const behind = hiddenWith !== null && overview && countsOf(overview) !== hiddenWith;
            if (!behind || document.visibilityState !== "visible") return false;
            check();
            return true;
        };
        const left = () => {
            away = true;
        };
        // One return can show the page and focus its window, which is one check.
        const returned = () => {
            if (!away || document.visibilityState !== "visible") return;
            away = false;
            if (catchUp() || later !== undefined) return;
            const wait = checkedAt + RETURN_CHECK_MS - performance.now();
            if (wait <= 0) return check();
            later = window.setTimeout(() => {
                later = undefined;
                if (document.visibilityState === "visible") check();
            }, wait);
        };
        const visibilityChanged = () => {
            if (document.visibilityState === "visible") return returned();
            left();
            // Before anything came, a page told that it left would wait for the next check to start its first read.
            const { overview } = holder.state.get();
            if (!overview) return;
            holder.hide();
            hiddenWith ??= countsOf(overview);
        };
        check();
        const unsubscribe = holder.state.subscribe(catchUp);
        document.addEventListener("visibilitychange", visibilityChanged);
        window.addEventListener("blur", left);
        window.addEventListener("focus", returned);
        return () => {
            document.removeEventListener("visibilitychange", visibilityChanged);
            window.removeEventListener("blur", left);
            window.removeEventListener("focus", returned);
            window.clearTimeout(later);
            unsubscribe();
            holder.hide();
        };
    }, [holder]);
}

function SectionRoute({ section }: { section: LibrarySection }) {
    const app = useApp();
    const holder = usePageHolder("library", () => app.openLibrary(section));
    const view = useObservable(holder.state);
    const phone = usePhoneLayout();
    const picker = usePickerTarget(holder.picker);
    const [creating, setCreating] = useState(false);
    useShown(holder);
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
    // The games on screen win over an overview from before they came: only a shelf read as empty is an empty library.
    const libraryIsEmpty =
        section.name === "All" &&
        overview?.isEmpty === true &&
        view.results?.phase.name === "Empty" &&
        view.results.query == null &&
        !view.results.reloadFailed;
    const pageSaysSo = view.results?.phase.name === "Failed" || view.results?.reloadFailed === true;
    // While the first page is read, the count's place holds a placeholder of its size, so nothing moves when it comes.
    const count =
        view.results && view.results.phase.name !== "Loading" ? (
            <Count number={view.results.totalText} word={strings.gamesUnit(view.results.total)} />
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
            {phone || !signedIn ? (
                <TabHead
                    title={words.title}
                    kicker={words.kicker}
                    phoneActions={
                        signedIn ? <NewListIcon overview={overview} onClick={() => setCreating(true)} /> : undefined
                    }
                />
            ) : (
                // The side column holds the title, so that the content starts as high as the column.
                <RunningHead kicker={words.kicker} />
            )}
            {view.account.name === "Unknown" && <LibrarySkeleton />}
            {view.account.name === "Unreadable" && <UnreadableBlock onRetry={() => holder.retry()} />}
            {view.account.name === "SignedOut" && <GuestBlock />}
            {signedIn && (
                <div className="bd-lib-layout">
                    {!phone && (
                        <SideColumn
                            heading
                            overview={overview}
                            place={place}
                            loading={!view.overviewFailed}
                            onNewList={() => setCreating(true)}
                        />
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
                        {/* One notice for one outage. A page that failed to read says so itself, with its own Try again. */}
                        {view.overviewFailed && !pageSaysSo && (
                            <SectionNotice
                                kind="failed"
                                action={
                                    <Button variant="secondary" onClick={() => holder.retry()}>
                                        {words.retry}
                                    </Button>
                                }
                            >
                                {overview ? words.reloadFailed : words.failed}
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
                            (libraryIsEmpty ? (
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
                <NewListDialog onClose={() => setCreating(false)} create={(n, d, p) => holder.createList(n, d, p)} />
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
    create: (name: string, description: string, isPublic: boolean) => NewListView;
}) {
    const router = useRouter();
    return (
        <ListFormDialog
            onClose={onClose}
            onSubmit={(name, description, isPublic) => {
                const created = create(name, description, isPublic);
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
                <>
                    <ButtonLink to={app.routes.discover()} variant="primary" size="lg">
                        {words.discover}
                    </ButtonLink>
                    <ButtonLink to={app.routes.libraryImport()} variant="secondary" size="lg">
                        {strings.importGames}
                    </ButtonLink>
                </>
            }
        >
            {words.emptyBody}
        </EmptyBlock>
    );
}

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

/** The overview of lists: each one as a card of stacked covers with its name and how many games it holds. */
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
                            <ListStack covers={list.covers} />
                            <span className="bd-lib-list-card__text">
                                <span className="bd-lib-list-card__name">{list.name}</span>
                                <span className="bd-lib-list-card__count">
                                    {words.games(list.count, list.countText)}
                                    {list.isPublic && (
                                        <Tag size="sm" className="bd-lib-list-card__tag">
                                            {words.listPublic}
                                        </Tag>
                                    )}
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

/**
 * An opened list on a phone, under its bar: the way back to the lists as a running head, the list's Public or Private
 * label, and its description. The page has no tabs. A list not read yet or not found has the way back alone.
 */
function ListAbout({
    trail,
    label,
    description,
}: {
    trail: WayBackLevel[];
    label: ReactNode;
    description: string | null | undefined;
}) {
    return (
        <div className="bd-lib-list-about">
            <RunningHead trail={trail} />
            {label}
            {description && <p className="bd-lib-description">{description}</p>}
        </div>
    );
}

function ListRoute({ listId }: { listId: string }) {
    const app = useApp();
    const router = useRouter();
    const holder = usePageHolder("library-list", () => app.openLibraryList(listId));
    const view = useObservable(holder.state);
    const phone = usePhoneLayout();
    const picker = usePickerTarget(holder.picker);
    const toast = useToast();
    const [dialog, setDialog] = useState<"new" | null>(null);
    // The list as the edit form opened on it. The form keeps its own text, so it outlives the page behind it.
    const [editing, setEditing] = useState<ListHeaderView | null>(null);
    useShown(holder);
    // A form of one account never goes on for the next, nor after a sign-out: it closes, and its text goes with it.
    const signedInNow = view.account.name === "SignedIn";
    // biome-ignore lint/correctness/useExhaustiveDependencies: it runs when the account changed, and only then.
    useEffect(() => {
        setEditing(null);
        setDialog(null);
    }, [view.accountChanges, signedInNow]);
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
    const share = view.shareUrl ? <ShareButton url={view.shareUrl} title={title} inTitleRow /> : undefined;
    // A list can be saved once the overview holds it, since Kotlin saves to the list it knows.
    const editable = view.overview ? header : null;
    const edit = editable && (
        <Button
            variant="secondary"
            icon="edit"
            className="bd-lib-edit"
            aria-label={words.editList}
            onClick={() => setEditing(editable)}
        >
            {words.editListShort}
        </Button>
    );
    const privacy = header && (
        <Tag className="bd-lib-privacy">{header.isPublic ? words.listPublic : words.listPrivate}</Tag>
    );
    const saveList = (saved: ListHeaderView, draft: ListDraft, done: (result: ListSaveView) => void) =>
        holder.save(saved, draft.name, draft.description, draft.isPublic, done);
    // A save that ends after its form was closed says so in a toast, in the words of the form.
    const late = (result: ListSaveView, draft: ListDraft) => {
        if (result.problem === null) {
            if (draft.isPublic === true) toast(words.form.publicNow, "check");
            return;
        }
        const message = saveNotice(result, draft);
        if (message) toast(message, "alert");
    };
    // Both sit at the same place whatever the page behind them shows, so a page that fails does not close the form.
    const dialogs = (
        <>
            {dialog === "new" && (
                <NewListDialog onClose={() => setDialog(null)} create={(n, d, p) => holder.createList(n, d, p)} />
            )}
            {editing && (
                <EditListDialog
                    key={view.accountChanges}
                    header={editing}
                    save={saveList}
                    onClose={() => setEditing(null)}
                    onLate={late}
                    onDelete={() => {
                        setEditing(null);
                        holder.delete();
                        router.navigate(app.routes.librarySection(LibrarySection.Lists), { replace: true });
                    }}
                />
            )}
        </>
    );
    if (view.results.phase.name === "Failed" && !view.notFound && view.account.name === "SignedIn") {
        return (
            <>
                <FailedPage error={view.results.error} onRetry={() => holder.retry()} />
                {dialogs}
            </>
        );
    }
    const signedIn = view.account.name === "SignedIn";
    const listCount = header ? (
        <Count number={header.countText} word={strings.gamesUnit(header.count)} />
    ) : view.notFound ? undefined : (
        <CountSkeleton />
    );
    // "Library" on a phone leads to the lists, which is where the player came from to open a list.
    const trail = [{ label: words.title, to: app.routes.librarySection(LibrarySection.Lists) }, { label: title }];
    return (
        <>
            <div className="bd-page bd-library">
                {phone ? (
                    <BackBar
                        name
                        title={title}
                        action={
                            <>
                                {share}
                                {edit && (
                                    <IconButton
                                        icon="edit"
                                        label={words.editList}
                                        tone="filled"
                                        onClick={() => setEditing(editable)}
                                    />
                                )}
                            </>
                        }
                    />
                ) : (
                    <>
                        {/* The side column leads back to the library, so a list's head has no way back. */}
                        <RunningHead kicker={words.kicker} />
                        {!signedIn && <PageHeading className="bd-title">{words.title}</PageHeading>}
                    </>
                )}
                {phone && signedIn && <ListAbout trail={trail} label={privacy} description={header?.description} />}
                {view.account.name === "Unknown" && <LibrarySkeleton />}
                {view.account.name === "Unreadable" && <UnreadableBlock onRetry={() => holder.retry()} />}
                {view.account.name === "SignedOut" && <GuestBlock />}
                {signedIn && (
                    <div className="bd-lib-layout">
                        {!phone && (
                            <SideColumn
                                heading={false}
                                overview={overview}
                                place={place}
                                // A list's page is not told when the overview fails, so its placeholders stop when the
                                // list itself fails.
                                loading={view.results.phase.name !== "Failed"}
                                onNewList={() => setDialog("new")}
                            />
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
                                    {!phone && header?.description && (
                                        <p className="bd-lib-description">{header.description}</p>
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
                <PickerHost
                    picker={holder.picker}
                    commit={picker.commit}
                    target={picker.target}
                    onClose={picker.close}
                />
            </div>
            {dialogs}
        </>
    );
}
