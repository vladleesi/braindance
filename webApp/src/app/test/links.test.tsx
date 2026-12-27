// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, screen, within } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { linksStrings as text } from "../components/about/aboutStrings";
import { strings } from "../strings";
import { fakeApp } from "../testing/fakes";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

const rows = () => [...document.querySelectorAll<HTMLAnchorElement>(".bd-links__list > li > a")];

describe("The Links page", () => {
    it("lists the eight places in order, each a link to the address Kotlin gives", async () => {
        const fake = fakeApp();
        await renderApp("/links", fake);
        const { links } = fake.app;
        expect(rows().map((row) => row.querySelector(".bd-links__name")?.textContent)).toEqual([
            "YouTube",
            "Discord",
            "Reddit",
            "X",
            "Bluesky",
            "Threads",
            "GitHub",
            "Email",
        ]);
        expect(rows().map((row) => row.getAttribute("href"))).toEqual([
            links.youtube,
            links.discord,
            links.reddit,
            links.x,
            links.bluesky,
            links.threads,
            links.repository,
            links.supportMail,
        ]);
        expect(rows().map((row) => row.querySelector(".bd-links__line")?.textContent)).toEqual([
            text.youtube.line,
            text.discord.line,
            text.reddit.line,
            text.x.line,
            text.bluesky.line,
            text.threads.line,
            text.github.line,
            links.supportEmail,
        ]);
    });

    it("opens each service in a new tab that cannot reach this one, and the email address in place", async () => {
        await renderApp("/links");
        for (const row of rows().slice(0, 7)) {
            expect(row.getAttribute("target"), row.href).toBe("_blank");
            expect(row.getAttribute("rel"), row.href).toBe("noopener noreferrer");
            expect(row.textContent, row.href).toContain(strings.opensInNewTab);
        }
        const email = rows()[7] as HTMLAnchorElement;
        expect(email.getAttribute("target")).toBeNull();
        expect(email.getAttribute("rel")).toBeNull();
        expect(email.textContent).not.toContain(strings.opensInNewTab);
    });

    it("names each row by its name, its tag and its line, and says that a service opens in a new tab", async () => {
        await renderApp("/links");
        // The words are kept apart by spaces, and the browser puts one before the hidden ones as well.
        const named = (words: string) =>
            new RegExp(`^${words.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")} ?\\(${strings.opensInNewTab}\\)$`);
        expect(
            screen.getByRole("link", { name: named(`YouTube ${text.mainChannel} ${text.youtube.line}`) }),
        ).toBeTruthy();
        expect(
            screen.getByRole("link", { name: named(`Discord ${text.alphaOpen} ${text.discord.line}`) }),
        ).toBeTruthy();
        expect(screen.getByRole("link", { name: named(`Reddit ${text.reddit.line}`) })).toBeTruthy();
        expect(
            screen.getByRole("link", { name: `Email ${rows()[7]?.querySelector(".bd-links__line")?.textContent}` }),
        ).toBeTruthy();
    });

    it("gives YouTube the yellow tag and Discord the outline tag, and no other row a tag", async () => {
        await renderApp("/links");
        const tagged = rows().map((row) => row.querySelector(".bd-tag")?.className ?? null);
        expect(tagged[0]).toContain("bd-tag--yellow");
        expect(tagged[1]).toContain("bd-tag--outline");
        expect(tagged.slice(2)).toEqual([null, null, null, null, null, null]);
    });

    it("opens with the kicker and the one h1, the lead under it, and names its tab", async () => {
        await renderApp("/links");
        expect(document.querySelector(".bd-running-head__strap")?.textContent).toBe(text.kicker);
        expect(screen.getAllByRole("heading", { level: 1 })).toHaveLength(1);
        expect(screen.getByRole("heading", { level: 1 }).textContent).toBe(text.title);
        expect(document.querySelector(".bd-links__lead")?.textContent).toBe(text.lead);
        expect(document.title).toBe(`${text.title}${strings.titleSuffix}`);
    });

    it("is a list of eight links, each a tab stop", async () => {
        await renderApp("/links");
        expect(document.querySelector("ul.bd-links__list")?.children).toHaveLength(8);
        for (const row of rows()) expect(row.tabIndex).toBe(0);
    });
});

describe("The Links page's Open Braindance button", () => {
    const open = () => screen.queryByRole("link", { name: text.openBraindance });

    it("is a link to Home on a phone, before the rows, and is not drawn from 600 px", async () => {
        media.desktop = false;
        await renderApp("/links");
        const button = open() as HTMLAnchorElement;
        expect(button.getAttribute("href")).toBe("/");
        expect(button.className).toContain("bd-button--primary");
        expect(button.target).toBe("");
        const list = document.querySelector(".bd-links__list") as HTMLElement;
        expect(button.compareDocumentPosition(list) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    });

    it("is the phone page's way into the app, which has no bottom bar here as Home does", async () => {
        media.desktop = false;
        const home = await renderApp("/");
        expect(document.querySelector(".bd-bottom-nav")).not.toBeNull();
        home.unmount();
        await renderApp("/links");
        expect(document.querySelector(".bd-bottom-nav")).toBeNull();
    });

    it("is not drawn at all on a wide window", async () => {
        media.desktop = true;
        await renderApp("/links");
        expect(open()).toBeNull();
        expect(within(document.querySelector("main") as HTMLElement).queryByText(text.openBraindance)).toBeNull();
    });

    it("comes and goes when the window crosses 600 px, and leaves the heading and the rows where they are", async () => {
        media.desktop = true;
        await renderApp("/links");
        const heading = screen.getByRole("heading", { level: 1 });
        const firstRow = rows()[0];
        expect(open()).toBeNull();
        act(() => media.set({ desktop: false }));
        expect(open()).not.toBeNull();
        expect(screen.getByRole("heading", { level: 1 })).toBe(heading);
        expect(rows()[0]).toBe(firstRow);
        act(() => media.set({ desktop: true }));
        expect(open()).toBeNull();
        expect(screen.getByRole("heading", { level: 1 })).toBe(heading);
    });
});
