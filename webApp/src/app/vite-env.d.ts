// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/// <reference types="vite/client" />

interface ImportMetaEnv {
    readonly VITE_API_BASE_URL?: string;
    readonly VITE_WEB_ORIGIN?: string;
    readonly VITE_STAGING?: string;
    readonly VITE_APP_VERSION?: string;
    readonly VITE_SOURCE_COMMIT?: string;
    /** The Google Analytics measurement ID of this environment, or empty when visit counting is off. */
    readonly VITE_GA_MEASUREMENT_ID?: string;
    /** The Sentry DSN, or empty when error reports are off. */
    readonly VITE_SENTRY_DSN?: string;
}

interface ImportMeta {
    readonly env: ImportMetaEnv;
}
