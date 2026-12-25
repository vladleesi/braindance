// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { BraindanceWeb } from "braindance";
import { type ReactNode, StrictMode, useEffect } from "react";
import { AppProvider, PreferencesProvider } from "./bridge/AppContext";
import type { Preferences } from "./bridge/preferences";
import { ErrorBoundary } from "./components/shell/ErrorBoundary";
import { Shell } from "./components/shell/Shell";
import { ThemeProvider } from "./components/shell/Theme";
import { ToastProvider } from "./components/shell/Toast";
import { Button } from "./components/ui/Button";
import { RouterProvider } from "./router/RouterContext";
import type { Router } from "./router/router";
import { strings } from "./strings";

/**
 * The whole web app around one started Kotlin app and its router. [preferences] is for a test that brings its own. The
 * page reads its own from the browser.
 */
export function App({ app, router, preferences }: { app: BraindanceWeb; router: Router; preferences?: Preferences }) {
    useEffect(() => {
        router.start();
        return () => router.stop();
    }, [router]);
    return (
        <StrictMode>
            <ErrorBoundary fallback={() => <AppFailed />}>
                <AppProvider app={app}>
                    <PreferencesOverride preferences={preferences}>
                        <RouterProvider router={router}>
                            <ThemeProvider>
                                <ToastProvider>
                                    <Shell />
                                </ToastProvider>
                            </ThemeProvider>
                        </RouterProvider>
                    </PreferencesOverride>
                </AppProvider>
            </ErrorBoundary>
        </StrictMode>
    );
}

/**
 * What shows when something outside a page fails to draw, such as the header: a plain message and a way to reload,
 * instead of an empty document. It needs nothing from the app, which may be what failed.
 */
function AppFailed() {
    return (
        <div className="bd-start-failed" role="alert">
            <p>{strings.appFailed}</p>
            <Button variant="primary" onClick={() => window.location.reload()}>
                {strings.reloadPage}
            </Button>
        </div>
    );
}

/** Gives the app the preferences a test brought, or leaves the page's own. */
function PreferencesOverride({ preferences, children }: { preferences: Preferences | undefined; children: ReactNode }) {
    return preferences ? <PreferencesProvider preferences={preferences}>{children}</PreferencesProvider> : children;
}
