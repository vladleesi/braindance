// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// What the Settings stories give their components of the Kotlin app, besides the theme: who is signed in, the links,
// and the build.

import { fn } from "storybook/test";
import { fixed, sessionOf, storyRoutes } from "../../design/storyApp";

export const links = {
    supportMail: "mailto:support@example.test",
    privacyPolicy: "https://example.test/privacy",
    terms: "https://example.test/terms",
    licenses: "https://example.test/licenses",
    releaseNotes: "https://example.test/releases",
    discord: "https://example.test/discord",
    reddit: "https://example.test/reddit",
    x: "https://example.test/x",
    bluesky: "https://example.test/bluesky",
    threads: "https://example.test/threads",
    repository: "https://example.test/repository",
    youtube: "https://example.test/youtube",
};

export const build = { version: "0.40.0", staging: false, sourceCommit: null };

/** The parts of the app Settings reads: who is signed in, where the pages are, the links, and the build. */
export const settingsApp = (signedIn: boolean) => ({
    session: { state: fixed(sessionOf({ signedIn, label: signedIn ? "Pixel Moth" : null })), signOut: fn() },
    routes: {
        ...storyRoutes,
        librarySection: (section: { name: string }) =>
            section.name === "All" ? "/library" : `/library/${section.name.toLowerCase()}`,
        about: () => "/about",
        changelog: (version: string | null | undefined) => (version ? `/changelog/${version}` : "/changelog"),
        roadmap: () => "/roadmap",
    },
    authRules: { canDeleteAccount: () => true },
    ownProfile: { state: fixed(signedIn ? "/u/pixel_moth" : null), refresh: () => () => {} },
    links,
    build,
});
