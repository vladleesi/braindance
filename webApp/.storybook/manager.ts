// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { addons } from "storybook/manager-api";
import { create } from "storybook/theming/create";

// Storybook's own interface in the app's dark neutrals, so the stories, not the tool, carry the colour.
addons.setConfig({
    theme: create({
        base: "dark",
        brandTitle: "Braindance design system",
        fontBase: 'Poppins, "Poppins Fallback", ui-sans-serif, system-ui, sans-serif',
        appBg: "#070a10",
        appContentBg: "#0a0d14",
        appPreviewBg: "#0a0d14",
        appBorderColor: "#1b202b",
        barBg: "#070a10",
        textColor: "#f4f6fa",
        textMutedColor: "#a9b1c2",
        colorSecondary: "#ff2e88",
    }),
});
