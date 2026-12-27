// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { BraindanceWeb } from "braindance";
import preview from "#storybook/preview";
import { AppProvider } from "../../bridge/AppContext";
import { DevelopmentNote } from "./DevelopmentNote";

/** The routes and the Discord address the note opens. The theme stays with the story's own app. */
const noteApp = {
    routes: { roadmap: () => "/roadmap", changelog: () => "/changelog" },
    links: { discord: "https://discord.gg/braindance" },
} as unknown as BraindanceWeb;

const meta = preview.meta({
    title: "Home/Development note",
    component: DevelopmentNote,
    args: { phone: false, onHide: () => {} },
    decorators: [(Story) => <AppProvider app={noteApp}>{Story()}</AppProvider>],
    parameters: { layout: "padded" },
});

/** One row from 760px: BD, what is being built, a line, and the Android alpha. Switch the viewport to narrow it. */
export const Wide = meta.story({});

/** A phone: BD on top, the shorter words, and the Discord button across the note. */
export const Phone = meta.story({ args: { phone: true } });
