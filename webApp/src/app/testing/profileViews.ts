// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Views with the shape the profile part of the Kotlin facade gives: a profile page, its cards and results, and the
// settings of the Public profile part. Plain data with no test runner in it, so Storybook draws them as the tests do.

import {
    FormSaveKind,
    type ImageSources,
    LibrarySortKey,
    LoadStatus,
    MoreKind,
    ProfileSettingsPhase,
    type ProfileSettingsView,
    type SwitchView,
    type UserCard,
    type UserListCard,
    UserListPhase,
    type UserListResults,
    UserPhase,
    type UserResults,
    type UserView,
} from "braindance";

/** An image with no smaller sizes, as the fixtures give covers. */
function image(src: string): ImageSources {
    return { src, variants: [] } as unknown as ImageSources;
}

export const USER_LIST_ID = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b";

export function userCard(id: number, overrides: Partial<Record<keyof UserCard, unknown>> = {}): UserCard {
    return {
        id,
        title: `Game ${id}`,
        path: `/games/${id}`,
        image: image(`https://images.igdb.com/igdb/image/upload/t_720p/cover${id}.webp`),
        status: null,
        releaseKind: { name: "Year" },
        releaseText: "2026",
        ...overrides,
    } as unknown as UserCard;
}

export function userListCard(id: string, name: string, handle = "pixel_moth"): UserListCard {
    return {
        id,
        name,
        description: null,
        path: `/u/${handle}/lists/${id}`,
        count: 9,
        countText: "9",
        updatedText: "Dec 12, 2026",
        covers: [],
    } as unknown as UserListCard;
}

export function userResults(cards: UserCard[] = [], overrides: Partial<Record<keyof UserResults, unknown>> = {}) {
    return {
        phase: cards.length === 0 ? LoadStatus.Empty : LoadStatus.Ready,
        error: null,
        cards,
        total: cards.length,
        totalText: String(cards.length),
        loadedCountText: String(cards.length),
        more: MoreKind.None,
        moreError: null,
        reloading: false,
        reloadFailed: false,
        sort: LibrarySortKey.Added,
        ...overrides,
    } as unknown as UserResults;
}

export function userListResults(
    cards: UserListCard[] = [],
    overrides: Partial<Record<keyof UserListResults, unknown>> = {},
) {
    return {
        phase: cards.length === 0 ? LoadStatus.Empty : LoadStatus.Ready,
        error: null,
        cards,
        total: cards.length,
        totalText: String(cards.length),
        loadedCountText: String(cards.length),
        more: MoreKind.None,
        moreError: null,
        ...overrides,
    } as unknown as UserListResults;
}

/** A profile page in [overrides]'s phase: Pixel Moth's, ready, unless a test says otherwise. */
export function userView(overrides: Partial<Record<keyof UserView, unknown>> = {}): UserView {
    return {
        phase: UserPhase.Ready,
        error: null,
        handle: "pixel_moth",
        name: "Pixel Moth",
        bio: "Action games, long RPGs, and anything with a good parry.",
        joinedText: "March 2026",
        isOwn: false,
        gamesCount: 128,
        gamesCountText: "128",
        wishlistCount: 24,
        wishlistCountText: "24",
        listsCount: 3,
        listsCountText: "3",
        playing: [userCard(1), userCard(2)],
        completed: [userCard(3)],
        wishlist: [userCard(4)],
        lists: [userListCard(USER_LIST_ID, "Detective stories")],
        statuses: [],
        status: null,
        results: userResults([userCard(5, { status: { name: "Playing" } })]),
        wishlistResults: userResults([userCard(4)]),
        listResults: userListResults([userListCard(USER_LIST_ID, "Detective stories")]),
        listPhase: UserListPhase.None,
        listName: null,
        listDescription: null,
        listCount: null,
        listCountText: null,
        listUpdatedText: null,
        shareUrl: "https://app.example/u/pixel_moth",
        ...overrides,
    } as unknown as UserView;
}

export function switchView(on = false, overrides: Partial<Record<keyof SwitchView, unknown>> = {}): SwitchView {
    return { on, saving: false, message: null, ...overrides } as unknown as SwitchView;
}

/** The settings of a player who has chosen a username and keeps everything off. */
export function profileSettingsView(
    overrides: Partial<Record<keyof ProfileSettingsView, unknown>> = {},
): ProfileSettingsView {
    return {
        phase: ProfileSettingsPhase.Ready,
        error: null,
        displayName: "",
        handle: "",
        bio: "",
        hidden: false,
        publicProfile: switchView(),
        games: switchView(),
        wishlist: switchView(),
        save: FormSaveKind.Idle,
        saveCount: 0,
        account: 0,
        problem: null,
        ...overrides,
    } as unknown as ProfileSettingsView;
}
