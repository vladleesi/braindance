// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ReactNode } from "react";
import { Link } from "../../router/Link";
import { strings } from "../../strings";
import { Icon } from "./Icon";

/**
 * A section's h2 with an optional "See all" link to its full list, or "View all" to another page that shows more, such
 * as the Releases page for the week's releases.
 */
export function SectionHeader({
    title,
    seeAll,
    viewAll,
    id,
    note,
    controls,
}: {
    title: string;
    /** A short line after the title, such as the dates a section covers. Wide screens only. */
    note?: string | null;
    seeAll?: string;
    viewAll?: string;
    id?: string;
    /** Controls for what the header introduces, such as a row's Previous and Next, after its links. */
    controls?: ReactNode;
}) {
    return (
        <div className="bd-section-header">
            {note ? (
                <div className="bd-section-header__heading">
                    <h2 id={id} className="bd-section-header__title">
                        {title}
                    </h2>
                    <span className="bd-section-header__note">{note}</span>
                </div>
            ) : (
                <h2 id={id} className="bd-section-header__title">
                    {title}
                </h2>
            )}
            {seeAll && (
                <Link to={seeAll} className="bd-text-link bd-text-link--right" aria-label={strings.seeAllOf(title)}>
                    {strings.seeAll}
                    <Icon name="chevronRight" size={16} strokeWidth={2} />
                </Link>
            )}
            {viewAll && (
                <Link to={viewAll} className="bd-text-link bd-text-link--right" aria-label={strings.viewAllOf(title)}>
                    {strings.viewAll}
                    <Icon name="chevronRight" size={16} strokeWidth={2} />
                </Link>
            )}
            {controls}
        </div>
    );
}
