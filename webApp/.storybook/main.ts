// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Storybook for the web app's design system: tokens, patterns, and components, rendered with the app's own CSS. It is
// a development tool. Nothing here is imported by the app, so the web app's build and bundle stay as they are. Gradle
// runs it (webStorybook, webStorybookBuild in webApp/build.gradle.kts) with the Kotlin library, which the components
// that read the app's Kotlin enums import.
import { resolve } from "node:path";
import { defineMain } from "@storybook/react-vite/node";

const root = resolve(import.meta.dirname, "..");
const library = resolve(root, process.env.BRAINDANCE_LIBRARY ?? "build/dist/js/productionLibrary");

export default defineMain({
    framework: {
        name: "@storybook/react-vite",
        // The app's vite.config.ts carries the production build, its content security policy, and the development
        // server's routing, none of which apply here. Storybook gets only what the components need, in viteFinal.
        options: { builder: { viteConfigPath: null } },
    },
    stories: ["../src/app/**/*.stories.tsx"],
    addons: ["@storybook/addon-docs", "@storybook/addon-a11y"],
    core: { disableTelemetry: true, disableWhatsNewNotifications: true },
    // Prop tables need TypeScript's compiler API, which TypeScript 7 does not have. Turning docgen off on purpose
    // keeps startup fast and silent, and each story's args still drive the controls. The toolbar's theme replaces the
    // backgrounds feature, and a project's Storybook needs no onboarding checklist.
    features: {
        docgenServer: false,
        backgrounds: false,
        sidebarOnboardingChecklist: false,
        menuOnboardingChecklist: false,
    },
    typescript: { reactDocgen: false },
    async viteFinal(config) {
        const { mergeConfig } = await import("vite");
        return mergeConfig(config, {
            // As in the app, no .env file is read, so no local setting can reach a story.
            envDir: false,
            resolve: {
                alias: [
                    { find: /^braindance$/, replacement: resolve(library, "braindance.mjs") },
                    // Ktor imports `ws` only when it runs in Node, never in a browser, so no copy of it ships.
                    { find: /^ws$/, replacement: resolve(root, "src/app/bridge/noWebSocketModule.ts") },
                ],
            },
            // The logo and BD come from the brand kit in docs/branding.
            server: {
                fs: {
                    allow: [
                        root,
                        resolve(root, "../docs/branding/logo/svg"),
                        resolve(root, "../docs/branding/mascot/svg"),
                    ],
                },
            },
        });
    },
});
