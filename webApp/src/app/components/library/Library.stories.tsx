// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import {
    type BraindanceWeb,
    type CollectionPicker,
    type ImageSources,
    LibraryAccountKind,
    type LibraryCard,
    type LibraryListScreen,
    type LibraryListView,
    type LibraryScreen,
    LibrarySection,
    type LibraryView,
    LoadStatus,
    MoreKind,
    type PageRef,
    PickerKind,
    StandingKind,
} from "braindance";
import type { ReactNode } from "react";
import { userEvent, within } from "storybook/test";
import preview from "#storybook/preview";
import { PreferencesProvider, usePreferences } from "../../bridge/AppContext";
import { LibraryViewKind } from "../../bridge/preferences";
import { fixed, StoryApp, sessionOf } from "../../design/storyApp";
import LibraryPage from "../../pages/LibraryPage";
import {
    LIST_ID,
    libraryCard,
    libraryListView,
    libraryResults,
    libraryView,
    overviewView,
    pickerView,
} from "../../testing/libraryViews";
import { FakeObservable } from "../../testing/observable";
import { ToastProvider } from "../shell/Toast";

const LIST_PATH = (id: string) => `/lists/${id}`;

/** A cover that needs no network: a gradient in a hue that follows the game's number, so a grid reads as covers. */
function cover(id: number): ImageSources {
    const hue = (id * 47) % 360;
    const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="300" height="400"><defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="hsl(${hue} 38% 34%)"/><stop offset="1" stop-color="hsl(${(hue + 40) % 360} 42% 18%)"/></linearGradient></defs><rect width="300" height="400" fill="url(#g)"/></svg>`;
    return { src: `data:image/svg+xml,${encodeURIComponent(svg)}`, variants: [] } as unknown as ImageSources;
}

const TITLES = [
    "The Witcher 3: Wild Hunt",
    "Monster Hunter Wilds",
    "Rob Run",
    "Untitled Goose Game",
    "Yakuza 6: The Song of Life",
    "The Legend of Zelda: Ocarina of Time",
    "Shenmue III",
    "Genji: Dawn of the Samurai",
    "Replaced",
    "No Asteroids",
    "Mouse: P.I. For Hire",
    "Cursed Words",
];
const STATUSES = ["Playing", "Playing", "Playing", "Completed", "Completed", "Completed", "Completed", "Completed"];
const STATUS_AT = (index: number) =>
    STATUSES[index] ?? ["Backlog", "Backlog", "Paused", "Dropped"][index - 8] ?? "Backlog";

/** [count] games. On a list, a game that is not in the library has no status and says so. */
const games = (count = 12, onList = false): LibraryCard[] =>
    Array.from({ length: count }, (_, index) =>
        libraryCard(index + 1, {
            title: TITLES[index % TITLES.length],
            image: cover(index + 1),
            ...(onList && index === count - 1
                ? { standing: StandingKind.NotInLibrary, status: null }
                : { status: { name: STATUS_AT(index % 12) } }),
            releaseText: `${2026 - (index % 9)}`,
            addedText: "Dec 14, 2026",
            addedShortText: "Dec 14",
        }),
    );

const covers = (count: number) => Array.from({ length: count }, (_, index) => cover(index + 3));
const aList = (id: string, name: string, count: number, isPublic = false) => ({
    id,
    name,
    path: LIST_PATH(id),
    count,
    countText: String(count),
    isPublic,
    covers: covers(Math.min(count, 4)),
});

const threeLists = [
    aList(LIST_ID, "Co-op nights", 12, true),
    aList("l-2", "Favorites", 8),
    aList("l-3", "Soulslikes", 5),
];
const overview = (overrides: Record<string, unknown> = {}) =>
    overviewView({
        statuses: ["Playing", "Completed", "Backlog", "Paused", "Dropped"].map((name, index) => ({
            status: { name },
            count: [3, 18, 8, 2, 2][index],
            countText: String([3, 18, 8, 2, 2][index]),
            path: `/library/${name.toLowerCase()}`,
        })),
        collectionCount: 33,
        collectionCountText: "33",
        wishlistCount: 9,
        wishlistCountText: "9",
        lists: threeLists,
        ...overrides,
    });
const manyLists = (count: number, longNames = false) =>
    Array.from({ length: count }, (_, index) =>
        aList(
            `m-${index}`,
            longNames && index % 6 === 0 ? "Soulslike".repeat(7).slice(0, 60) : `List number ${index + 1}`,
            (index * 7) % 40,
            index % 5 === 0,
        ),
    );

const gamesResults = (overrides: Record<string, unknown> = {}, count = 12) =>
    libraryResults(
        {
            total: 33,
            totalText: "33",
            loadedCount: count,
            loadedCountText: String(count),
            more: MoreKind.Available,
            ...overrides,
        },
        games(count),
    );

const sectionView = (section: LibrarySection, overrides: Record<string, unknown> = {}): LibraryView =>
    libraryView({ overview: overview(), results: gamesResults(), ...overrides }, section);

const listView = (overrides: Record<string, unknown> = {}): LibraryListView =>
    libraryListView({
        header: {
            id: LIST_ID,
            name: "Co-op nights",
            description:
                "Games that work with friends on the couch or online. Lists can hold any game, in your library or not.",
            count: 12,
            countText: "12",
            isPublic: true,
        },
        overview: overview(),
        results: libraryResults(
            { total: 12, totalText: "12", loadedCount: 6, loadedCountText: "6", more: MoreKind.Available },
            games(6, true),
        ),
        ...overrides,
    });

/** A picker that opens when a button asks, with the answer Kotlin gives, so the row menu can be seen. */
function storyPicker(): CollectionPicker {
    const closed = pickerView({ kind: PickerKind.Closed });
    const state = new FakeObservable(closed);
    const nothing = () => undefined;
    return {
        state,
        open: () => state.set(pickerView({ standing: StandingKind.InCollection, status: { name: "Playing" } })),
        close: () => state.set(closed),
        retry: nothing,
        pickStatus: nothing,
        removeFromCollection: nothing,
        removeFromWishlist: nothing,
        toggleList: nothing,
        removeFromList: nothing,
        prefetch: nothing,
        createList: () => null,
    } as unknown as CollectionPicker;
}

/** What a library screen holds besides its view: stand-ins that only keep the page's calls from failing. */
function screenOf(view: unknown) {
    const nothing = () => undefined;
    return {
        state: new FakeObservable(view),
        picker: storyPicker(),
        dispose: nothing,
        revalidate: nothing,
        setSort: nothing,
        setSearch: nothing,
        loadMore: nothing,
        retry: nothing,
        createList: () => ({ id: LIST_ID, problem: null, path: LIST_PATH(LIST_ID) }),
        edit: () => null,
        setPublic: nothing,
        delete: nothing,
    };
}

/** The grid or the list view, as the player chose it. */
function Layout({ kind, children }: { kind: LibraryViewKind; children: ReactNode }) {
    const parent = usePreferences();
    const preferences = {
        ...parent,
        libraryView: { state: new FakeObservable(kind), choose: () => undefined },
    } as unknown as typeof parent;
    return <PreferencesProvider preferences={preferences}>{children}</PreferencesProvider>;
}

const sectionPage = (section: LibrarySection) => ({ kind: { name: "Library" }, section }) as unknown as PageRef;
const listPage = { kind: { name: "LibraryList" }, listId: LIST_ID } as unknown as PageRef;

/** The library page itself with a stand-in for each screen Kotlin would open, so every state is the real page's. */
function LibraryStory({
    view,
    section = LibrarySection.All,
    list,
    kind = LibraryViewKind.Grid,
    profile = "/u/pixel_moth",
}: {
    view?: LibraryView;
    section?: LibrarySection;
    list?: LibraryListView;
    kind?: LibraryViewKind;
    profile?: string | null;
}) {
    const extra = {
        libraryRules: { maxName: 60, maxDescription: 300, maxSearch: 100 },
        session: { state: fixed(sessionOf({ signedIn: true, label: "Pixel Moth" })) },
        ownProfile: { state: fixed(profile), refresh: () => undefined },
        openLibrary: () => screenOf(view) as unknown as LibraryScreen,
        openLibraryList: () => screenOf(list) as unknown as LibraryListScreen,
    } as unknown as Partial<BraindanceWeb>;
    return (
        <StoryApp extra={extra}>
            <ToastProvider>
                <Layout kind={kind}>
                    <div className="bd-app">
                        <main className="bd-main">
                            <LibraryPage page={list ? listPage : sectionPage(section)} path="/library" />
                        </main>
                    </div>
                </Layout>
            </ToastProvider>
        </StoryApp>
    );
}

const meta = preview.meta({
    title: "Library/Pages",
    parameters: { layout: "fullscreen" },
});

/** All games as covers, with the side column from 900 px, the tabs and chips on a phone, and Load more. */
export const AllGames = meta.story({ render: () => <LibraryStory view={sectionView(LibrarySection.All)} /> });

/** A count Kotlin formatted keeps its grouping, and a phone's count, sort and view share one line at 320px. */
export const LargeCount = meta.story({
    render: () => (
        <LibraryStory
            view={sectionView(LibrarySection.All, {
                overview: overview({ collectionCount: 1234, collectionCountText: "1,234" }),
                results: gamesResults({ total: 1234, totalText: "1,234" }),
            })}
        />
    ),
});

/** All games as the table on a computer and as rows on a phone. */
export const AllGamesTable = meta.story({
    render: () => <LibraryStory view={sectionView(LibrarySection.All)} kind={LibraryViewKind.List} />,
});

/** One status's shelf: Completed, with its link current in the column and its chip chosen on a phone. */
export const StatusShelf = meta.story({
    render: () => (
        <LibraryStory
            section={LibrarySection.Completed}
            view={sectionView(LibrarySection.Completed, { results: gamesResults({ total: 18, totalText: "18" }) })}
        />
    ),
});

/** The wishlist: the release year in each line, and a sort by release first. */
export const Wishlist = meta.story({
    render: () => (
        <LibraryStory
            section={LibrarySection.Wishlist}
            view={sectionView(LibrarySection.Wishlist, {
                results: gamesResults({ total: 9, totalText: "9", more: MoreKind.None }, 9),
            })}
        />
    ),
});

/** The lists overview: a card for each list, with its covers, its count and the Public tag. */
export const ListsOverview = meta.story({
    render: () => (
        <LibraryStory section={LibrarySection.Lists} view={sectionView(LibrarySection.Lists, { results: null })} />
    ),
});

/** An opened public list on a computer: the list's name as the h1, the tag, Share and Edit, and its description. */
export const OpenListPublic = meta.story({ render: () => <LibraryStory list={listView()} /> });

/** The same list when it is private. Only its player sees it, and the tag says so. */
export const OpenListPrivate = meta.story({
    render: () => (
        <LibraryStory
            list={listView({
                header: {
                    id: LIST_ID,
                    name: "Soulslikes",
                    description: "Hard, patient, rewarding.",
                    count: 5,
                    countText: "5",
                    isPublic: false,
                },
            })}
        />
    ),
});

/** Six and twelve lists: the side column is taller than a short window, and fits a tall one. */
export const SixLists = meta.story({
    render: () => (
        <LibraryStory view={sectionView(LibrarySection.All, { overview: overview({ lists: manyLists(6) }) })} />
    ),
});

export const TwelveLists = meta.story({
    render: () => (
        <LibraryStory view={sectionView(LibrarySection.All, { overview: overview({ lists: manyLists(12) }) })} />
    ),
});

/** Thirty lists: the side column is taller than the window, so it does not stick and goes with the page. */
export const ThirtyLists = meta.story({
    render: () => (
        <LibraryStory view={sectionView(LibrarySection.All, { overview: overview({ lists: manyLists(30) }) })} />
    ),
});

/** The lists overview with thirty lists. */
export const ThirtyListsOverview = meta.story({
    render: () => (
        <LibraryStory
            section={LibrarySection.Lists}
            view={sectionView(LibrarySection.Lists, { results: null, overview: overview({ lists: manyLists(30) }) })}
        />
    ),
});

const LONG = "Soulslike".repeat(7).slice(0, 60);

/** Names of 60 letters with no space, in the column, the overview's cards, and a list's own page. */
export const LongNames = meta.story({
    render: () => (
        <LibraryStory
            list={listView({
                header: { id: LIST_ID, name: LONG, description: LONG, count: 12, countText: "12", isPublic: true },
                overview: overview({
                    lists: [
                        aList(LIST_ID, LONG, 12, true),
                        aList("l-long", LONG.toUpperCase(), 8),
                        ...threeLists.slice(1),
                    ],
                }),
            })}
        />
    ),
});

/** The lists overview with the same long names: a card's name takes two lines on a phone. */
export const LongNamesOverview = meta.story({
    render: () => (
        <LibraryStory
            section={LibrarySection.Lists}
            view={sectionView(LibrarySection.Lists, {
                results: null,
                overview: overview({
                    lists: [
                        aList(LIST_ID, LONG, 12, true),
                        aList("l-long", LONG.toUpperCase(), 8),
                        ...threeLists.slice(1),
                    ],
                }),
            })}
        />
    ),
});

/** The first read: the five statuses and three list bars in the column, the count's bar, and the covers' places. */
export const Loading = meta.story({
    render: () => (
        <LibraryStory
            view={libraryView({
                overview: null,
                results: libraryResults(
                    { phase: LoadStatus.Loading, total: 0, totalText: "0", more: MoreKind.None },
                    [],
                ),
            })}
        />
    ),
});

/** The account is not known yet, so the page shows its skeleton and asks for nothing. */
export const AccountUnknown = meta.story({
    render: () => (
        <LibraryStory view={libraryView({ account: LibraryAccountKind.Unknown, overview: null, results: null })} />
    ),
});

/** A guest: the invitation to sign in, with no column and no request. */
export const Guest = meta.story({
    render: () => (
        <LibraryStory view={libraryView({ account: LibraryAccountKind.SignedOut, overview: null, results: null })} />
    ),
});

/** A library with nothing in it: the column stays, and the block says what to do. */
export const EmptyLibrary = meta.story({
    render: () => (
        <LibraryStory
            view={sectionView(LibrarySection.All, {
                overview: overview({
                    isEmpty: true,
                    collectionCount: 0,
                    collectionCountText: "0",
                    wishlistCount: 0,
                    wishlistCountText: "0",
                    lists: [],
                    statuses: ["Playing", "Completed", "Backlog", "Paused", "Dropped"].map((name) => ({
                        status: { name },
                        count: 0,
                        countText: "0",
                        path: `/library/${name.toLowerCase()}`,
                    })),
                }),
                results: libraryResults({}, []),
            })}
        />
    ),
});

/** A search that matches nothing, and a shelf with nothing on it. */
export const NoMatch = meta.story({
    render: () => (
        <LibraryStory
            view={sectionView(LibrarySection.All, {
                results: libraryResults({ searchText: "zzzzzz", query: "zzzzzz", total: 0, totalText: "0" }, []),
            })}
        />
    ),
});

/** The first read failed: one notice for the outage, with its Try again. */
export const Failed = meta.story({
    render: () => (
        <LibraryStory
            view={libraryView({
                overview: null,
                overviewFailed: true,
                results: libraryResults(
                    { phase: LoadStatus.Failed, total: 0, totalText: "0", more: MoreKind.None },
                    [],
                ),
            })}
        />
    ),
});

/** Only the counts failed: the games show, and one notice says so. */
export const OverviewFailed = meta.story({
    render: () => <LibraryStory view={sectionView(LibrarySection.All, { overview: null, overviewFailed: true })} />,
});

/** The sort's list, open under its button on a computer and as a sheet on a phone. */
export const SortOpen = meta.story({
    render: () => <LibraryStory view={sectionView(LibrarySection.All)} />,
    play: async ({ canvasElement }) => {
        await userEvent.click(await within(canvasElement).findByRole("button", { name: /^Sort/ }));
    },
});

/** A row's menu, open in the table: the status and the lists for one game. */
export const RowMenu = meta.story({
    render: () => <LibraryStory view={sectionView(LibrarySection.All)} kind={LibraryViewKind.List} />,
    play: async ({ canvasElement }) => {
        const buttons = await within(canvasElement).findAllByRole("button", { name: /^More actions for/ });
        await userEvent.click(buttons[0] as HTMLElement);
    },
});

/** The New list dialog, opened from the column's plus. A phone's plus is in the top bar. */
export const NewListDialog = meta.story({
    render: () => (
        <LibraryStory view={sectionView(LibrarySection.Lists, { results: null })} section={LibrarySection.Lists} />
    ),
    play: async ({ canvasElement }) => {
        const button = await within(canvasElement).findAllByRole("button", { name: "New list" });
        await userEvent.click(button[0] as HTMLElement);
    },
});
