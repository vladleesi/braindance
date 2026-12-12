// SPDX-License-Identifier: MPL-2.0

import type { BraindanceWeb } from "braindance";
import { createContext, type ReactNode, useContext } from "react";

const AppContext = createContext<BraindanceWeb | null>(null);

/** Gives every component the started Kotlin app: its routes, page-wide holders, links, and screen factories. */
export function AppProvider({ app, children }: { app: BraindanceWeb; children: ReactNode }) {
    return <AppContext.Provider value={app}>{children}</AppContext.Provider>;
}

export function useApp(): BraindanceWeb {
    const app = useContext(AppContext);
    if (!app) throw new Error("useApp needs an AppProvider");
    return app;
}
