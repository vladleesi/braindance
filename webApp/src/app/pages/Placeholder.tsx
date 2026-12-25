// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ReactNode } from "react";
import { PageHeading } from "../router/PageHeading";
import { usePageTitle } from "../router/title";
import { strings } from "../strings";

/** A page that its own package replaces: its heading, its tab title, and a note. */
export function Placeholder({
    title,
    documentTitle = true,
    children,
}: {
    title: string;
    documentTitle?: boolean;
    children?: ReactNode;
}) {
    usePageTitle(documentTitle ? title : null);
    return (
        <div className="bd-page bd-placeholder">
            <PageHeading className="bd-title">{title}</PageHeading>
            <p className="bd-lead">{strings.placeholderNote}</p>
            {children}
        </div>
    );
}
