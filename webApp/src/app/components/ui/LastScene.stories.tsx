// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import preview from "#storybook/preview";
import { StoryApp } from "../../design/storyApp";
import { LastScene } from "./LastScene";

const meta = preview.meta({
    title: "UI/Last scene",
    component: LastScene,
    decorators: [
        (Story) => (
            <StoryApp>
                <Story />
            </StoryApp>
        ),
    ],
});

/** The block that closes Home and About: the word PLAY behind a card with two lines, one button and BD. */
export const Default = meta.story({});
