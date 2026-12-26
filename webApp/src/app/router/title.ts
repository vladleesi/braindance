// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useEffect } from "react";
import { strings } from "../strings";

/**
 * Names the page in the browser tab as "<name> | Braindance" once [name] is known. Until then, and on a page that never
 * names itself, the tab shows "Braindance", so the tab and its history entries say where they lead.
 */
export function usePageTitle(name: string | null | undefined): void {
    useEffect(() => {
        document.title = name ? `${name}${strings.titleSuffix}` : strings.appName;
    }, [name]);
}

/** Sets the whole tab title, for Home, which keeps the title it is served with. */
export function useDocumentTitle(title: string): void {
    useEffect(() => {
        document.title = title;
    }, [title]);
}

/** Rendered once per history entry before the page, so a page that has not named itself shows "Braindance". */
export function TitleReset() {
    useEffect(() => {
        document.title = strings.appName;
    }, []);
    return null;
}
