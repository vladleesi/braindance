// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ThemeKind } from "../bridge/preferences";
import { releasesStrings } from "../components/browse/releaseWeek";
import { strings } from "../strings";
import { fakeApp } from "../testing/fakes";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

/** The page's running head, which holds the month and its two buttons. */
const head = () => document.querySelector("main .bd-running-head") as HTMLElement;
const previous = () => within(head()).getByRole("button", { name: "Previous month" });
const next = () => within(head()).getByRole("button", { name: "Next month" });
const month = () => head().querySelector(".bd-running-head__strap")?.textContent;
const week = () => screen.getByRole("list", { name: /^Week in / });
const cells = () => [...week().querySelectorAll("li")].map((cell) => cell.querySelector(".bd-week__date")?.textContent);
const todays = () => [...week().querySelectorAll("li")].filter((cell) => cell.getAttribute("aria-current") === "date");

/** Today as the page reads it when it opens: Tuesday 8 December 2026, noon. */
const OPENED = new Date(2026, 11, 8, 12);

beforeEach(() => {
    vi.useFakeTimers({ toFake: ["Date"], now: OPENED });
});

afterEach(() => {
    vi.useRealTimers();
});

describe("The month buttons of Releases", () => {
    it("open on this week of this month with today marked, and are named without 'coming soon'", async () => {
        await renderApp("/releases");
        expect(month()).toBe("December 2026");
        expect(cells()).toEqual(["7", "8", "9", "10", "11", "12", "13"]);
        expect(todays().map((cell) => cell.querySelector(".bd-week__date")?.textContent)).toEqual(["8"]);
        for (const button of [previous(), next()]) {
            expect(button.getAttribute("aria-disabled")).toBeNull();
            expect((button as HTMLButtonElement).disabled).toBe(false);
            expect(button.getAttribute("aria-label")).not.toMatch(/soon/i);
        }
        expect(releasesStrings.previousMonth).toBe("Previous month");
        expect(releasesStrings.nextMonth).toBe("Next month");
    });

    it("move one month per press, and the week is the one that holds that month's first", async () => {
        await renderApp("/releases");
        await userEvent.click(next());
        expect(month()).toBe("January 2027");
        // 1 January 2027 is a Friday, so the week starts on 28 December.
        expect(cells()).toEqual(["28", "29", "30", "31", "1", "2", "3"]);
        await userEvent.click(next());
        expect(month()).toBe("February 2027");
        expect(cells()).toEqual(["1", "2", "3", "4", "5", "6", "7"]);
        await userEvent.click(previous());
        await userEvent.click(previous());
        await userEvent.click(previous());
        expect(month()).toBe("November 2026");
        expect(cells()).toEqual(["26", "27", "28", "29", "30", "31", "1"]);
    });

    it("cross the year in both directions", async () => {
        await renderApp("/releases");
        for (let press = 0; press < 13; press++) await userEvent.click(next());
        expect(month()).toBe("January 2028");
        for (let press = 0; press < 25; press++) await userEvent.click(previous());
        expect(month()).toBe("December 2025");
    });

    it("show this week again, with today marked, on coming back to the current month", async () => {
        await renderApp("/releases");
        await userEvent.click(next());
        await userEvent.click(next());
        expect(todays()).toHaveLength(0);
        await userEvent.click(previous());
        await userEvent.click(previous());
        expect(month()).toBe("December 2026");
        expect(cells()).toEqual(["7", "8", "9", "10", "11", "12", "13"]);
        expect(todays()).toHaveLength(1);
    });

    it("count from the first of the month when today is the 31st, so no month is skipped", async () => {
        vi.setSystemTime(new Date(2026, 0, 31, 12));
        await renderApp("/releases");
        expect(month()).toBe("January 2026");
        await userEvent.click(next());
        expect(month()).toBe("February 2026");
        await userEvent.click(next());
        expect(month()).toBe("March 2026");
        await userEvent.click(previous());
        await userEvent.click(previous());
        await userEvent.click(previous());
        expect(month()).toBe("December 2025");
    });

    it("keep the cells and today's mark when the first's week also holds today, under the new month name", async () => {
        vi.setSystemTime(new Date(2026, 11, 31, 9));
        await renderApp("/releases");
        const before = cells();
        expect(before).toEqual(["28", "29", "30", "31", "1", "2", "3"]);
        await userEvent.click(next());
        expect(month()).toBe("January 2027");
        expect(cells()).toEqual(before);
        expect(todays().map((cell) => cell.querySelector(".bd-week__date")?.textContent)).toEqual(["31"]);
    });

    it("keep the month when the window crosses 600 px, and the same two buttons", async () => {
        await renderApp("/releases");
        const buttons = [previous(), next()];
        await userEvent.click(next());
        act(() => media.set({ desktop: false }));
        expect(month()).toBe("January 2027");
        expect(cells()).toEqual(["28", "29", "30", "31", "1", "2", "3"]);
        expect(previous()).toBe(buttons[0]);
        expect(next()).toBe(buttons[1]);
        act(() => media.set({ desktop: true }));
        expect(month()).toBe("January 2027");
        expect(previous()).toBe(buttons[0]);
        expect(next()).toBe(buttons[1]);
    });

    it("leave today as read on opening when midnight passes, and start from this month on a new visit", async () => {
        await renderApp("/releases");
        vi.setSystemTime(new Date(2026, 11, 9, 0, 5));
        await userEvent.click(next());
        await userEvent.click(previous());
        expect(todays().map((cell) => cell.querySelector(".bd-week__date")?.textContent)).toEqual(["8"]);
        await userEvent.click(next());
        const nav = within(document.querySelector(".bd-header") as HTMLElement);
        await userEvent.click(nav.getByRole("link", { name: strings.navigation.news }));
        await userEvent.click(nav.getByRole("link", { name: strings.navigation.releases }));
        expect(month()).toBe("December 2026");
        expect(todays().map((cell) => cell.querySelector(".bd-week__date")?.textContent)).toEqual(["9"]);
    });

    it("keep the focus on the button that was pressed, by mouse and by keyboard", async () => {
        await renderApp("/releases");
        const forward = next();
        await userEvent.click(forward);
        expect(document.activeElement).toBe(forward);
        expect(next()).toBe(forward);
        const back = previous();
        back.focus();
        await userEvent.keyboard("{Enter}");
        expect(month()).toBe("December 2026");
        expect(document.activeElement).toBe(back);
        await userEvent.keyboard(" ");
        expect(month()).toBe("November 2026");
        expect(document.activeElement).toBe(back);
        // A press never moves to the heading or opens a toast.
        expect(document.querySelector(".bd-toast")).toBeNull();
    });

    it("say the month in one polite live region that is there before the first press and keeps its place", async () => {
        await renderApp("/releases");
        const status = within(head()).getByRole("status");
        expect(status.textContent).toBe("December 2026");
        expect(status).toBe(head().querySelector(".bd-running-head__strap"));
        await userEvent.click(next());
        expect(within(head()).getByRole("status")).toBe(status);
        expect(status.textContent).toBe("January 2027");
        // No other element repeats the month as a live message, and the list is named for it, not announced.
        expect(screen.getAllByRole("status").filter((element) => element.textContent?.includes("2027"))).toEqual([
            status,
        ]);
        expect(week().getAttribute("aria-live")).toBeNull();
    });

    it("leave the filters' own words as they were, with their toast", async () => {
        await renderApp("/releases");
        await userEvent.click(screen.getByRole("button", { name: releasesStrings.wishlist }));
        expect(document.querySelector(".bd-toast")?.textContent).toContain(releasesStrings.filterComingSoon);
        await userEvent.click(screen.getByRole("button", { name: releasesStrings.filter }));
        expect(document.querySelector(".bd-toast")?.textContent).toContain(releasesStrings.filterComingSoon);
    });
});

describe("The week of Releases", () => {
    it("is a list of seven days named for its month, read as 'Mon 7', with today marked and said", async () => {
        await renderApp("/releases");
        const list = week();
        expect(list.getAttribute("aria-label")).toBe("Week in December 2026");
        expect(list.getAttribute("aria-hidden")).toBeNull();
        const items = within(list).getAllByRole("listitem");
        expect(items.map((item) => item.textContent?.replace(/\s+/g, " ").trim())).toEqual([
            "Mon 7",
            "Tue 8 Today",
            "Wed 9",
            "Thu 10",
            "Fri 11",
            "Sat 12",
            "Sun 13",
        ]);
        expect(items[1]?.getAttribute("aria-current")).toBe("date");
        expect(items.filter((item) => item.hasAttribute("aria-current"))).toHaveLength(1);
        // The word is the yellow tag's, so the cell shows what it says.
        expect(items[1]?.querySelector(".bd-tag--yellow")?.textContent).toBe("Today");
    });

    it("renames itself with the month, and never holds a link or a button", async () => {
        await renderApp("/releases");
        await userEvent.click(next());
        expect(week().getAttribute("aria-label")).toBe("Week in January 2027");
        expect(week().querySelectorAll("a, button, input, [tabindex]")).toHaveLength(0);
    });

    it("is a tab stop only while it scrolls sideways, under 760 px", async () => {
        await renderApp("/releases");
        expect(week().hasAttribute("tabindex")).toBe(false);
        act(() => media.set({ compactWeek: true }));
        expect(week().getAttribute("tabindex")).toBe("0");
        act(() => media.set({ compactWeek: false }));
        expect(week().hasAttribute("tabindex")).toBe(false);
    });

    /**
     * jsdom lays nothing out, so a row of 390 px with 16 px of padding and seven cells 104 px wide and 8 px apart is
     * drawn for the page: the cells' boxes follow the row's scroll, which the stub also keeps.
     */
    function layOutPhoneWeek() {
        const rect = (left: number, width: number) =>
            ({ left, right: left + width, width, top: 0, bottom: 0, height: 0, x: left, y: 0 }) as DOMRect;
        const scrolled = new Map<Element, number>();
        vi.spyOn(HTMLElement.prototype, "getBoundingClientRect").mockImplementation(function (this: HTMLElement) {
            if (this.matches(".bd-week")) return rect(0, 390);
            const index = [...(this.parentElement?.children ?? [])].indexOf(this);
            return rect(16 + index * 112 - (scrolled.get(this.parentElement as Element) ?? 0), 104);
        });
        const computed = window.getComputedStyle.bind(window);
        // The row's padding is the gutter. Everything else, such as the visibility checks of the queries, is jsdom's.
        vi.spyOn(window, "getComputedStyle").mockImplementation((element, pseudo) => {
            const style = computed(element, pseudo);
            if (!element.matches(".bd-week")) return style;
            return new Proxy(style, {
                get(target, property) {
                    if (property === "paddingInlineStart" || property === "paddingInlineEnd") return "16px";
                    const value = Reflect.get(target, property);
                    return typeof value === "function" ? value.bind(target) : value;
                },
            });
        });
        Object.defineProperty(HTMLElement.prototype, "scrollLeft", {
            configurable: true,
            get() {
                return scrolled.get(this) ?? 0;
            },
            set(value: number) {
                scrolled.set(this, value);
            },
        });
        const scrollIntoView = vi.fn();
        Element.prototype.scrollIntoView = scrollIntoView;
        return {
            scrollIntoView,
            restore() {
                Reflect.deleteProperty(HTMLElement.prototype, "scrollLeft");
                Reflect.deleteProperty(Element.prototype, "scrollIntoView");
            },
        };
    }

    it("opens with today's cell in view on a phone, by the row's own scroll and never the page's", async () => {
        vi.setSystemTime(new Date(2026, 11, 13, 12));
        media.desktop = false;
        media.compactWeek = true;
        const layout = layOutPhoneWeek();
        try {
            await renderApp("/releases");
            // Sunday is the seventh cell: its right edge is at 16 + 6 * 112 + 104 = 792, and the row shows up to 374.
            expect(week().scrollLeft).toBe(792 - (390 - 16));
            expect(layout.scrollIntoView).not.toHaveBeenCalled();
        } finally {
            layout.restore();
        }
    });

    it("opens another month on its 1st, which is the last cell of a week that ends on it", async () => {
        media.desktop = false;
        media.compactWeek = true;
        const layout = layOutPhoneWeek();
        try {
            await renderApp("/releases");
            expect(week().scrollLeft).toBe(0);
            // 1 November 2026 is a Sunday, the seventh cell.
            await userEvent.click(previous());
            expect(week().scrollLeft).toBe(792 - (390 - 16));
            // Back on this week the row returns to the left to show Tuesday, and then 1 January 2027, a Friday, is the
            // fifth cell: its right edge is at 16 + 4 * 112 + 104 = 568.
            await userEvent.click(next());
            expect(week().scrollLeft).toBe(112);
            await userEvent.click(next());
            expect(week().scrollLeft).toBe(568 - (390 - 16));
            expect(layout.scrollIntoView).not.toHaveBeenCalled();
        } finally {
            layout.restore();
        }
    });

    it("leaves a week alone whose today is already in view", async () => {
        media.desktop = false;
        media.compactWeek = true;
        const layout = layOutPhoneWeek();
        try {
            await renderApp("/releases");
            expect(week().scrollLeft).toBe(0);
        } finally {
            layout.restore();
        }
    });
});

describe("The head of Releases and News", () => {
    it("is the month with its buttons on Releases, then the title with its tag, the filters and Filter", async () => {
        await renderApp("/releases");
        const block = document.querySelector("main .bd-title-block") as HTMLElement;
        expect(block.firstElementChild).toBe(head());
        const row = block.querySelector(".bd-title-row") as HTMLElement;
        const main = row.querySelector(".bd-planned__main") as HTMLElement;
        expect(main.querySelector("h1")?.textContent).toBe(strings.pages.Releases);
        const tag = main.querySelector(".bd-tag--outline") as HTMLElement;
        expect(tag.textContent).toBe(strings.soon.comingSoon);
        // The clock note is gone: the tag is the one place that says it.
        expect(screen.queryByText("This page is coming soon")).toBeNull();
        const tools = row.querySelector(".bd-planned__tools") as HTMLElement;
        expect(
            within(tools)
                .getAllByRole("button")
                .map((button) => button.textContent),
        ).toEqual([releasesStrings.all, releasesStrings.wishlist, releasesStrings.events, releasesStrings.filter]);
    });

    it("is a kicker without buttons on News, and a live region on neither of its words", async () => {
        await renderApp("/news");
        expect(head().querySelector(".bd-running-head__strap")?.textContent).toBe(strings.news.kicker);
        expect(head().querySelectorAll("button")).toHaveLength(0);
        expect(head().querySelector("[role=status]")).toBeNull();
        expect(screen.getByRole("heading", { level: 1 }).textContent).toBe(strings.pages.News);
        expect(document.querySelector(".bd-title-row .bd-tag--outline")?.textContent).toBe(strings.soon.comingSoon);
        await userEvent.click(screen.getByRole("button", { name: strings.news.customizeSources }));
        expect(document.querySelector(".bd-toast")?.textContent).toContain(strings.news.sourcesComingSoon);
        await userEvent.click(screen.getByRole("button", { name: strings.news.saved }));
        expect(document.querySelector(".bd-toast")?.textContent).toContain(
            strings.library.comingSoon(strings.news.saved),
        );
    });

    it("puts a phone's running head first, above the 64 px bar of title, tag, action and Settings", async () => {
        media.desktop = false;
        await renderApp("/releases");
        const top = document.querySelector("main .bd-planned__top") as HTMLElement;
        expect(top.children[0]).toBe(head());
        const bar = top.children[1] as HTMLElement;
        expect(bar.classList.contains("bd-page-bar")).toBe(true);
        expect(bar.querySelector("h1")?.textContent).toBe(strings.pages.Releases);
        expect(bar.querySelector(".bd-tag--outline")?.textContent).toBe(strings.soon.comingSoon);
        // A phone's round button is named by its note, as every such button is.
        expect(within(bar).getByRole("button", { name: releasesStrings.filterComingSoon })).toBeTruthy();
        expect(within(bar).getByRole("link", { name: strings.settings })).toBeTruthy();
        // The week, the filters, and then the panel follow, and the filters leave the title row.
        const page = document.querySelector("main .bd-planned") as HTMLElement;
        expect([...page.children].map((child) => child.className.split(" ")[0])).toEqual([
            "bd-planned__top",
            "bd-week",
            "bd-chips",
            "bd-planned-panel",
        ]);
        expect(page.querySelector(".bd-chips")?.classList.contains("bd-edge-scroll")).toBe(true);
    });

    it("keeps the month's buttons mounted when the window turns from a phone to wide", async () => {
        media.desktop = false;
        await renderApp("/releases");
        const buttons = [previous(), next()];
        act(() => media.set({ desktop: true }));
        // The very same elements, which a deep comparison of two buttons would not tell.
        expect(previous()).toBe(buttons[0]);
        expect(next()).toBe(buttons[1]);
    });
});

describe("The panel of Releases and News", () => {
    const panel = () => document.querySelector("main .bd-planned-panel") as HTMLElement;
    const mascot = () => panel().querySelector("img") as HTMLImageElement;

    it("is one title and one line beside BD, with no tag and no icon tile of its own", async () => {
        await renderApp("/releases");
        expect(within(panel()).getByRole("heading", { level: 2 }).textContent).toBe(releasesStrings.title);
        expect(panel().textContent).toContain(releasesStrings.description);
        expect(panel().querySelector(".bd-tag, .bd-icon-tile")).toBeNull();
        expect(panel().querySelectorAll("img")).toHaveLength(1);
        expect(mascot().getAttribute("alt")).toBe("");
    });

    it("shows BD scanning on wide screens and standing still on phones, in the file of the theme", async () => {
        const fake = fakeApp();
        await renderApp("/releases", fake);
        expect(mascot().getAttribute("src")).toContain("scan-dark");
        expect([mascot().width, mascot().height]).toEqual([864, 106]);
        act(() => fake.theme.set({ mode: ThemeKind.Light, lightOverride: true } as never));
        expect(mascot().getAttribute("src")).toContain("scan-light");
        act(() => media.set({ desktop: false }));
        expect(mascot().getAttribute("src")).toContain("still-light");
        expect([mascot().width, mascot().height]).toEqual([72, 72]);
        act(() => fake.theme.set({ mode: ThemeKind.Dark, lightOverride: false } as never));
        expect(mascot().getAttribute("src")).toContain("still-dark");
    });

    it("is the News panel too, with BD once", async () => {
        await renderApp("/news");
        expect(within(panel()).getByRole("heading", { level: 2 }).textContent).toBe(strings.news.feedTitle);
        expect(document.querySelectorAll("img.bd-mascot, .bd-scan img")).toHaveLength(1);
        expect(mascot().getAttribute("src")).toContain("scan-dark");
    });
});
