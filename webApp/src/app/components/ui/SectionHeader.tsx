// SPDX-License-Identifier: MPL-2.0

import { Link } from "../../router/Link";
import { strings } from "../../strings";
import { Icon } from "./Icon";

/** A section's h2 with an optional "See all" link to its full list. */
export function SectionHeader({ title, seeAll, id }: { title: string; seeAll?: string; id?: string }) {
    return (
        <div className="bd-section-header">
            <h2 id={id} className="bd-section-header__title">
                {title}
            </h2>
            {seeAll && (
                <Link to={seeAll} className="bd-text-link bd-text-link--right" aria-label={strings.seeAllOf(title)}>
                    {strings.seeAll}
                    <Icon name="chevronRight" size={16} strokeWidth={2} />
                </Link>
            )}
        </div>
    );
}
