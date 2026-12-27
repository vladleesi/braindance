// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import preview from "#storybook/preview";
import { strings } from "../../strings";
import { HeaderLogo, Mark, Wordmark } from "./Logo";
import { TrailMarker } from "./TrailMarker";

const meta = preview.meta({
    title: "Brand/Logo",
    component: Wordmark,
});

/** White with its trail in the dark theme, in ink without it in the light theme. Switch the theme in the toolbar. */
export const WordmarkLogo = meta.story({
    name: "Wordmark",
    render: () => <Wordmark alt={strings.appName} />,
});

/** The header's logo: the mark on phones and the wordmark on wider screens. */
export const Header = meta.story({
    render: () => <HeaderLogo />,
});

export const MarkOnly = meta.story({
    name: "Mark",
    render: () => <Mark alt={strings.appName} />,
});

/** The current tab's three-stripe mark, under the active navigation item. */
export const NavMarker = meta.story({
    render: () => (
        <span className="bd-nav__link is-current">
            <span className="bd-nav__label">Home</span>
            <TrailMarker className="bd-nav__marker" />
        </span>
    ),
});
