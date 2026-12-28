// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { act, fireEvent, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { aboutStrings as text } from "../components/about/aboutStrings";
import { changeCount, parseChangelog, platformsOfRelease } from "../components/about/changelog";
import { latestRelease, releases } from "../components/about/releases";
import { isDone } from "../components/about/roadmap";
import { strings } from "../strings";
import { cssAt } from "../testing/cssAt";
import { fakeApp, latestVideoView } from "../testing/fakes";
import { intersection } from "../testing/intersection";
import { media } from "../testing/media";
import { nextPopState, renderApp } from "../testing/render";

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

    it("open a release from the phone's sheet, and Back closes the sheet or returns to the release before", async () => {
        media.desktop = false;
        const [latest, older] = releases;
        if (!latest || !older) throw new Error("The changelog has one release");
        await renderApp(`/changelog/${latest.version}`);
        const back = async () => {
            const popped = nextPopState();
            act(() => window.history.back());
            await act(() => popped);
        };
        const openSheet = async () => {
            await userEvent.click(
                screen.getByRole("button", { name: new RegExp(`^${text.release} ?${latest.version}`) }),
            );
            return screen.getByRole("dialog", { name: text.releases });
        };
        await openSheet();
        await back();
        expect(screen.queryByRole("dialog")).toBeNull();
        expect(window.location.pathname).toBe(`/changelog/${latest.version}`);

        const link = within(await openSheet()).getByRole("link", {
            name: new RegExp(older.version.replaceAll(".", "\\.")),
        });
        await userEvent.click(link);
        await waitFor(() => expect(window.location.pathname).toBe(`/changelog/${older.version}`));
        expect(screen.queryByRole("dialog")).toBeNull();
        await back();
        expect(window.location.pathname).toBe(`/changelog/${latest.version}`);
        expect(screen.queryByRole("dialog")).toBeNull();
    });

    it("order their headings without a gap, with the list of releases before the notes and in the phone's sheet", async () => {
        const levels = () => [...document.querySelectorAll("h1, h2, h3, h4")].map((title) => Number(title.tagName[1]));
        const expectNoGap = () => {
            const found = levels();
            expect(found[0]).toBe(1);
            found.forEach((level, at) => {
                expect(level, `after h${found[at - 1] ?? 0}`).toBeLessThanOrEqual((found[at - 1] ?? 0) + 1);
            });
        };
        const { unmount } = await renderApp("/changelog");
        expect(document.querySelector(".bd-switcher__month-title")).toBeTruthy();
        expectNoGap();
        unmount();

        media.desktop = false;
        await renderApp("/changelog");
        await userEvent.click(document.querySelector(".bd-release-picker") as HTMLElement);
        const sheet = screen.getByRole("dialog", { name: text.releases });
        expect(
            within(sheet)
                .getAllByRole("heading")
                .map((title) => title.tagName)
                .slice(0, 2),
        ).toEqual(["H2", "H3"]);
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

describe("The newest video beside the YouTube channel", () => {
    const channelCard = () => {
        const card = document.querySelector(".bd-youtube");
        if (!card) throw new Error("About has no channel card");
        return card as HTMLElement;
    };
    const latest = () => channelCard().querySelector(".bd-youtube__latest");

    async function openAbout() {
        const fake = fakeApp();
        await renderApp("/about", fake);
        const about = fake.abouts[0];
        if (!about) throw new Error("About did not open its holder");
        return { fake, about };
    }

    it("keeps today's card while the video is not known, and asks for it once", async () => {
        const { fake } = await openAbout();
        expect(within(channelCard()).getByRole("link", { name: new RegExp(text.watchOnYoutube) })).toBeTruthy();
        expect(within(channelCard()).getByText(text.handle)).toBeTruthy();
        expect(latest()).toBeNull();
        expect(channelCard().textContent).not.toMatch(/error|unavailable|try again/i);
        expect(fake.app.openAbout).toHaveBeenCalledTimes(1);
    });

    it("draws the whole page at once and sends no request for the video until the card comes near the window", async () => {
        const { about } = await openAbout();
        expect(screen.getByRole("heading", { level: 1, name: text.heroTitleLines.join(" ") })).toBeTruthy();
        expect(screen.getByRole("region", { name: text.faqTitle })).toBeTruthy();
        expect(within(channelCard()).getByRole("heading", { name: text.youtubeTitle })).toBeTruthy();
        expect(about.loadLatestVideo).not.toHaveBeenCalled();
        // Nothing stands in for the video: no spinner, no placeholder, no room kept for it.
        expect(within(channelCard()).queryByRole("status")).toBeNull();
        expect(within(channelCard()).queryByRole("progressbar")).toBeNull();
        expect(latest()).toBeNull();
        // The card is watched with a margin of a window's height above and below the window.
        const watcher = intersection.observers.find((observer) => observer.watched.has(channelCard()));
        expect(watcher?.options.rootMargin).toBe("100% 0px");
    });

    it("asks for the video once when the card comes near, never when it moves away, and stops watching", async () => {
        const { about } = await openAbout();
        act(() => intersection.show(false));
        expect(about.loadLatestVideo).not.toHaveBeenCalled();
        act(() => intersection.show());
        expect(about.loadLatestVideo).toHaveBeenCalledTimes(1);
        act(() => intersection.show());
        act(() => intersection.show(false));
        expect(about.loadLatestVideo).toHaveBeenCalledTimes(1);
        expect(intersection.observers.every((observer) => observer.watched.size === 0)).toBe(true);
    });

    it("keeps the page drawn while the answer is pending", async () => {
        const { about } = await openAbout();
        act(() => intersection.show());
        expect(about.loadLatestVideo).toHaveBeenCalledTimes(1);
        expect(latest()).toBeNull();
        expect(within(channelCard()).getByRole("link", { name: new RegExp(text.watchOnYoutube) })).toBeTruthy();
        expect(screen.getByRole("region", { name: text.faqTitle })).toBeTruthy();
    });

    it("stops watching the card when the page goes, so a card that was never near asks for nothing", async () => {
        const fake = fakeApp();
        const view = await renderApp("/about", fake);
        view.unmount();
        expect(intersection.observers.length).toBeGreaterThan(0);
        expect(intersection.observers.every((observer) => observer.disconnected)).toBe(true);
        intersection.show();
        expect(fake.abouts[0]?.loadLatestVideo).not.toHaveBeenCalled();
    });

    it("adds the picture and one line under it when the video arrives, without opening the holder again", async () => {
        const { fake, about } = await openAbout();
        act(() => about.latestVideo.set(latestVideoView("Release roundup")));
        const link = within(channelCard()).getByRole("link", {
            // The hidden words after the picture's text are joined with or without a space, by how the engine reads names.
            name: new RegExp(`^${text.latestVideo}: Release roundup ?\\(${strings.opensInNewTab}\\)$`),
        });
        expect(link.getAttribute("href")).toBe("https://www.youtube.com/watch?v=vid1");
        expect(link.getAttribute("target")).toBe("_blank");
        expect(link.getAttribute("rel")).toBe("noopener noreferrer");
        expect(link.getAttribute("data-link-kind")).toBe("youtube");
        const picture = within(link).getByRole("img");
        expect(picture.getAttribute("width")).toBe("400");
        expect(picture.getAttribute("height")).toBe("225");
        expect(picture.getAttribute("loading")).toBe("lazy");
        const caption = latest()?.querySelector(".bd-youtube__caption");
        expect(caption?.getAttribute("aria-hidden")).toBe("true");
        expect(caption?.textContent).toBe(`${text.latestVideo} · Release roundup`);
        expect(caption?.querySelector("b")?.textContent).toBe(text.latestVideo);
        expect(fake.app.openAbout).toHaveBeenCalledTimes(1);
        expect(within(channelCard()).getByRole("link", { name: new RegExp(text.watchOnYoutube) })).toBeTruthy();
    });

    it("shows the title as plain text, not as markup", async () => {
        const { about } = await openAbout();
        act(() => about.latestVideo.set(latestVideoView("<b>Big</b> & <i>loud</i>")));
        expect(latest()?.querySelector(".bd-youtube__caption")?.textContent).toBe(
            `${text.latestVideo} · <b>Big</b> & <i>loud</i>`,
        );
        expect(latest()?.querySelectorAll("i")).toHaveLength(0);
    });

    it("falls back from a missing HD still to the one every video has, and keeps the link when no still loads", async () => {
        const { about } = await openAbout();
        act(() => about.latestVideo.set(latestVideoView("Release roundup")));
        const link = () => within(channelCard()).getByRole("link", { name: /Release roundup/ });
        const picture = () => within(link()).getByRole("img");
        expect(picture().getAttribute("src")).toBe("https://images.test/poster-1.jpg");
        fireEvent.error(picture());
        expect(picture().getAttribute("src")).toBe("https://images.test/preview-1.jpg");
        fireEvent.error(picture());
        fireEvent.error(picture());
        expect(picture().tagName.toLowerCase()).toBe("svg");
        expect(link().getAttribute("href")).toBe("https://www.youtube.com/watch?v=vid1");
        expect(link().getAttribute("data-link-kind")).toBe("youtube");
    });

    it("lays out as the design does: a wrapping row of 32 px padding, and a 400 px column of 16:9 under 600 px", () => {
        const card = cssAt("components/about/about.css");
        expect(card(1440, ".bd-youtube", "flex-flow")).toBe("row wrap");
        expect(card(1440, ".bd-youtube", "align-items")).toBe("center");
        expect(card(1440, ".bd-youtube", "padding")).toBe("32px");
        expect(card(1440, ".bd-youtube", "gap")).toBe("32px 56px");
        expect(card(1440, ".bd-youtube__main", "flex")).toBe("1 1 360px");
        expect(card(1440, ".bd-youtube__latest", "flex")).toBe("0 1 400px");
        expect(card(1440, ".bd-youtube__latest", "gap")).toBe("10px");
        expect(card(1440, ".bd-youtube__still", "aspect-ratio")).toBe("16 / 9");
        expect(card(1440, ".bd-youtube__still", "overflow")).toBe("hidden");
        expect(card(1440, ".bd-youtube__still", "border-radius")).toBeUndefined();
        expect(card(1440, ".bd-youtube__caption", "font-size")).toBe("0.8125rem");
        expect(card(390, ".bd-youtube", "padding")).toBe("20px");
        expect(card(390, ".bd-youtube", "gap")).toBe("20px");
    });
});
