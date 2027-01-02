// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import type { EventCard, GiveawayCard } from "braindance";
import { EventStatusKey } from "braindance";
import { describe, expect, it } from "vitest";
import { EventArt, GameCover, GiveawayArt } from "../components/browse/cards";
import { cardStrings } from "../components/browse/formatting";
import { giveawayStrings } from "../components/detail/detailStrings";
import { Tag } from "../components/ui/Tag";
import { RouterProvider } from "../router/RouterContext";
import { Router } from "../router/router";
import { eventCard, fakeApp, game, giveaway, image } from "../testing/fakes";

function inRouter(node: React.ReactNode): HTMLElement {
    const router = new Router(fakeApp().app.routes, window, "/", null);
    return render(<RouterProvider router={router}>{node}</RouterProvider>).container;
}

/** The text of each tag in [container], with its tone and where it sits. */
function tags(container: HTMLElement) {
    return [...container.querySelectorAll(".bd-tag")].map((tag) => ({
        text: tag.querySelector(".bd-tag__text")?.textContent,
        tone: ["yellow", "outline", "ink"].find((tone) => tag.classList.contains(`bd-tag--${tone}`)),
        end: tag.classList.contains("bd-card__tag--end"),
    }));
}

describe("Tag", () => {
    it("is one slanted label in three tones, with the words in an inner element that leans back", () => {
        for (const tone of ["yellow", "outline", "ink"] as const) {
            const container = inRouter(<Tag tone={tone}>Words</Tag>);
            const tag = container.querySelector(".bd-tag") as HTMLElement;
            expect(tag.classList.contains(`bd-tag--${tone}`)).toBe(true);
            expect(tag.firstElementChild?.className).toBe("bd-tag__text");
            expect(tag.textContent).toBe("Words");
            cleanup();
        }
    });

    it("is an outline when no tone is given, and small only when asked", () => {
        const container = inRouter(<Tag>Quiet</Tag>);
        const tag = container.querySelector(".bd-tag") as HTMLElement;
        expect(tag.classList.contains("bd-tag--outline")).toBe(true);
        expect(tag.classList.contains("bd-tag--sm")).toBe(false);
        expect(tag.classList.contains("bd-tag--rank")).toBe(false);
        cleanup();
        const small = inRouter(
            <Tag tone="yellow" rank size="sm">
                01
            </Tag>,
        ).querySelector(".bd-tag") as HTMLElement;
        expect(small.classList.contains("bd-tag--sm")).toBe(true);
        expect(small.classList.contains("bd-tag--rank")).toBe(true);
    });

    it("hides from screen readers only when it is decorative", () => {
        const plain = inRouter(<Tag>Seen</Tag>).querySelector(".bd-tag") as HTMLElement;
        expect(plain.getAttribute("aria-hidden")).toBeNull();
        cleanup();
        const decorative = inRouter(<Tag decorative>Unheard</Tag>).querySelector(".bd-tag") as HTMLElement;
        expect(decorative.getAttribute("aria-hidden")).toBe("true");
    });
});

describe("A game's rank tag", () => {
    it("is yellow with two digits for a place under ten, and the number as it is from a hundred", () => {
        const cases: Array<[number, string]> = [
            [1, "01"],
            [9, "09"],
            [10, "10"],
            [99, "99"],
            [100, "100"],
        ];
        for (const [rank, shown] of cases) {
            const container = inRouter(<GameCover game={game(1, "Alpha", null)} rank={rank} sizes="168px" />);
            const [tag] = tags(container);
            expect(tag, `rank ${rank}`).toEqual({ text: expect.stringContaining(shown), tone: "yellow", end: false });
            // Screen readers hear the place in words, and the digits are only a look.
            expect(container.querySelector(".bd-visually-hidden")?.textContent).toBe(cardStrings.rank(rank));
            expect(container.querySelector('.bd-tag [aria-hidden="true"]')?.textContent).toBe(shown);
            expect(container.querySelector(".bd-tag--rank")).not.toBeNull();
            cleanup();
        }
    });

    it("is absent without a rank", () => {
        expect(tags(inRouter(<GameCover game={game(1, "Alpha", null)} sizes="168px" />))).toEqual([]);
    });
});

describe("A giveaway card's tags", () => {
    const withFields = (fields: Record<string, unknown>) => ({ ...giveaway(1), ...fields }) as unknown as GiveawayCard;

    it("has no Free tag, and shows its kind alone as an ink tag at the left edge", () => {
        const container = inRouter(<GiveawayArt giveaway={giveaway(1)} />);
        expect(tags(container)).toEqual([{ text: "Game", tone: "ink", end: false }]);
        expect(container.textContent).not.toContain(giveawayStrings.free);
    });

    it("marks one that ends tomorrow in yellow at the left, and moves its kind to the right edge", () => {
        const container = inRouter(<GiveawayArt giveaway={withFields({ endsTomorrow: true, endLabel: "1 day" })} />);
        expect(tags(container)).toEqual([
            { text: cardStrings.endsTomorrow, tone: "yellow", end: false },
            { text: "Game", tone: "ink", end: true },
        ]);
    });

    it("takes the fact from Kotlin, never from the words of the end label", () => {
        const sayingOneDay = inRouter(
            <GiveawayArt giveaway={withFields({ endLabel: "1 day", endsTomorrow: false })} />,
        );
        expect(tags(sayingOneDay).map((tag) => tag.tone)).toEqual(["ink"]);
        cleanup();
        const sayingNothing = inRouter(<GiveawayArt giveaway={withFields({ endLabel: null, endsTomorrow: true })} />);
        expect(tags(sayingNothing).map((tag) => tag.tone)).toEqual(["yellow", "ink"]);
    });

    it("has no yellow tag for one with no end date, and none for one ending today, which says so in its line", () => {
        const open = inRouter(<GiveawayArt giveaway={withFields({ endLabel: null })} />);
        expect(tags(open).map((tag) => tag.tone)).toEqual(["ink"]);
        expect(open.querySelector(".bd-card__meta")?.textContent).not.toContain("tomorrow");
        cleanup();
        const today = inRouter(<GiveawayArt giveaway={withFields({ endLabel: "Ends soon", endsTomorrow: false })} />);
        expect(tags(today).map((tag) => tag.tone)).toEqual(["ink"]);
        expect(today.querySelector(".bd-card__meta")?.textContent).toContain("Ends soon");
    });

    it("has only the yellow tag, at the left, when the kind is unknown", () => {
        const container = inRouter(<GiveawayArt giveaway={withFields({ type: null, endsTomorrow: true })} />);
        expect(tags(container)).toEqual([{ text: cardStrings.endsTomorrow, tone: "yellow", end: false }]);
    });

    it("has no tag when it has neither a kind nor a close end", () => {
        expect(tags(inRouter(<GiveawayArt giveaway={withFields({ type: null })} />))).toEqual([]);
    });
});

describe("An event card's tag", () => {
    const withStatus = (status: EventStatusKey) => ({ ...eventCard(1), status }) as unknown as EventCard;

    it("is yellow Live now for a live event, and ink Ended for one that is over", () => {
        expect(tags(inRouter(<EventArt event={withStatus(EventStatusKey.Live)} />))).toEqual([
            { text: "Live now", tone: "yellow", end: false },
        ]);
        cleanup();
        expect(tags(inRouter(<EventArt event={withStatus(EventStatusKey.Ended)} />))).toEqual([
            { text: cardStrings.eventStatus.Ended, tone: "ink", end: false },
        ]);
    });

    it("has no tag for an event still to come, whose line says when", () => {
        const container = inRouter(<EventArt event={withStatus(EventStatusKey.Upcoming)} />);
        expect(tags(container)).toEqual([]);
        expect(container.querySelector(".bd-card__meta")?.textContent).toBe(cardStrings.eventInDays(2));
    });
});

describe("An event's date plate", () => {
    const plateOf = (fields: Record<string, unknown>) =>
        inRouter(<EventArt event={{ ...eventCard(1), ...fields } as unknown as EventCard} />);
    const parts = (container: HTMLElement) => ({
        day: container.querySelector(".bd-date-plate__day")?.textContent,
        month: container.querySelector(".bd-date-plate__month")?.textContent,
        weekday: container.querySelector(".bd-date-plate__weekday")?.textContent,
    });

    it("shows the day, the month and the weekday of an event with no logo, hidden from screen readers", () => {
        const container = plateOf({ startDateIso: "2026-12-13" });
        expect(parts(container)).toEqual({ day: "13", month: "Dec", weekday: "Sunday" });
        expect(container.querySelector(".bd-date-plate")?.getAttribute("aria-hidden")).toBe("true");
        expect(container.querySelector(".bd-date-plate__day")?.classList.contains("bd-numeral")).toBe(true);
        // The card's line still says when, for those who do not see the plate.
        expect(container.querySelector(".bd-card__meta")?.textContent).toBe(cardStrings.eventInDays(2));
    });

    it("sets the day as two digits, and reads the ISO day as that calendar day at the start and end of months", () => {
        const days: Array<[string, { day: string; month: string; weekday: string }]> = [
            ["2027-01-04", { day: "04", month: "Jan", weekday: "Monday" }],
            ["2026-12-31", { day: "31", month: "Dec", weekday: "Thursday" }],
            ["2026-03-01", { day: "01", month: "Mar", weekday: "Sunday" }],
            ["2028-02-29", { day: "29", month: "Feb", weekday: "Tuesday" }],
        ];
        for (const [iso, expected] of days) {
            expect(parts(plateOf({ startDateIso: iso })), iso).toEqual(expected);
            cleanup();
        }
    });

    it("keeps the plate off an event whose logo loads, and puts the fallback in place of a logo that fails", () => {
        const withLogo = plateOf({ logo: image("https://images.igdb.com/el1.jpg"), startDateIso: "2026-12-13" });
        expect(withLogo.querySelector(".bd-date-plate")).toBeNull();
        const logo = withLogo.querySelector("img") as HTMLImageElement;
        fireEvent.error(logo);
        fireEvent.error(withLogo.querySelector("img") as HTMLImageElement);
        expect(withLogo.querySelector(".bd-date-plate")).toBeNull();
        expect(withLogo.querySelector(".bd-plate")).not.toBeNull();
    });

    it("falls back to the plate for a picture when Kotlin gave no day", () => {
        const container = plateOf({ startDateIso: "" });
        expect(container.querySelector(".bd-date-plate")).toBeNull();
        expect(container.querySelector(".bd-plate")).not.toBeNull();
    });
});

describe("The tags on one card", () => {
    it("are in the media box, so they hang over the picture and not over its text", () => {
        const container = inRouter(<GameCover game={game(1, "Alpha", null)} rank={1} sizes="168px" />);
        expect(container.querySelector(".bd-card__media > .bd-card__tag")).not.toBeNull();
        expect(screen.queryByText("Free")).toBeNull();
    });
});
