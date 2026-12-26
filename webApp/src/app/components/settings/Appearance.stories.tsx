// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import preview from "#storybook/preview";
import { StoryApp } from "../../design/storyApp";
import { ThemeCards } from "./AppearanceSection";
import { SettingsLayout } from "./SettingsLayout";
import { settingsApp } from "./settingsStoryApp";
import { settingsStrings } from "./settingsStrings";
import "./settings.css";

const appearance = preview.meta({
    title: "Settings/Appearance",
    decorators: [
        (Story) => (
            <StoryApp extra={settingsApp(true)}>
                <Story />
            </StoryApp>
        ),
    ],
});

/** The three theme previews, which are radios: the chosen one has a mark, and the choice applies at once. */
export const ThemeChoices = appearance.story({
    render: () => (
        <SettingsLayout
            part="Appearance"
            signedIn
            title={settingsStrings.appearance}
            intro={settingsStrings.appearanceIntro}
            close
        >
            <ThemeCards label={settingsStrings.appearance} />
        </SettingsLayout>
    ),
});

/** Signed out, Appearance is the only part, and the invitation to sign in leads the page. */
export const AppearanceForAGuest = appearance.story({
    render: () => (
        <StoryApp extra={settingsApp(false)}>
            <SettingsLayout
                part="Appearance"
                signedIn={false}
                title={settingsStrings.appearance}
                intro={settingsStrings.appearanceIntro}
                close
            >
                <ThemeCards label={settingsStrings.appearance} />
            </SettingsLayout>
        </StoryApp>
    ),
});
