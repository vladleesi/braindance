// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/// <reference types="vite/client" />

interface ImportMetaEnv {
    readonly VITE_API_BASE_URL?: string;
    readonly VITE_WEB_ORIGIN?: string;
    readonly VITE_STAGING?: string;
    readonly VITE_APP_VERSION?: string;
    readonly VITE_SOURCE_COMMIT?: string;
}

interface ImportMeta {
    readonly env: ImportMetaEnv;
}
