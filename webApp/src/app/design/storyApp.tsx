// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { BraindanceWeb, LibrarySection, SessionView, UserPart } from "braindance";
import type { ReactNode } from "react";
import { AppProvider, useApp } from "../bridge/AppContext";
import { EntryProvider } from "../router/RouterContext";

/** A value the way the app's observables give it: read now, never changing. */
export function fixed<T>(value: T) {
    return { get: () => value, subscribe: () => () => {} };
}

/** The addresses the pages link to, as Kotlin's route table writes them. */
export const storyRoutes = {
    home: () => "/",
    discover: () => "/discover",
    library: () => "/library",
    librarySection: (section: LibrarySection) =>
        section.name === "All" ? "/library" : `/library/${section.name.toLowerCase()}`,
    libraryImport: () => "/library/import",
    settings: () => "/settings",
    settingsPart: (part: string) => `/settings/${part.toLowerCase()}`,
    signIn: () => "/signin",
    changelog: () => "/changelog",
    user: (handle: string) => `/u/${handle}`,
    userPart: (handle: string, part: UserPart) =>
        part.name === "Overview" ? `/u/${handle}` : `/u/${handle}/${part.name.toLowerCase()}`,
    userList: (handle: string, id: string) => `/u/${handle}/lists/${id}`,
};

/**
 * Gives the story more of the Kotlin app than the theme: the routes, and whatever else a component reads. Anything a
 * story does not give still fails loudly instead of showing made-up data.
 */
export function StoryApp({ children, extra }: { children: ReactNode; extra?: Record<string, unknown> }) {
    const parent = useApp();
    const app = {
        ...parent,
        routes: storyRoutes,
        profileRules: storyProfileRules,
        ...extra,
    } as unknown as BraindanceWeb;
    return (
        <AppProvider app={app}>
            <EntryProvider entryKey={1}>{children}</EntryProvider>
        </AppProvider>
    );
}

/** The profile form's limits and counts, as Kotlin gives them: after trim and NFC, a bio after folding blank lines. */
const storyProfileRules = {
    maxDisplayName: 40,
    maxBio: 160,
    maxHandle: 30,
    displayNameLength: (text: string) => text.trim().normalize("NFC").trim().length,
    bioLength: (text: string) =>
        text
            .trim()
            .replace(/\r\n/g, "\n")
            .replace(/\n{3,}/g, "\n\n")
            .normalize("NFC")
            .trim().length,
};

/** A signed-in or guest session as the account menu reads it. */
export function sessionOf(view: Partial<Record<keyof SessionView, unknown>>): SessionView {
    return {
        signedIn: false,
        label: null,
        email: null,
        resolving: false,
        signingOut: false,
        ...view,
    } as unknown as SessionView;
}
