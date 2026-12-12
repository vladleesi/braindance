// SPDX-License-Identifier: MPL-2.0

import type { BraindanceWeb } from "braindance";
import { StrictMode, useEffect } from "react";
import { AppProvider } from "./bridge/AppContext";
import { ErrorBoundary } from "./components/shell/ErrorBoundary";
import { Shell } from "./components/shell/Shell";
import { ThemeProvider } from "./components/shell/Theme";
import { ToastProvider } from "./components/shell/Toast";
import { Button } from "./components/ui/Button";
import { RouterProvider } from "./router/RouterContext";
import type { Router } from "./router/router";
import { strings } from "./strings";

/** The whole web app around one started Kotlin app and its router. */
export function App({ app, router }: { app: BraindanceWeb; router: Router }) {
    useEffect(() => {
        router.start();
        return () => router.stop();
    }, [router]);
    return (
        <StrictMode>
            <ErrorBoundary fallback={() => <AppFailed />}>
                <AppProvider app={app}>
                    <RouterProvider router={router}>
                        <ThemeProvider>
                            <ToastProvider>
                                <Shell />
                            </ToastProvider>
                        </ThemeProvider>
                    </RouterProvider>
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
