// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import preview from "#storybook/preview";
import { StoryApp } from "../../design/storyApp";
import { SettingsRoot } from "./SettingsRoot";
import { settingsApp } from "./settingsStoryApp";
import "./settings.css";

const menu = preview.meta({
    title: "Settings/Menu on a phone",
    decorators: [
        (Story) => (
            <div style={{ maxWidth: 390 }}>
                <Story />
            </div>
        ),
    ],
});

/** Signed in: the account card with the way to the profile, the parts, the theme, About, the community, Sign out. */
export const SignedInMenu = menu.story({
    render: () => (
        <StoryApp extra={settingsApp(true)}>
            <div className="bd-page bd-settings bd-settings--phone">
                <SettingsRoot />
            </div>
        </StoryApp>
    ),
});

/** Signed out: the invitation to sign in, the theme, and the pages about Braindance. */
export const GuestMenu = menu.story({
    render: () => (
        <StoryApp extra={settingsApp(false)}>
            <div className="bd-page bd-settings bd-settings--phone">
                <SettingsRoot />
            </div>
        </StoryApp>
    ),
});
