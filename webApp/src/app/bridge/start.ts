// SPDX-License-Identifier: MPL-2.0

import { type BraindanceWeb, startBraindance, WebConfig } from "braindance";

const started = Symbol.for("braindance.web");

/** The settings the build gives the app. Kotlin checks them and refuses to start with invalid ones. */
export function buildConfig(): WebConfig {
    const env = import.meta.env;
    return new WebConfig(
        env.VITE_API_BASE_URL ?? "",
        env.VITE_WEB_ORIGIN ?? "",
        env.VITE_STAGING === "true",
        env.VITE_APP_VERSION ?? "",
        env.VITE_SOURCE_COMMIT ? env.VITE_SOURCE_COMMIT : null,
        env.DEV,
    );
}

/**
 * Starts the Kotlin app once per page. Its graph keeps page-wide singletons, so a second start would share the first
 * one's HTTP client. The development server can run this module again after an edit, so the started app is kept on
 * the page itself rather than in this module.
 */
export function startOnce(config: () => WebConfig = buildConfig): BraindanceWeb {
    const page = globalThis as unknown as Record<symbol, BraindanceWeb | undefined>;
    const existing = page[started];
    if (existing) return existing;
    const app = startBraindance(config());
    page[started] = app;
    return app;
}
