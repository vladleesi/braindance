// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { afterEach, describe, expect, it } from "vitest";
import { type CalendarNames, releaseWeek } from "../components/browse/releaseWeek";

const iso = (date: Date) =>
    `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(date.getDate()).padStart(2, "0")}`;

/** Names that show which date they were asked about. */
const plain: CalendarNames = {
    month: (date) => iso(date).slice(0, 7),
    weekday: (date) => iso(date),
};

const days = (today: Date, monthsAway: number) =>
    releaseWeek(today, plain, monthsAway).days.map((day) => day.dayOfMonth);

describe("The release week for another month", () => {
    it("is the week that holds the first of the month, Monday first, one month per step", () => {
        const today = new Date(2026, 11, 8);
        // 1 January 2027 is a Friday, so its week starts on Monday 28 December.
        expect(days(today, 1)).toEqual([28, 29, 30, 31, 1, 2, 3]);
        expect(releaseWeek(today, plain, 1).month).toBe("2027-01");
        // 1 November 2026 is a Sunday, so its week ends on the 1st.
        expect(days(today, -1)).toEqual([26, 27, 28, 29, 30, 31, 1]);
        expect(releaseWeek(today, plain, -1).month).toBe("2026-11");
        // And two months on, 1 February 2027 is a Monday, which starts its week.
        expect(days(today, 2)).toEqual([1, 2, 3, 4, 5, 6, 7]);
        expect(releaseWeek(today, plain, 2).month).toBe("2027-02");
    });

    it("crosses the year in both directions", () => {
        const december = new Date(2026, 11, 8);
        expect(releaseWeek(december, plain, 1).month).toBe("2027-01");
        expect(releaseWeek(december, plain, 13).month).toBe("2028-01");
        const january = new Date(2027, 0, 5);
        expect(releaseWeek(january, plain, -1).month).toBe("2026-12");
        expect(days(january, -1)).toEqual([30, 1, 2, 3, 4, 5, 6]);
        expect(releaseWeek(january, plain, -13).month).toBe("2025-12");
    });

    it("counts from the first of the month, so the 31st never skips a month", () => {
        // Adding a month to 31 January lands in March, which is the fault this guards against.
        const january31 = new Date(2026, 0, 31);
        expect(releaseWeek(january31, plain, 1).month).toBe("2026-02");
        expect(releaseWeek(january31, plain, 2).month).toBe("2026-03");
        const october31 = new Date(2026, 9, 31);
        expect(releaseWeek(october31, plain, 1).month).toBe("2026-11");
        expect(releaseWeek(october31, plain, -1).month).toBe("2026-09");
        const march31 = new Date(2026, 2, 31);
        expect(releaseWeek(march31, plain, -1).month).toBe("2026-02");
        expect(releaseWeek(new Date(2028, 4, 31), plain, -3).month).toBe("2028-02");
        // The 1st of February 2026 is a Sunday: the week is 26 January to 1 February.
        expect(days(january31, 1)).toEqual([26, 27, 28, 29, 30, 31, 1]);
    });

    it("shows a week of two months with the month that was asked for in its name", () => {
        // 1 December 2026 is a Tuesday: the week of the 1st starts in November.
        const first = releaseWeek(new Date(2026, 10, 15), plain, 1);
        expect(first.days.map((day) => day.dayOfMonth)).toEqual([30, 1, 2, 3, 4, 5, 6]);
        expect(first.month).toBe("2026-12");
        expect(first.days.some((day) => day.today)).toBe(false);
    });

    it("keeps the same cells and today's mark when the first's week also holds today, and renames the month", () => {
        const today = new Date(2026, 11, 31);
        const here = releaseWeek(today, plain, 0);
        const next = releaseWeek(today, plain, 1);
        expect(next.days).toEqual(here.days);
        expect(next.days.filter((day) => day.today).map((day) => day.dayOfMonth)).toEqual([31]);
        expect(here.month).toBe("2026-12");
        expect(next.month).toBe("2027-01");
    });

    it("marks today only when today is one of the cells", () => {
        const today = new Date(2026, 11, 8);
        for (const monthsAway of [-2, -1, 1, 2, 12]) {
            expect(
                releaseWeek(today, plain, monthsAway).days.some((day) => day.today),
                `${monthsAway}`,
            ).toBe(false);
        }
        expect(releaseWeek(today, plain, 0).days.filter((day) => day.today)).toHaveLength(1);
    });

    it("compares the year too, so the same date a year on is not today", () => {
        // 3 December 2027 is in the week of the next December's 1st, and is not the 3 December of 2026.
        const today = new Date(2026, 11, 3);
        const later = releaseWeek(today, plain, 12);
        expect(later.days.map((day) => day.dayOfMonth)).toContain(3);
        expect(later.days.some((day) => day.today)).toBe(false);
        // And the same date a year before.
        const earlier = releaseWeek(today, plain, -12);
        expect(earlier.days.map((day) => day.dayOfMonth)).toContain(3);
        expect(earlier.days.some((day) => day.today)).toBe(false);
    });

    it("is this week again at no step, as it is when no step is given", () => {
        const today = new Date(2026, 11, 8);
        expect(releaseWeek(today, plain, 0)).toEqual(releaseWeek(today, plain));
        expect(days(today, 0)).toEqual([7, 8, 9, 10, 11, 12, 13]);
    });

    it("ignores the time of day, and is named by the browser's language", () => {
        expect(releaseWeek(new Date(2026, 11, 31, 23, 59, 59), plain, 1).month).toBe("2027-01");
        expect(releaseWeek(new Date(2026, 11, 8), undefined, 1).month).toContain("2027");
    });
});

describe("The release week across a daylight saving change", () => {
    const original = process.env.TZ;
    afterEach(() => {
        if (original === undefined) delete process.env.TZ;
        else process.env.TZ = original;
    });

    it("has seven separate days in the week where the clocks go forward, with no day lost or doubled", () => {
        process.env.TZ = "Australia/Sydney";
        // The clocks went forward on Sunday 4 October 2026, which makes that day 23 hours long.
        expect(new Date(2026, 9, 5).getTime() - new Date(2026, 9, 4).getTime()).toBe(23 * 3_600_000);
        const week = releaseWeek(new Date(2026, 8, 20), plain, 1);
        expect(week.days.map((day) => day.dayOfMonth)).toEqual([28, 29, 30, 1, 2, 3, 4]);
        expect(week.month).toBe("2026-10");
    });

    it("has seven separate days in the week where the clocks go back", () => {
        process.env.TZ = "America/New_York";
        // The clocks went back on Sunday 1 November 2026, which makes that day 25 hours long.
        expect(new Date(2026, 10, 2).getTime() - new Date(2026, 10, 1).getTime()).toBe(25 * 3_600_000);
        const week = releaseWeek(new Date(2026, 9, 12), plain, 1);
        expect(week.days.map((day) => day.dayOfMonth)).toEqual([26, 27, 28, 29, 30, 31, 1]);
        expect(week.month).toBe("2026-11");
    });

    it("has seven separate days in a week whose Saturday is 25 hours long, which ends at midnight", () => {
        process.env.TZ = "America/Santiago";
        // Chile's clocks go back at the end of Saturday 4 April 2026: that day has 25 hours, and so Sunday starts late.
        expect(new Date(2026, 3, 5).getTime() - new Date(2026, 3, 4).getTime()).toBe(25 * 3_600_000);
        const week = releaseWeek(new Date(2026, 2, 10), plain, 1);
        expect(week.days.map((day) => day.dayOfMonth)).toEqual([30, 31, 1, 2, 3, 4, 5]);
        expect(week.days.map((day) => day.weekday)).toEqual([
            "2026-03-30",
            "2026-03-31",
            "2026-04-01",
            "2026-04-02",
            "2026-04-03",
            "2026-04-04",
            "2026-04-05",
        ]);
    });

    it("marks the long day as today, and no other, when today is the day the clocks change", () => {
        process.env.TZ = "America/New_York";
        const lateOnTheLongDay = new Date(2026, 10, 1, 23, 30);
        const week = releaseWeek(lateOnTheLongDay, plain);
        expect(week.days.filter((day) => day.today).map((day) => day.dayOfMonth)).toEqual([1]);
        const next = releaseWeek(lateOnTheLongDay, plain, 1);
        expect(next.days.filter((day) => day.today).map((day) => day.dayOfMonth)).toEqual([]);
    });
});
