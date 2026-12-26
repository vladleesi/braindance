// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ReactNode } from "react";
import { usePhoneLayout } from "../browse/PageParts";

/**
 * The title of a group of settings, above its card. On a computer the part's own title is the h2 above it, so a group
 * is an h3. On a phone the bar holds the h1, so a group is an h2.
 */
export function GroupTitle({ id, children }: { id?: string; children: ReactNode }) {
    const phone = usePhoneLayout();
    const Heading = phone ? "h2" : "h3";
    return (
        <Heading id={id} className="bd-settings__group-title">
            {children}
        </Heading>
    );
}
