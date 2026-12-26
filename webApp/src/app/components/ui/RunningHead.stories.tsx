// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import preview from "#storybook/preview";
import { RunningHead } from "./RunningHead";

const meta = preview.meta({
    title: "UI/Running head",
    component: RunningHead,
});

/** A main page's short kicker, which never repeats its title, and the rule that fills the row. */
export const Kicker = meta.story({
    args: { kicker: "Browse the catalogue" },
});

/** A deeper page names the page above and links back to it. The page itself stays as hidden text. */
export const WayBack = meta.story({
    args: { trail: [{ label: "Home", to: "/" }, { label: "Popular right now" }] },
});

/** Two levels are separated by a slash. */
export const TwoLevels = meta.story({
    args: {
        trail: [
            { label: "Library", to: "/library" },
            { label: "Co-op nights", to: "/library/lists/1" },
            { label: "Games" },
        ],
    },
});
