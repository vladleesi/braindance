// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { MouseEvent, ReactNode } from "react";
import { Link } from "../../router/Link";
import { strings } from "../../strings";
import type { Crumb } from "./Breadcrumb";

/** One level of the way back. [onClick] is for a page drawn again in place, such as Discover without results. */
export interface WayBackLevel extends Crumb {
    onClick?: (event: MouseEvent<HTMLAnchorElement>) => void;
}

/**
 * The first row of a page without a picture hero: a strap line and a rule that fills the row. A main page gives a short
 * [kicker] that never repeats its title. A deeper page gives the [trail] instead, whose strap names the page above and
 * links back to it. The page's own name stays in the list as hidden text with `aria-current`, so screen readers still
 * hear where they are. The title follows 24px under the row.
 *
 * [actions] are round buttons between the strap and the rule, such as Releases' month buttons. They are 44px high and
 * add nothing to the row's 20px. A kicker that the buttons change is a [live] region, so its new words are read out
 * and the buttons keep the focus.
 */
export function RunningHead({
    kicker,
    trail,
    actions,
    live = false,
}: {
    kicker?: string;
    trail?: WayBackLevel[];
    actions?: ReactNode;
    live?: boolean;
}) {
    return (
        <div className="bd-running-head">
            {trail ? (
                <WayBack trail={trail} />
            ) : (
                <span className="bd-running-head__strap" {...(live ? { role: "status" } : {})}>
                    {kicker}
                </span>
            )}
            {actions && <span className="bd-running-head__actions">{actions}</span>}
            <span className="bd-running-head__rule" aria-hidden="true" />
        </div>
    );
}

function WayBack({ trail }: { trail: WayBackLevel[] }) {
    return (
        <nav aria-label={strings.breadcrumb} className="bd-running-head__trail">
            <ol>
                {trail.map((crumb, index) =>
                    crumb.to ? (
                        <li key={`${crumb.label}-${crumb.to}`}>
                            {index > 0 && (
                                <span className="bd-running-head__slash" aria-hidden="true">
                                    /
                                </span>
                            )}
                            <Link
                                to={crumb.to}
                                className="bd-running-head__link"
                                {...(crumb.onClick ? { onClick: crumb.onClick } : {})}
                            >
                                {crumb.label}
                            </Link>
                        </li>
                    ) : (
                        <li key={`${crumb.label}-current`} aria-current="page" className="bd-visually-hidden">
                            {crumb.label}
                        </li>
                    ),
                )}
            </ol>
        </nav>
    );
}
