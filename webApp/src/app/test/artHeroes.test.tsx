// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { EventCard } from "braindance";
import { DetailPhase, EventPhase, EventStatusKey, GiveawayEndingKind } from "braindance";
import { describe, expect, it, vi } from "vitest";
import { cardStrings } from "../components/browse/formatting";
import { HeroSkeleton } from "../components/detail/DetailParts";
import { eventStrings, giveawayStrings } from "../components/detail/detailStrings";
import { strings } from "../strings";
import { eventCard, eventView, type FakeApp, fakeApp, game, giveawayPage, giveawayView, image } from "../testing/fakes";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

type Opener = "openGiveaway" | "openEvent";

/** Makes the next holder that [opener] opens start in [view], as one Kotlin had already loaded would. */
function startWith(fake: FakeApp, opener: Opener, view: unknown) {
    const app = fake.app as unknown as Record<Opener, (id: number) => { state: { set(value: unknown): void } }>;
    const original = app[opener];
    app[opener] = vi.fn((id: number) => {
        const holder = original(id);
        holder.state.set(view);
        return holder;
    });
}

const hero = () => document.querySelector(".bd-detail-hero") as HTMLElement;
const tags = () =>
    [...hero().querySelectorAll(".bd-hero-tags .bd-tag")].map((tag) => ({
        text: tag.textContent,
        tone: [...tag.classList].find((name) => name.startsWith("bd-tag--"))?.replace("bd-tag--", ""),
    }));
const actions = () => hero().querySelector(".bd-detail-actions-row") as HTMLElement | null;

async function openEvent(event: EventCard | null, options: { games?: unknown[]; shareUrl?: string | null } = {}) {
    const fake = fakeApp();
    const view = { ...eventView(EventPhase.Ready, event, (options.games ?? []) as never) } as unknown as {
        shareUrl: string | null;
    };
    if (options.shareUrl !== undefined) view.shareUrl = options.shareUrl;
    startWith(fake, "openEvent", view);
    await renderApp("/events/1", fake);
    return fake;
}

async function openGiveaway(overrides: Parameters<typeof giveawayPage>[0] = {}) {
    const fake = fakeApp();
    startWith(fake, "openGiveaway", giveawayView(DetailPhase.Ready, giveawayPage(overrides)));
    await renderApp("/giveaway/7", fake);
    return fake;
}

const eventOf = (fields: Record<string, unknown>) =>
    ({ ...eventCard(1, EventStatusKey.Upcoming, "INDIE Live Expo"), ...fields }) as unknown as EventCard;

/** Fails the picture as often as a browser would before its fallback shows: once, and once more. */
function failTwice(find: () => Element | null) {
    for (let attempt = 0; attempt < 2; attempt++) fireEvent.error(find() as Element);
}

describe("An event's tag", () => {
    it("is yellow for a live event, with no dot", async () => {
        await openEvent(eventOf({ status: EventStatusKey.Live }));
        expect(tags()).toEqual([{ text: eventStrings.status.Live, tone: "yellow" }]);
        expect(hero().querySelector(".bd-live-dot, .bd-hero-tag")).toBeNull();
    });

    it("is an outline for an upcoming event and for one that is over", async () => {
        await openEvent(eventOf({ status: EventStatusKey.Upcoming }));
        expect(tags()).toEqual([{ text: eventStrings.status.Upcoming, tone: "outline" }]);
    });

    it("is an outline Ended for one that is over", async () => {
        await openEvent(eventOf({ status: EventStatusKey.Ended }));
        expect(tags()).toEqual([{ text: eventStrings.status.Ended, tone: "outline" }]);
    });

    it("is none when the event record is unknown, which also has no facts and is named as a gaming event", async () => {
        await openEvent(null);
        expect(tags()).toEqual([]);
        expect(hero().querySelector(".bd-hero-tags")).toBeNull();
        expect(hero().querySelector(".bd-detail-facts")).toBeNull();
        expect(screen.getByRole("heading", { level: 1 }).textContent).toBe(eventStrings.untitled);
        expect(hero().querySelector(".bd-detail-art .bd-plate")).not.toBeNull();
    });
});

describe("An event's picture", () => {
    const art = () => hero().querySelector(".bd-detail-art") as HTMLElement;

    it("is its logo whole in a 448 by 252 box named for the event", async () => {
        await openEvent(eventOf({ logo: image("https://images.igdb.com/el1.jpg") }));
        const logo = art().querySelector("img") as HTMLImageElement;
        expect(logo.getAttribute("alt")).toBe("INDIE Live Expo key art");
        expect([logo.width, logo.height]).toEqual([448, 252]);
        expect(art().querySelector(".bd-date-plate, .bd-plate")).toBeNull();
    });

    it("is the date plate, hidden from screen readers, when there is no logo", async () => {
        await openEvent(eventOf({ logo: null, startDateIso: "2026-12-13" }));
        const plate = art().querySelector(".bd-date-plate") as HTMLElement;
        expect(plate.getAttribute("aria-hidden")).toBe("true");
        expect(plate.querySelector(".bd-date-plate__day")?.textContent).toBe("13");
        expect(plate.querySelector(".bd-date-plate__month")?.textContent).toBe("Dec");
        expect(plate.querySelector(".bd-date-plate__weekday")?.textContent).toBe("Sunday");
        expect(art().querySelector("img")).toBeNull();
        expect(art().querySelector(".bd-detail-art__placeholder")).toBeNull();
    });

    it("is the wide plate, and not the date plate, when its logo fails twice", async () => {
        await openEvent(eventOf({ logo: image("https://images.igdb.com/el1.jpg"), startDateIso: "2026-12-13" }));
        failTwice(() => art().querySelector("img"));
        expect(art().querySelector("img")).toBeNull();
        expect(art().querySelector(".bd-date-plate")).toBeNull();
        expect(art().querySelector("svg.bd-plate")).not.toBeNull();
    });

    it("is the wide plate when Kotlin gave no day and there is no logo", async () => {
        await openEvent(eventOf({ logo: null, startDateIso: "" }));
        expect(art().querySelector(".bd-date-plate")).toBeNull();
        expect(art().querySelector("svg.bd-plate")).not.toBeNull();
    });
});

describe("An event's head and actions", () => {
    it("is the trail of parents, the tag, the title and the facts, then Watch and Share side by side", async () => {
        await openEvent(eventOf({ status: EventStatusKey.Ended }));
        const text = hero().querySelector(".bd-detail-lead__text") as HTMLElement;
        const order = [...text.children].map((child) => child.className.split(" ")[0] || child.tagName.toLowerCase());
        expect(order).toEqual([
            "bd-breadcrumb",
            "bd-hero-tags",
            "bd-page-heading",
            "bd-detail-facts",
            "bd-detail-actions-row",
        ]);
        const trail = within(text).getByRole("navigation", { name: strings.breadcrumb });
        expect(
            within(trail)
                .getAllByRole("link")
                .map((link) => link.textContent),
        ).toEqual([strings.navigation.home, strings.gamingEvents]);
        expect(trail.querySelector('[aria-current="page"]')?.classList.contains("bd-visually-hidden")).toBe(true);
        const row = actions() as HTMLElement;
        expect(within(row).getByRole("link", { name: /Watch/ }).className).toContain("bd-button--primary");
        expect(within(row).getByRole("button", { name: "Share this event" })).toBeTruthy();
        expect(row.children[0]?.className).toContain("bd-button--primary");
    });

    it("is Share alone when the event has no stream link", async () => {
        await openEvent(eventOf({ watchUrl: null }));
        expect(within(actions() as HTMLElement).getAllByRole("button")).toHaveLength(1);
        expect(screen.queryByRole("link", { name: /Watch|Open stream/ })).toBeNull();
        expect(within(actions() as HTMLElement).getByRole("button", { name: "Share this event" })).toBeTruthy();
    });

    it("has no row of actions when there is neither a stream nor a link to share", async () => {
        await openEvent(eventOf({ watchUrl: null }), { shareUrl: null });
        expect(actions()).toBeNull();
    });

    it("puts Back and Share first on a phone, with no trail and the full-width Watch button last", async () => {
        media.desktop = false;
        await openEvent(eventOf({ status: EventStatusKey.Live }));
        const top = hero().querySelector(".bd-detail-top") as HTMLElement;
        expect(top.firstElementChild).toBe(screen.getByRole("link", { name: strings.back }));
        expect(within(top).getByRole("button", { name: "Share this event" })).toBeTruthy();
        expect(hero().querySelector(".bd-breadcrumb")).toBeNull();
        expect(actions()).toBeNull();
        const lead = hero().querySelector(".bd-detail-lead") as HTMLElement;
        expect(top.nextElementSibling).toBe(lead);
        expect(lead.firstElementChild?.classList.contains("bd-detail-art")).toBe(true);
        const watch = screen.getByRole("link", { name: /Watch/ });
        expect(watch.className).toContain("bd-button--block");
        expect(watch.className).toContain("bd-button--lg");
        expect(hero().querySelectorAll("button")).toHaveLength(1);
    });
});

describe("An event's games", () => {
    it("say that they appear after the show for an event that has not ended", async () => {
        await openEvent(eventOf({ status: EventStatusKey.Live }));
        expect(screen.getByRole("heading", { level: 3, name: eventStrings.afterTheShow })).toBeTruthy();
    });

    it("show the empty line, and not that note, for an event that ended with none", async () => {
        await openEvent(eventOf({ status: EventStatusKey.Ended }));
        expect(screen.queryByRole("heading", { level: 3, name: eventStrings.afterTheShow })).toBeNull();
        expect(document.querySelector(".bd-event-body")?.textContent).toContain(strings.sectionEmpty);
    });

    it("keep the hero when they fail, with Try again in the games' section", async () => {
        const fake = fakeApp();
        startWith(fake, "openEvent", {
            ...eventView(EventPhase.Failed, eventOf({ status: EventStatusKey.Ended })),
            error: { name: "Server" },
        });
        await renderApp("/events/1", fake);
        expect(hero().querySelector("h1")?.textContent).toBe("INDIE Live Expo");
        expect(
            within(document.querySelector(".bd-event-body") as HTMLElement).getByRole("button", {
                name: strings.tryAgain,
            }),
        ).toBeTruthy();
    });

    it("count the games they show as a numeral", async () => {
        await openEvent(eventOf({ status: EventStatusKey.Ended }), { games: [game(7), game(8), game(9)] });
        expect(document.querySelector(".bd-count-header__count")?.textContent).toBe("3 games");
    });
});

describe("A giveaway's tags", () => {
    it("are a yellow Ends tomorrow and then the kind, and never Free", async () => {
        await openGiveaway({ daysLeft: 1 });
        expect(tags()).toEqual([
            { text: cardStrings.endsTomorrow, tone: "yellow" },
            { text: "Game", tone: "outline" },
        ]);
        expect(
            within(hero().querySelector(".bd-hero-tags") as HTMLElement).queryByText(giveawayStrings.free),
        ).toBeNull();
    });

    it("are the kind alone for one that ends today", async () => {
        await openGiveaway({ daysLeft: 0 });
        expect(tags()).toEqual([{ text: "Game", tone: "outline" }]);
    });

    it("are the kind alone for one that ends later", async () => {
        await openGiveaway({ daysLeft: 5 });
        expect(tags()).toEqual([{ text: "Game", tone: "outline" }]);
    });

    it("are the kind alone for one with no end date, even when Kotlin counted a day", async () => {
        await openGiveaway({ ending: GiveawayEndingKind.OpenEnded, endDate: null, daysLeft: 1 });
        expect(tags()).toEqual([{ text: "Game", tone: "outline" }]);
        expect(screen.getAllByText(giveawayStrings.noEndDate).length).toBeGreaterThan(0);
    });

    it("are an outline Ended and then the kind for one that is over", async () => {
        await openGiveaway({ ending: GiveawayEndingKind.Ended, endDate: "Dec 7, 2026", daysLeft: null });
        expect(tags()).toEqual([
            { text: giveawayStrings.ended, tone: "outline" },
            { text: "Game", tone: "outline" },
        ]);
    });

    it("are none for one that ends later and has no kind", async () => {
        await openGiveaway({ daysLeft: 5, type: null });
        expect(hero().querySelector(".bd-hero-tags")).toBeNull();
    });
});

describe("A giveaway that ended", () => {
    const over = { ending: GiveawayEndingKind.Ended, endDate: "Dec 7, 2026", daysLeft: null } as const;

    it("has a disabled button that says so, then the way to the current ones, then Share", async () => {
        await openGiveaway(over);
        const button = within(hero()).getByRole("button", {
            name: giveawayStrings.giveawayEnded,
        }) as HTMLButtonElement;
        expect(button.disabled).toBe(true);
        expect(button.type).toBe("button");
        expect(button.getAttribute("aria-disabled")).toBeNull();
        expect(button.tagName).toBe("BUTTON");
        const row = [...(actions() as HTMLElement).children];
        expect(row[0]).toBe(button);
        expect(row[1]?.textContent).toBe(giveawayStrings.seeCurrent);
        expect(row[1]?.getAttribute("href")).toBe("/giveaways");
        expect(row[2]?.querySelector("button")?.getAttribute("aria-label")).toBe("Share this giveaway");
        expect(screen.queryByRole("link", { name: /Get giveaway/ })).toBeNull();
        // Pressing it does nothing, and it has no trail.
        await userEvent.click(button);
        expect(button.className).not.toContain("bd-button--primary");
    });

    it("dims its picture", async () => {
        await openGiveaway(over);
        expect(hero().querySelector(".bd-detail-art")?.classList.contains("bd-detail-art--ended")).toBe(true);
    });

    it("has no Ends row when it has no date", async () => {
        await openGiveaway({ ...over, endDate: null });
        expect(screen.queryByText(giveawayStrings.ends)).toBeNull();
        expect(screen.queryByText(giveawayStrings.ended, { selector: "dt" })).toBeNull();
    });

    it("stacks the button and its link on a phone, the button as wide as the screen", async () => {
        media.desktop = false;
        await openGiveaway(over);
        const stack = hero().querySelector(".bd-detail-ended") as HTMLElement;
        const button = within(stack).getByRole("button", { name: giveawayStrings.giveawayEnded });
        expect(button.className).toContain("bd-button--block");
        expect(stack.children[1]?.textContent).toBe(giveawayStrings.seeCurrent);
        expect(hero().querySelector(".bd-detail-top button")).not.toBeNull();
    });
});

describe("A giveaway's picture and actions", () => {
    const art = () => hero().querySelector(".bd-detail-art") as HTMLElement;

    it("is 460 by 215 and named for the giveaway", async () => {
        await openGiveaway();
        const picture = art().querySelector("img") as HTMLImageElement;
        expect([picture.width, picture.height]).toEqual([460, 215]);
        expect(art().classList.contains("bd-detail-art--giveaway")).toBe(true);
    });

    it("is the wide plate where there is no picture, and where it fails twice", async () => {
        await openGiveaway({ image: null });
        expect(art().querySelector("svg.bd-plate")).not.toBeNull();
        expect(art().querySelector("img")).toBeNull();
    });

    it("gives way to the wide plate once it fails twice", async () => {
        await openGiveaway();
        failTwice(() => art().querySelector("img"));
        expect(art().querySelector("img")).toBeNull();
        expect(art().querySelector("svg.bd-plate")).not.toBeNull();
    });

    it("has Get giveaway and Share side by side", async () => {
        await openGiveaway();
        const row = actions() as HTMLElement;
        expect(row.children[0]?.className).toContain("bd-button--primary");
        expect(within(row).getByRole("button", { name: "Share this giveaway" })).toBeTruthy();
    });

    it("is Share alone for a running giveaway with no address", async () => {
        await openGiveaway({ openUrl: null });
        const row = actions() as HTMLElement;
        expect(row.children).toHaveLength(1);
        expect(within(row).getByRole("button", { name: "Share this giveaway" })).toBeTruthy();
    });

    it("has no row of actions when it has neither", async () => {
        await openGiveaway({ openUrl: null, shareUrl: null });
        expect(actions()).toBeNull();
    });
});

describe("A giveaway's body", () => {
    it("numbers its steps 01, 02 and 03 as numerals that screen readers skip", async () => {
        await openGiveaway();
        const numbers = [...document.querySelectorAll(".bd-step > .bd-step__number")];
        expect(numbers.map((number) => number.textContent)).toEqual(["01", "02", "03"]);
        for (const number of numbers) {
            expect(number.getAttribute("aria-hidden")).toBe("true");
            expect(number.classList.contains("bd-numeral")).toBe(true);
        }
    });

    it("leaves a single step as plain text, with no number", async () => {
        await openGiveaway({ claimSteps: ["Open the offer."] });
        expect(document.querySelector(".bd-steps")).toBeNull();
        expect(screen.getByText("Open the offer.").classList.contains("bd-detail-prose")).toBe(true);
    });

    it("keeps the Details card beside the text, with View on GamerPower in it, on a computer", async () => {
        await openGiveaway();
        const aside = document.querySelector(".bd-detail-body--giveaway > .bd-detail-aside") as HTMLElement;
        expect(within(aside).getByRole("heading", { level: 2, name: giveawayStrings.details })).toBeTruthy();
        expect(within(aside).getByRole("link", { name: /View on GamerPower/ })).toBeTruthy();
        expect(document.querySelectorAll("a[href='https://gamerpower.example/giveaway']")).toHaveLength(1);
    });

    it("holds one link in the Details card, the last thing in it, so a stuck card hides no focus", async () => {
        await openGiveaway();
        const aside = document.querySelector(".bd-detail-aside") as HTMLElement;
        const focusable = [...aside.querySelectorAll("a[href], button, input, select, textarea, [tabindex]")];
        expect(focusable).toHaveLength(1);
        expect(aside.lastElementChild?.lastElementChild).toBe(focusable[0]);
    });

    it("keeps the Details card under the header while it fits, and lets a taller one scroll with the page", async () => {
        const card = () => document.querySelector(".bd-detail-aside") as HTMLElement;
        const layout = (cardHeight: number, windowHeight: number) => {
            Object.defineProperty(window, "innerHeight", { value: windowHeight, configurable: true });
            vi.spyOn(HTMLElement.prototype, "offsetHeight", "get").mockImplementation(function (this: HTMLElement) {
                return this.classList.contains("bd-detail-aside") ? cardHeight : 0;
            });
            document.documentElement.style.setProperty("--bd-sticky-top", "73px");
        };
        try {
            layout(300, 768);
            await openGiveaway();
            // The header's 73px and the 24px gap.
            expect(card().style.getPropertyValue("--bd-rail-top")).toBe("97px");
            expect(card().style.getPropertyValue("--bd-rail-position")).toBe("sticky");
            expect(card().classList.contains("bd-detail-aside--sticky")).toBe(true);
            act(() => {
                layout(900, 768);
                window.dispatchEvent(new Event("resize"));
            });
            expect(card().style.getPropertyValue("--bd-rail-position")).toBe("static");
        } finally {
            vi.restoreAllMocks();
            Object.defineProperty(window, "innerHeight", { value: 768, configurable: true });
        }
    });

    it("puts the Details card first in the body on a phone, and View on GamerPower last", async () => {
        media.desktop = false;
        await openGiveaway();
        expect(document.querySelector(".bd-detail-aside")).toBeNull();
        const main = document.querySelector(".bd-detail-body--giveaway > .bd-detail-main") as HTMLElement;
        expect(main.firstElementChild?.classList.contains("bd-rail-card")).toBe(true);
        const link = within(main).getByRole("link", { name: /View on GamerPower/ });
        expect(main.lastElementChild).toBe(link);
        expect(link.className).toContain("bd-button--block");
        expect(document.querySelectorAll("a[href='https://gamerpower.example/giveaway']")).toHaveLength(1);
    });
});

describe("The Share menu of an event or a giveaway", () => {
    const menu = () => document.querySelector(".bd-share__menu") as HTMLElement;

    /** jsdom lays nothing out, so the window is [room] px wide and the open menu is drawn from [left] to [right]. */
    function drawMenu(room: number, left: number, right: number) {
        Object.defineProperty(document.documentElement, "clientWidth", { configurable: true, value: room });
        vi.spyOn(HTMLElement.prototype, "getBoundingClientRect").mockImplementation(function (this: HTMLElement) {
            const box = this.classList.contains("bd-share__menu") ? { left, right } : { left: 0, right: 0 };
            return { ...box, width: box.right - box.left, top: 0, bottom: 0, height: 0, x: box.left, y: 0 } as DOMRect;
        });
    }

    it("stays where it hangs when it is inside the window", async () => {
        await openEvent(eventOf({}));
        drawMenu(1440, 706, 926);
        await userEvent.click(screen.getByRole("button", { name: "Share this event" }));
        expect(menu().hidden).toBe(false);
        expect(menu().style.translate).toBe("");
    });

    it("is moved back in when its right edge would pass the window's, so it is whole on a narrow window", async () => {
        await openEvent(eventOf({}));
        drawMenu(600, 408, 628);
        await userEvent.click(screen.getByRole("button", { name: "Share this event" }));
        // 8 px of room is kept: it ends at 592, which is 36 px to the left of where it hung.
        expect(menu().style.translate).toBe("-36px");
    });

    it("is moved back in when its left edge would pass the window's", async () => {
        await openEvent(eventOf({}));
        drawMenu(600, -20, 200);
        await userEvent.click(screen.getByRole("button", { name: "Share this event" }));
        expect(menu().style.translate).toBe("28px");
    });

    it("is measured again when the window changes size while it is open, and let go once it is wide", async () => {
        await openEvent(eventOf({}));
        drawMenu(1440, 706, 926);
        await userEvent.click(screen.getByRole("button", { name: "Share this event" }));
        expect(menu().style.translate).toBe("");
        // The window narrows to 600 px under the open menu, which then hangs 36 px past its edge.
        drawMenu(600, 408, 628);
        act(() => window.dispatchEvent(new Event("resize")));
        expect(menu().style.translate).toBe("-36px");
        drawMenu(1440, 706, 926);
        act(() => window.dispatchEvent(new Event("resize")));
        expect(menu().style.translate).toBe("");
    });

    it("listens to the window's size only while it is open, and lets the listener go when it closes", async () => {
        const added = vi.spyOn(window, "addEventListener");
        const removed = vi.spyOn(window, "removeEventListener");
        await openEvent(eventOf({}));
        drawMenu(1440, 706, 926);
        const resizes = (spy: typeof added) => spy.mock.calls.filter(([type]) => type === "resize").map(([, fn]) => fn);
        const before = resizes(added).length;
        await userEvent.click(screen.getByRole("button", { name: "Share this event" }));
        const listeners = resizes(added).slice(before);
        expect(listeners, "one listener while open").toHaveLength(1);
        expect(resizes(removed)).not.toContain(listeners[0]);
        await userEvent.keyboard("{Escape}");
        expect(resizes(removed)).toContain(listeners[0]);
    });

    it("is put back where it hangs when it closes, and measured again when it opens again", async () => {
        await openEvent(eventOf({}));
        drawMenu(600, 408, 628);
        const share = screen.getByRole("button", { name: "Share this event" });
        await userEvent.click(share);
        expect(menu().style.translate).toBe("-36px");
        await userEvent.keyboard("{Escape}");
        expect(menu().hidden).toBe(true);
        expect(menu().style.translate).toBe("");
        drawMenu(600, 300, 520);
        await userEvent.click(share);
        expect(menu().style.translate).toBe("");
    });
});

describe("The loading hero of an event or a giveaway", () => {
    const places = () =>
        [...document.querySelectorAll(".bd-detail-lead__text > .bd-skeleton")].map(
            (place) => [...place.classList].find((name) => name.startsWith("bd-detail-skeleton__")) ?? "",
        );

    it("holds a place for the trail, tags, title, facts and button, in that order, on a computer", () => {
        for (const giveaway of [false, true]) {
            render(<HeroSkeleton giveaway={giveaway} />);
            expect(places()).toEqual([
                "bd-detail-skeleton__crumbs",
                "bd-detail-skeleton__tags",
                "bd-detail-skeleton__title",
                "bd-detail-skeleton__facts",
                "bd-detail-skeleton__action",
            ]);
            cleanup();
        }
    });

    it("moves the trail's place above the art on a phone and keeps the tag row's", () => {
        media.desktop = false;
        render(<HeroSkeleton />);
        expect(places()).toEqual([
            "bd-detail-skeleton__tags",
            "bd-detail-skeleton__title",
            "bd-detail-skeleton__facts",
            "bd-detail-skeleton__action",
        ]);
        expect(document.querySelector(".bd-detail-top > .bd-detail-skeleton__crumbs")).not.toBeNull();
    });
});
