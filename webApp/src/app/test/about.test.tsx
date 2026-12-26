// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { aboutStrings as text } from "../components/about/aboutStrings";
import { changeCount, parseChangelog, platformsOfRelease } from "../components/about/changelog";
import { latestRelease, releases } from "../components/about/releases";
import { isDone } from "../components/about/roadmap";
import { strings } from "../strings";
import { fakeApp } from "../testing/fakes";
import { renderApp } from "../testing/render";

const CHANGELOG = `# Changelog

## Unreleased

- Not shipped yet.

## 0.2.0 — 2026-12-12

**A faster app.** It loads in half the time.

### Highlights

- **Quicker Home.** Home opens at once.

### Android, iOS, and Web

- Home opens at once,
  even on a slow connection.

### Website and documentation

- The guides are new.

## 0.1.0 — 2026-12-01

The first release.

### Web

- The web app.
`;

describe("The changelog's parser", () => {
    const [newer, older] = parseChangelog(CHANGELOG);

    it("reads the dated releases newest first, numbered from the oldest, and leaves out unreleased notes", () => {
        expect(parseChangelog(CHANGELOG).map((release) => [release.version, release.number])).toEqual([
            ["0.2.0", 2],
            ["0.1.0", 1],
        ]);
    });

    it("splits a big release's bold title from its lead, and keeps a plain lead without a title", () => {
        expect(newer?.title).toBe("A faster app");
        expect(newer?.lead).toBe("It loads in half the time.");
        expect(older?.title).toBeNull();
        expect(older?.lead).toBe("The first release.");
    });

    it("takes the highlights out of the sections, so the changes count each change once", () => {
        expect(newer?.highlights).toEqual([{ title: "Quicker Home", body: "Home opens at once." }]);
        expect(newer?.sections.map((section) => section.heading)).toEqual([
            "Android, iOS, and Web",
            "Website and documentation",
        ]);
        expect(newer && changeCount(newer)).toBe(2);
    });

    it("joins an indented line to the change it continues", () => {
        expect(newer?.sections[0]?.changes).toEqual(["Home opens at once, even on a slow connection."]);
    });

    it("lists a release's platforms in the order its headings name them, and none for the documentation", () => {
        expect(newer?.sections.map((section) => section.platforms)).toEqual([["Android", "iOS", "Web"], []]);
        expect(newer && platformsOfRelease(newer)).toEqual(["Android", "iOS", "Web"]);
        expect(older && platformsOfRelease(older)).toEqual(["Web"]);
    });

    it("reads every release of the real CHANGELOG.md", () => {
        expect(releases.length).toBeGreaterThan(80);
        expect(releases.map((release) => release.number)).toEqual(releases.map((_, index) => releases.length - index));
    });
});

describe("A roadmap item", () => {
    it("is done when it is marked done, or once the release that ships it is in the changelog", () => {
        const released = new Set(["0.38.0"]);
        expect(isDone({ text: "Sign-in", shippedIn: "0.38.0" }, released)).toBe(true);
        expect(isDone({ text: "Wishlist", shippedIn: "0.40.0" }, released)).toBe(false);
        expect(isDone({ text: "Giveaways", done: true }, released)).toBe(true);
        expect(isDone({ text: "Profiles" }, released)).toBe(false);
    });
});

describe("The About, Changelog, and Roadmap pages", () => {
    it("link to one another with tabs that mark the open page", async () => {
        await renderApp("/roadmap");
        const tabs = screen.getByRole("navigation", { name: text.tabsLabel });
        expect(within(tabs).getByRole("link", { name: text.tabAbout }).getAttribute("href")).toBe("/about");
        expect(within(tabs).getByRole("link", { name: text.tabChangelog }).getAttribute("href")).toBe("/changelog");
        expect(within(tabs).getByRole("link", { name: text.tabRoadmap }).getAttribute("aria-current")).toBe("page");
    });

    it("show About's hero and open an FAQ answer from its question", async () => {
        await renderApp("/about");
        expect(screen.getByRole("heading", { level: 1, name: text.heroTitleLines.join(" ") })).toBeTruthy();
        const faq = screen.getByRole("region", { name: text.faqTitle });
        const [question] = within(faq).getAllByRole("button");
        if (!question) throw new Error("The FAQ has no question");
        const opened = question.getAttribute("aria-expanded") === "true";
        await userEvent.click(question);
        expect(question.getAttribute("aria-expanded")).toBe(String(!opened));
    });

    it("show the latest release on Changelog", async () => {
        await renderApp("/changelog");
        expect(screen.getByText(latestRelease.version, { selector: ".bd-release-hero__version" })).toBeTruthy();
    });

    it("marks this build's release as seen when it opens, for any release, so the New tag goes", async () => {
        const fake = fakeApp();
        expect(fake.changelogSeen.get()).toBeNull();
        await renderApp(`/changelog/${releases[1]?.version}`, fake);
        expect(fake.changelogSeen.get()).toBe(fake.app.build.version);
    });

    it("show an older release at its own address, with a way to the newer one", async () => {
        const older = releases[1];
        if (!older) throw new Error("The changelog has one release");
        await renderApp(`/changelog/${older.version}`);
        expect(screen.getByText(older.version, { selector: ".bd-release-hero__version" })).toBeTruthy();
        const steps = screen.getByRole("navigation", { name: text.releases });
        const newer = within(steps).getByRole("link", { name: new RegExp(text.newer) });
        expect(newer.getAttribute("href")).toBe(`/changelog/${releases[0]?.version}`);
    });

    it("say when a release changed nothing on the chosen platform, and show every platform again", async () => {
        const release = releases.find((candidate) => {
            const platforms = platformsOfRelease(candidate);
            return platforms.length > 0 && !platforms.includes("iOS");
        });
        if (!release) throw new Error("Every release changed something on iOS");
        await renderApp(`/changelog/${release.version}`);
        const [choice] = screen.getAllByRole("group", { name: text.platform });
        if (!choice) throw new Error("No platform choice");
        await userEvent.click(within(choice).getByRole("radio", { name: "iOS" }));
        expect(screen.getByText(text.nothingChangedOn("iOS", release.version))).toBeTruthy();
        await userEvent.click(screen.getByRole("button", { name: text.showAllPlatforms }));
        expect(screen.queryByText(text.nothingChangedOn("iOS", release.version))).toBeNull();
    });
});

describe("The footer", () => {
    it("links to About, Changelog, Roadmap, and the FAQ inside the app", async () => {
        await renderApp("/");
        const footer = screen.getByRole("contentinfo");
        const links = within(footer);
        expect(links.getByRole("link", { name: strings.about }).getAttribute("href")).toBe("/about");
        expect(links.getByRole("link", { name: strings.changelog }).getAttribute("href")).toBe("/changelog");
        expect(links.getByRole("link", { name: strings.roadmap }).getAttribute("href")).toBe("/roadmap");
        expect(links.getByRole("link", { name: strings.faq }).getAttribute("href")).toBe("/about#faq");
        expect(links.getByRole("link", { name: strings.faq }).getAttribute("target")).toBeNull();
    });
});

describe("The modal's style", () => {
    // Pages other than Library open a modal, such as Changelog's sheet of releases, so its rules load with the modal.
    it("loads with the modal itself, not with one page's styles", () => {
        const read = (path: string) => readFileSync(resolve(import.meta.dirname, path), "utf8");
        expect(read("../components/ui/Modal.tsx")).toContain('import "./modal.css";');
        expect(read("../components/ui/modal.css")).toMatch(/\n\.bd-modal \{[^}]*position: fixed;/);
        expect(read("../components/library/library.css")).not.toMatch(/\n\.bd-modal \{/);
    });

    it("gives the sheet of releases a surface of its own and lets its list scroll", () => {
        const about = readFileSync(resolve(import.meta.dirname, "../components/about/about.css"), "utf8");
        expect(about).toMatch(/\.bd-modal__panel--sheet\.bd-release-sheet \{[^}]*background: var\(--bd-surface\);/);
        expect(about).toMatch(/\.bd-release-sheet \.bd-switcher__list \{[^}]*overflow-y: auto;/);
        expect(about).toMatch(/\.bd-release-sheet \.bd-switcher__list > \* \{[^}]*flex-shrink: 0;/);
    });
});
