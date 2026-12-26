// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Stand-ins for the profile part of the Kotlin facade: views with its shape, and screens a test can drive.

import type { ProfileSettingsScreen, ProfileSettingsView, UserPart, UserScreen, UserView } from "braindance";
import { vi } from "vitest";
import { FakeObservable } from "./observable";

import { profileSettingsView, userView } from "./profileViews";

export {
    profileSettingsView,
    switchView,
    USER_LIST_ID,
    userCard,
    userListCard,
    userListResults,
    userResults,
    userView,
} from "./profileViews";

export interface FakeUser {
    handle: string;
    part: UserPart;
    listId: string | null;
    state: FakeObservable<UserView>;
    show: ReturnType<typeof vi.fn>;
    setSort: ReturnType<typeof vi.fn>;
    setStatus: ReturnType<typeof vi.fn>;
    loadMore: ReturnType<typeof vi.fn>;
    retry: ReturnType<typeof vi.fn>;
    dispose: ReturnType<typeof vi.fn>;
}

export interface FakeProfileSettings {
    state: FakeObservable<ProfileSettingsView>;
    save: ReturnType<typeof vi.fn>;
    clearSave: ReturnType<typeof vi.fn>;
    isChanged: ReturnType<typeof vi.fn>;
    setSwitch: ReturnType<typeof vi.fn>;
    dismiss: ReturnType<typeof vi.fn>;
    retry: ReturnType<typeof vi.fn>;
    dispose: ReturnType<typeof vi.fn>;
}

export function fakeProfileParts() {
    const users: FakeUser[] = [];
    const profileSettings: FakeProfileSettings[] = [];
    // What the next Public profile screen starts with, for a test that needs saved values on the first draw.
    const seed = { view: profileSettingsView(), user: null as UserView | null };
    const parts = {
        openUser: vi.fn((handle: string, part: UserPart, listId: string | null): UserScreen => {
            const screen: FakeUser = {
                handle,
                part,
                listId,
                state: new FakeObservable(seed.user ?? userView({ handle })),
                show: vi.fn(),
                setSort: vi.fn(),
                setStatus: vi.fn(),
                loadMore: vi.fn(),
                retry: vi.fn(),
                dispose: vi.fn(),
            };
            users.push(screen);
            return screen as unknown as UserScreen;
        }),
        openProfileSettings: vi.fn((): ProfileSettingsScreen => {
            const state = new FakeObservable(seed.view);
            const screen: FakeProfileSettings = {
                state,
                save: vi.fn(),
                clearSave: vi.fn(),
                // The fake's comparison: the form differs from what is saved when any value does.
                isChanged: vi.fn(
                    (displayName: string, handle: string, bio: string) =>
                        displayName.trim() !== state.get().displayName ||
                        handle.trim() !== state.get().handle ||
                        bio.trim() !== state.get().bio,
                ),
                setSwitch: vi.fn(),
                dismiss: vi.fn(),
                retry: vi.fn(),
                dispose: vi.fn(),
            };
            profileSettings.push(screen);
            return screen as unknown as ProfileSettingsScreen;
        }),
    };
    return { parts, users, profileSettings, seed };
}
