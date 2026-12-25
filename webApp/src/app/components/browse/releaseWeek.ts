// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/** A day of the week Releases shows: its short name such as "Mon", its one-letter name, and its day of the month. */
export interface CalendarDay {
    weekday: string;
    narrowWeekday: string;
    dayOfMonth: number;
    today: boolean;
}

/**
 * This week, Monday first, as the Releases preview draws it, and today's month as the browser's language writes it,
 * such as "December 2026". The calendar has no releases yet, so the week carries only its dates.
 */
export interface ReleaseWeek {
    month: string;
    days: CalendarDay[];
}

/** How the browser names months and weekdays in its language. Tests replace it. */
export interface CalendarNames {
    month(date: Date): string;
    weekday(date: Date, narrow: boolean): string;
}

export const browserCalendarNames: CalendarNames = {
    month: (date) => date.toLocaleDateString(undefined, { month: "long", year: "numeric" }),
    weekday: (date, narrow) => date.toLocaleDateString(undefined, { weekday: narrow ? "narrow" : "short" }),
};

const DAYS_IN_WEEK = 7;

/** The week that holds [today], read in the device's time zone, from its Monday. */
export function releaseWeek(today: Date = new Date(), names: CalendarNames = browserCalendarNames): ReleaseWeek {
    const day = new Date(today.getFullYear(), today.getMonth(), today.getDate());
    const sinceMonday = (day.getDay() + 6) % DAYS_IN_WEEK;
    const days = Array.from({ length: DAYS_IN_WEEK }, (_, offset) => {
        const date = new Date(day.getFullYear(), day.getMonth(), day.getDate() - sinceMonday + offset);
        return {
            weekday: names.weekday(date, false),
            narrowWeekday: names.weekday(date, true),
            dayOfMonth: date.getDate(),
            today: date.getTime() === day.getTime(),
        };
    });
    return { month: names.month(day), days };
}
