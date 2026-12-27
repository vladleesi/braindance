// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { PageRef, SearchView } from "braindance";
import { type ReactNode, useEffect, useState } from "react";
import { fn, userEvent, within } from "storybook/test";
import preview from "#storybook/preview";
import { memoryHost } from "../../../../.storybook/memoryHost";
import { fixed, StoryApp, sessionOf, storyRoutes } from "../../design/storyApp";
import { RouterProvider } from "../../router/RouterContext";
import { Router } from "../../router/router";
import { DesktopHeader } from "./Headers";
import { ToastProvider } from "./Toast";

const frame = { chrome: "full", tab: "discover", mobileTab: "discover", account: false, bottomNav: true } as never;

/** What the header reads of the app: the pages' addresses, who is signed in, and the shared search. */
function headerApp(search: Partial<SearchView>) {
    const view = { text: "", phase: { name: "Idle" }, query: null, ...search } as unknown as SearchView;
    return {
        routes: {
            ...storyRoutes,
            discover: () => "/discover",
            releases: () => "/releases",
            news: () => "/news",
            library: () => "/library",
            roadmap: () => "/roadmap",
            changelog: () => "/changelog",
        },
        session: { state: fixed(sessionOf({ signedIn: false })), signOut: fn() },
        search: { state: fixed(view), maxLength: 128, setText: fn(), submit: fn(), clear: fn() },
        ownProfile: { state: fixed(null), refresh: fn() },
        links: { supportMail: "mailto:support@example.test" },
        build: { version: "0.40.0", staging: false, sourceCommit: null },
    };
}

/** A router whose only page is Discover, so the header sees a results page where the story wants one. */
function OnDiscover({ children }: { children: ReactNode }) {
    const [router] = useState(
        () =>
            new Router(
                {
                    resolve: () => ({ kind: { name: "Discover" } }) as unknown as PageRef,
                    canonicalPath: () => "/discover",
                },
                memoryHost(() => {}),
                "/",
            ),
    );
    return <RouterProvider router={router}>{children}</RouterProvider>;
}

/** The browser's own matchMedia, kept so a story that replaces it can put it back for the stories after it. */
const browserMatchMedia = window.matchMedia;

/**
 * The header's compact state answers a window under 1024 px. A story cannot resize the window, so this answers that
 * one media query as a narrow window would and leaves every other query to the browser. It is patched while the story
 * renders, since the header reads the query then, and put back when the story goes.
 */
function NarrowWindow({ children }: { children: ReactNode }) {
    useState(() => {
        window.matchMedia = (query: string) =>
            query === "(width < 64em)"
                ? ({
                      matches: true,
                      media: query,
                      addEventListener: () => {},
                      removeEventListener: () => {},
                  } as unknown as MediaQueryList)
                : browserMatchMedia.call(window, query);
    });
    useEffect(
        () => () => {
            window.matchMedia = browserMatchMedia;
        },
        [],
    );
    return <>{children}</>;
}

const meta = preview.meta({
    title: "Shell/Header",
    component: DesktopHeader,
    args: { frame },
    parameters: { layout: "fullscreen" },
});

/** A window of 1024 px or more: the wordmark, the tag, five links, the field, notifications and the account. */
export const Wide = meta.story({
    decorators: [
        (Story) => (
            <StoryApp extra={headerApp({})}>
                <ToastProvider>
                    <Story />
                </ToastProvider>
            </StoryApp>
        ),
    ],
});

/** Under 1024 px, closed (C0): search is a round button before notifications, and the links all stay. */
export const CompactClosed = meta.story({
    decorators: [
        (Story) => (
            <NarrowWindow>
                <StoryApp extra={headerApp({})}>
                    <ToastProvider>
                        <Story />
                    </ToastProvider>
                </StoryApp>
            </NarrowWindow>
        ),
    ],
});

/** Open and empty (C1): the button opened the field, which takes the row in place of the links. */
export const CompactOpen = meta.story({
    decorators: CompactClosed.input.decorators,
    play: async ({ canvasElement }) => {
        await userEvent.click(within(canvasElement).getByRole("button", { name: "Search games" }));
    },
});

/** On Discover's results (R): the field is open with its text, whatever else is pressed. */
export const CompactResults = meta.story({
    decorators: [
        (Story) => (
            <NarrowWindow>
                <StoryApp extra={headerApp({ text: "witcher", phase: { name: "Results" } as never })}>
                    <OnDiscover>
                        <ToastProvider>
                            <Story />
                        </ToastProvider>
                    </OnDiscover>
                </StoryApp>
            </NarrowWindow>
        ),
    ],
});
