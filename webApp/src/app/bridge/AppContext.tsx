// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { BraindanceWeb } from "braindance";
import { createContext, type ReactNode, useContext } from "react";
import { type Preferences, pagePreferences } from "./preferences";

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

const PreferencesContext = createContext<Preferences | null>(null);

/** Gives every component the page's preferences. A test gives its own, over its own storage. */
export function PreferencesProvider({ preferences, children }: { preferences: Preferences; children: ReactNode }) {
    return <PreferencesContext.Provider value={preferences}>{children}</PreferencesContext.Provider>;
}

/** The theme and the library's grid or list choice, which this browser remembers. */
export function usePreferences(): Preferences {
    return useContext(PreferencesContext) ?? pagePreferences();
}
