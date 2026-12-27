// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { Link } from "../../router/Link";
import { strings } from "../../strings";
import { Tag } from "./Tag";

/**
 * The tag by the desktop header's logo that says the app is in alpha, as the WebHeader and WebDevStatus boards draw
 * it: one outlined, slanted word in the secondary colour that opens the roadmap. Under 900 px the header has no room
 * for it and hides it, and the phone header leaves it out. It goes away at version 1.0.
 */
export function AlphaLabel({ to }: { to: string }) {
    return (
        <Link to={to} className="bd-header__alpha" title={strings.alphaTitle}>
            <Tag size="sm" decorative>
                {strings.alpha}
            </Tag>
            <span className="bd-visually-hidden">{strings.alphaLabel}</span>
        </Link>
    );
}
