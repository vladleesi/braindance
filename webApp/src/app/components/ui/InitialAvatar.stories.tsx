// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import preview from "#storybook/preview";
import { InitialAvatar } from "./InitialAvatar";

const meta = preview.meta({
    title: "UI/Initial avatar",
    component: InitialAvatar,
    args: { name: "Pixel Moth" },
    decorators: [
        (Story) => (
            <div style={{ display: "flex", gap: 16, alignItems: "center" }}>
                <Story />
            </div>
        ),
    ],
});

/** The first letter of the name in a round on the control colour. A place gives it its own size through a class. */
export const Initial = meta.story({
    render: (args) => (
        <>
            <InitialAvatar {...args} className="bd-user__avatar" />
            <InitialAvatar {...args} className="bd-settings__avatar" />
            <InitialAvatar {...args} className="bd-menu__avatar" />
        </>
    ),
});

/** A name with no letter or digit in it, or none yet, shows the user icon in the muted colour. */
export const NoLetter = meta.story({
    args: { name: null },
    render: (args) => (
        <>
            <InitialAvatar {...args} className="bd-user__avatar" iconSize={40} />
            <InitialAvatar {...args} className="bd-menu__avatar" iconSize={20} />
        </>
    ),
});
