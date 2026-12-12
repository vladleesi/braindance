// SPDX-License-Identifier: MPL-2.0

import "../src/app/styles/index.css";
import "../src/app/design/design.css";
import addonA11y from "@storybook/addon-a11y";
import addonDocs from "@storybook/addon-docs";
import { definePreview } from "@storybook/react-vite";
import type { BraindanceWeb } from "braindance";
import { type ReactNode, useState } from "react";
import { action } from "storybook/actions";
import { AppProvider } from "../src/app/bridge/AppContext";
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
    return { theme: { state } } as unknown as BraindanceWeb;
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
            </AppProvider>
        ),
    ],
});
