// SPDX-License-Identifier: MPL-2.0

import preview from "#storybook/preview";
import { HeaderLogo, Mark } from "../shell/Logo";
import { AlphaLabel } from "./AlphaLabel";

const meta = preview.meta({
    title: "Brand/Alpha label",
    component: AlphaLabel,
});

/** The badge alone: outlined in the line colour, no fill, as the design draws badges. */
export const Label = meta.story({});

/** Beside the wordmark, as the computer's header shows it. */
export const BesideWordmark = meta.story({
    render: () => (
        <span className="bd-header__brand">
            <HeaderLogo />
            <AlphaLabel />
        </span>
    ),
});

/** Beside the mark, as the phone's header shows it. */
export const BesideMark = meta.story({
    render: () => (
        <span className="bd-mobile-header__brand">
            <Mark />
            <AlphaLabel />
        </span>
    ),
});
