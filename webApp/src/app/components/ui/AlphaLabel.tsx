// SPDX-License-Identifier: MPL-2.0

import { strings } from "../../strings";
import { ExternalLink } from "./TextLink";

/**
 * The tag by the desktop header's logo that says the app is in alpha, as the WebHeader and WebDevStatus boards draw
 * it: one outlined, slanted word in the secondary colour that opens the roadmap. Phones have no room for it, so their
 * header leaves it out. It goes away at version 1.0.
 */
export function AlphaLabel({ href }: { href: string }) {
    return (
        <ExternalLink href={href} arrow={false} className="bd-header__alpha" title={strings.alphaTitle}>
            <span className="bd-slant bd-slant--outline" aria-hidden="true">
                <span className="bd-slant__text">{strings.alpha}</span>
            </span>
            <span className="bd-visually-hidden">{strings.alphaLabel}</span>
        </ExternalLink>
    );
}
