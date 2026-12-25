// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import preview from "#storybook/preview";
import { HeadingCount } from "./HeadingCount";
import "./eventSection.css";

const meta = preview.meta({
    title: "Section count",
    component: HeadingCount,
    render: (args) => (
        <div className="bd-count-header">
            <h2 className="bd-section-header__title">Live and upcoming</h2>
            <HeadingCount {...args} />
        </div>
    ),
});

/** The number after a section's heading, in muted numerals. Its word is hidden text for screen readers. */
export const Events = meta.story({
    args: { count: 5, word: "events" },
});

/** One takes the singular. */
export const One = meta.story({
    args: { count: 1, word: "event" },
});
