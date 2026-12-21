// SPDX-License-Identifier: MPL-2.0

import preview from "#storybook/preview";
import { HeaderLogo } from "../shell/Logo";
import { AlphaLabel } from "./AlphaLabel";

const meta = preview.meta({
    title: "Brand/Alpha label",
    component: AlphaLabel,
    args: { href: "https://braindancegg.com/#roadmap" },
});

/** The tag alone: outlined and slanted in the secondary colour. It steps up to the text colour on hover. */
export const Label = meta.story({});

/** By the wordmark, as the desktop header shows it. Phones leave it out. */
export const ByTheWordmark = meta.story({
    render: (args) => (
        <div className="bd-header__inner" style={{ height: 72 }}>
            <span className="bd-header__logo">
                <HeaderLogo />
            </span>
            <AlphaLabel {...args} />
        </div>
    ),
});
