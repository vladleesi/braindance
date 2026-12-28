// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import "../src/app/styles/index.css";
import "../src/app/design/design.css";
import addonA11y from "@storybook/addon-a11y";
import addonDocs from "@storybook/addon-docs";
import { definePreview } from "@storybook/react-vite";
import type { BraindanceWeb } from "braindance";
import { type ReactNode, useState } from "react";
import { action } from "storybook/actions";
import { AppProvider, PreferencesProvider } from "../src/app/bridge/AppContext";
import type { Preferences } from "../src/app/bridge/preferences";
import { ThemeProvider } from "../src/app/components/shell/Theme";
import { RouterProvider } from "../src/app/router/RouterContext";
import { Router } from "../src/app/router/router";
import { memoryHost } from "./memoryHost";

type Theme = "dark" | "light";

/**
 * The part of the Kotlin app the shared components read: the theme. Stories go through the app's own ThemeProvider,
 * so the page's `data-theme` and the light wordmark follow the toolbar exactly as they follow the user's choice. Each
 * theme's view is one object, since the provider reads it as an external store that must return the same instance
 * until it changes.
 */
const storyApps: Record<Theme, BraindanceWeb> = {
    dark: themeOnlyApp(false),
    light: themeOnlyApp(true),
};

function themeOnlyApp(light: boolean): BraindanceWeb {
    const view = { lightOverride: light };
    const state = { get: () => view, subscribe: () => () => {} };
    // Anything else a story reads from the app fails loudly with a TypeError instead of showing made-up data.
    const toastRules = { shownMillis: 4000, shownWithActionMillis: 6000 };
    return { theme: { state }, toastRules } as unknown as BraindanceWeb;
}

/**
 * The theme the toolbar chose, as the page's preferences give it: the theme provider reads them, and without them it
 * would follow this browser's own setting and ignore the toolbar. Each theme's view is one object, as above.
 */
const storyPreferences: Record<Theme, Preferences> = {
    dark: themeOnlyPreferences(false),
    light: themeOnlyPreferences(true),
};

function themeOnlyPreferences(light: boolean): Preferences {
    const view = { mode: light ? "light" : "dark", lightOverride: light };
    const store = <T,>(value: T) => ({ get: () => value, subscribe: () => () => {} });
    return {
        theme: { state: store(view), choose: () => {} },
        libraryView: { state: store("grid"), choose: () => {} },
        changelogSeen: { state: store(null), markSeen: () => {} },
        developmentNote: { state: store(null), hide: () => {} },
    } as unknown as Preferences;
}

/** No address is an app page here, so links show their href and a click only logs where it would go. */
const noPages = { resolve: () => null, canonicalPath: () => "/" };

function StoryRouter({ children }: { children: ReactNode }) {
    const [router] = useState(() => {
        // The router writes its first address while it starts. Only the clicks after that are logged.
        let started = false;
        const log = action("navigate");
        const router = new Router(
            noPages,
            memoryHost((address) => started && log(address)),
            "/",
        );
        started = true;
        return router;
    });
    return <RouterProvider router={router}>{children}</RouterProvider>;
}

export default definePreview({
    addons: [addonDocs(), addonA11y()],
    tags: ["autodocs"],
    globalTypes: {
        theme: {
            description: "The app's theme",
            toolbar: {
                title: "Theme",
                icon: "mirror",
                items: [
                    { value: "dark", title: "Dark", icon: "moon" },
                    { value: "light", title: "Light", icon: "sun" },
                ],
                dynamicTitle: true,
            },
        },
    },
    initialGlobals: { theme: "dark" },
    parameters: {
        controls: { expanded: true, sort: "requiredFirst" },
        options: {
            storySort: { order: ["Foundations", ["Tokens", "Typography", "Trail"], "Brand", "UI"] },
        },
    },
    decorators: [
        (Story, { globals, viewMode }) => (
            <AppProvider app={storyApps[globals.theme === "light" ? "light" : "dark"]}>
                <PreferencesProvider preferences={storyPreferences[globals.theme === "light" ? "light" : "dark"]}>
                    <ThemeProvider>
                        <StoryRouter>
                            {/* Docs pages stay light, so each story there sits on the theme's own page colour. */}
                            {viewMode === "docs" ? (
                                <div className="sb-docs-canvas">
                                    <Story />
                                </div>
                            ) : (
                                <Story />
                            )}
                        </StoryRouter>
                    </ThemeProvider>
                </PreferencesProvider>
            </AppProvider>
        ),
    ],
});
