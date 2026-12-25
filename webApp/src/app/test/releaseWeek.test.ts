// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { describe, expect, it } from "vitest";
import { type CalendarNames, releaseWeek } from "../components/browse/releaseWeek";

const iso = (date: Date) =>
    `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(date.getDate()).padStart(2, "0")}`;

/** Names that show which date they were asked about. */
const plain: CalendarNames = {
    month: (date) => iso(date).slice(0, 7),
    weekday: (date, narrow) => `${iso(date)} ${narrow ? "narrow" : "short"}`,
};

describe("The release week", () => {
    it("starts on Monday and marks today", () => {
        const week = releaseWeek(new Date(2026, 11, 8), plain);
        expect(week.days.map((day) => day.dayOfMonth)).toEqual([7, 8, 9, 10, 11, 12, 13]);
        expect(week.days.filter((day) => day.today).map((day) => day.dayOfMonth)).toEqual([8]);
        expect(week.month).toBe("2026-12");
        expect(week.days[0]?.weekday).toBe("2026-12-07 short");
        expect(week.days[0]?.narrowWeekday).toBe("2026-12-07 narrow");
    });

    it("runs across the end of a month and a year", () => {
        const week = releaseWeek(new Date(2026, 11, 31), plain);
        expect(week.days.map((day) => day.dayOfMonth)).toEqual([28, 29, 30, 31, 1, 2, 3]);
        expect(week.month).toBe("2026-12");
        expect(week.days[3]?.today).toBe(true);
    });

    it("is the one ending today on a Sunday", () => {
        const week = releaseWeek(new Date(2026, 11, 13), plain);
        expect(week.days.map((day) => day.dayOfMonth)).toEqual([7, 8, 9, 10, 11, 12, 13]);
        expect(week.days.at(-1)?.today).toBe(true);
    });

    it("ignores the time of day", () => {
        const week = releaseWeek(new Date(2026, 11, 8, 23, 59, 59), plain);
        expect(week.days.filter((day) => day.today).map((day) => day.dayOfMonth)).toEqual([8]);
    });

    it("is named by the browser", () => {
        const week = releaseWeek(new Date(2026, 11, 8));
        expect(week.month).toContain("2026");
        expect(week.days.every((day) => day.weekday !== "" && day.narrowWeekday !== "")).toBe(true);
        expect(new Set(week.days.map((day) => day.weekday)).size).toBe(7);
    });
});
