// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { LoadStatus, type UserListCard, UserListPhase, UserPart, UserPhase, type UserView } from "braindance";
import { fn } from "storybook/test";
import preview from "#storybook/preview";
import { StoryApp } from "../../design/storyApp";
import { NotAvailable, UserSkeleton } from "../../pages/UserPage";
import { userCard, userListCard, userListResults, userResults, userView } from "../../testing/profileViews";
import { ToastProvider } from "../shell/Toast";
import { GamesGrid, ListsTab, OverviewBody } from "./UserBody";
import { UserHeader, UserTabs } from "./UserHeader";
import { UserListPage, UserListSkeleton } from "./UserListPage";
import "./profile.css";

const cover = (id: number) => `https://images.igdb.com/igdb/image/upload/t_720p/co${id}.webp`;
const games = (count: number, status = false) =>
    Array.from({ length: count }, (_, index) =>
        userCard(index + 1, {
            image: { src: cover(index + 1), variants: [] },
            ...(status ? { status: { name: "Playing" } } : {}),
        }),
    );
const lists = [
    userListCard("a", "Detective stories", "pixel_moth"),
    userListCard("b", "Rainy day comfort", "pixel_moth"),
    userListCard("c", "Beaten in 2026", "pixel_moth"),
];
const withCovers = (id: string, count: number): UserListCard =>
    ({
        ...(userListCard(id, "Cozy weekends") as object),
        covers: games(count).map((card) => card.image),
    }) as unknown as UserListCard;

const meta = preview.meta({
    title: "Profile/Public profile",
    decorators: [
        // A part sits in the page, as it does there. A whole page, such as the loading one, is its own.
        (Story, { parameters }) => (
            <StoryApp>
                <ToastProvider>
                    {(parameters as { wholePage?: boolean }).wholePage ? (
                        <Story />
                    ) : (
                        <div className="bd-page bd-user" style={{ minHeight: 0 }}>
                            <Story />
                        </div>
                    )}
                </ToastProvider>
            </StoryApp>
        ),
    ],
});

/**
 * Someone else's profile: the running head, the picture, the name as the h1, the username and join month, the bio, Share
 * and More.
 */
export const SomeoneElse = meta.story({ render: () => <UserHeader view={userView()} /> });

/** The player's own public profile: Edit profile, and an outline Public tag. No More: nobody reports themselves. */
export const Own = meta.story({ render: () => <UserHeader view={userView({ isOwn: true })} /> });

/** The player's own profile while it is off: the Private tag and the head "Your profile". Only they see this. */
export const OwnPrivate = meta.story({
    render: () => <UserHeader view={userView({ isOwn: true, phase: UserPhase.OwnPrivate })} />,
});

/** Tabs with their counts. A part the owner keeps off has no tab. */
export const Tabs = meta.story({
    render: () => (
        <>
            <UserTabs view={userView()} current={UserPart.Overview} handle="pixel_moth" />
            <UserTabs
                view={userView({ gamesCountText: null, wishlistCountText: null })}
                current={UserPart.Lists}
                handle="pixel_moth"
            />
        </>
    ),
});

/** The overview: Playing now, Recently completed, Lists, and Wishlist. A phone has no See all on Lists. */
export const Overview = meta.story({
    render: () => (
        <OverviewBody
            view={userView({ playing: games(8), completed: games(6), wishlist: games(7), lists })}
            handle="pixel_moth"
        />
    ),
});

/** A profile that shares nothing yet says so instead of showing an empty page. */
export const OverviewEmpty = meta.story({
    render: () => (
        <OverviewBody view={userView({ playing: [], completed: [], wishlist: [], lists: [] })} handle="pixel_moth" />
    ),
});

/** A list's card: the covers stacked and the name and count under them, with none, one, or four covers. */
export const ListCards = meta.story({
    render: () => (
        <ListsTab
            view={userView({
                listResults: userListResults([0, 1, 2, 4].map((count) => withCovers(`l${count}`, count))),
            })}
            onLoadMore={fn()}
            onRetry={fn()}
        />
    ),
});

/** The Games grid with each game's status, then loading, empty, and a failed read with Try again. */
export const GamesStates = meta.story({
    render: () => (
        <>
            <GamesGrid
                results={userResults(games(8, true))}
                empty="No games here yet."
                heading="Games"
                withStatus
                onLoadMore={fn()}
                onRetry={fn()}
            />
            <GamesGrid
                results={userResults([], { phase: LoadStatus.Loading })}
                empty="No games here yet."
                heading="Games"
                withStatus
                onLoadMore={fn()}
                onRetry={fn()}
            />
            <GamesGrid
                results={userResults([])}
                empty="No games here yet."
                heading="Games"
                withStatus
                onLoadMore={fn()}
                onRetry={fn()}
            />
            <GamesGrid
                results={userResults([], { phase: LoadStatus.Failed })}
                empty="No games here yet."
                heading="Games"
                withStatus
                onLoadMore={fn()}
                onRetry={fn()}
            />
        </>
    ),
});

/** The profile while it is read, in the sizes of the picture, the name's lines, and the tabs. */
export const Loading = meta.story({ parameters: { wholePage: true }, render: () => <UserSkeleton /> });

/** The one answer for a profile that is private, hidden, or not there: it names nothing. */
export const NotAvailableView = meta.story({ parameters: { wholePage: true }, render: () => <NotAvailable /> });

const listView = (overrides: Partial<Record<keyof UserView, unknown>> = {}) =>
    userView({
        listPhase: UserListPhase.Shown,
        listName: "Detective stories",
        listDescription: "Slow burns, sharp writing and one talking mouse.",
        listCount: 9,
        listCountText: "9",
        listUpdatedText: "Dec 12, 2026",
        results: userResults(games(9)),
        ...overrides,
    });

/**
 * Someone else's list as a page of its own: the trail, the title with its count and Share, the owner row, and the
 * games.
 */
export const ListPage = meta.story({
    render: () => <UserListPage view={listView()} onLoadMore={fn()} onRetry={fn()} />,
});

/** A name of 60 letters with no space breaks anywhere in the title and in the phone's bar, and stops at two lines there. */
export const ListPageLongName = meta.story({
    render: () => (
        <UserListPage
            view={listView({ listName: "Detective".repeat(7).slice(0, 60) })}
            onLoadMore={fn()}
            onRetry={fn()}
        />
    ),
});

/** The list while it is read, and the same answer for a list that is private, deleted, or never was. */
export const ListPageStates = meta.story({
    render: () => (
        <>
            <UserListSkeleton />
            <UserListPage view={listView({ listPhase: UserListPhase.NotAvailable })} onLoadMore={fn()} onRetry={fn()} />
            <UserListPage view={listView({ results: userResults([]) })} onLoadMore={fn()} onRetry={fn()} />
        </>
    ),
});

/** An owner's name of any length is cut in the running head and never widens the page. Try 40 letters with no space. */
export const ListPageLongOwner = meta.story({
    args: { owner: "Grand Archivist of Forgotten RPG Realms" },
    render: (args) => <UserListPage view={listView({ name: String(args.owner) })} onLoadMore={fn()} onRetry={fn()} />,
});
