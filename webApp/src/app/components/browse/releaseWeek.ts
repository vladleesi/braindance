// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import {
    releaseDayToday,
    releasesFilterAll,
    releasesFilterComingSoon,
    releasesFilterEvents,
    releasesFilterWishlist,
    releasesNextMonth,
    releasesPreviousMonth,
    releasesUpcomingDescription,
    releasesUpcomingTitle,
} from "../../generated/resourceStrings";

/** The words of the Releases page. */
export const releasesStrings = {
    filter: "Filter",
    filterComingSoon: releasesFilterComingSoon,
    previousMonth: releasesPreviousMonth,
    nextMonth: releasesNextMonth,
    weekIn: (month: string) => `Week in ${month}`,
    today: releaseDayToday,
    all: releasesFilterAll,
    wishlist: releasesFilterWishlist,
    events: releasesFilterEvents,
    title: releasesUpcomingTitle,
    description: releasesUpcomingDescription,
};

/** A day of the week Releases shows: its short name such as "Mon" and its day of the month. */
export interface CalendarDay {
    weekday: string;
    dayOfMonth: number;
    today: boolean;
}

/**
 * A week of the Releases preview, Monday first, and the month it is shown for as the browser's language writes it, such
 * as "December 2026". The calendar has no releases yet, so the week carries only its dates.
 */
export interface ReleaseWeek {
    month: string;
    days: CalendarDay[];
}

/** How the browser names months and weekdays in its language. Tests replace it. */
export interface CalendarNames {
    month(date: Date): string;
    weekday(date: Date): string;
}

export const browserCalendarNames: CalendarNames = {
    month: (date) => date.toLocaleDateString(undefined, { month: "long", year: "numeric" }),
    weekday: (date) => date.toLocaleDateString(undefined, { weekday: "short" }),
};

const DAYS_IN_WEEK = 7;

/**
 * The week that Releases shows, in the device's time zone. With no [monthsAway] it is the week that holds [today],
 * named for today's month. For another month it is the week that holds that month's 1st, which may start in the month
 * before, named for the month asked for. Months are counted from the 1st, so the 31st never skips one. Days are whole
 * calendar dates and never milliseconds added to one another, so a day that is 23 or 25 hours long is still one day.
 */
export function releaseWeek(
    today: Date = new Date(),
    names: CalendarNames = browserCalendarNames,
    monthsAway = 0,
): ReleaseWeek {
    const day = new Date(today.getFullYear(), today.getMonth(), today.getDate());
    const shown = monthsAway === 0 ? day : new Date(day.getFullYear(), day.getMonth() + monthsAway, 1);
    const sinceMonday = (shown.getDay() + 6) % DAYS_IN_WEEK;
    const days = Array.from({ length: DAYS_IN_WEEK }, (_, offset) => {
        const date = new Date(shown.getFullYear(), shown.getMonth(), shown.getDate() - sinceMonday + offset);
        return {
            weekday: names.weekday(date),
            dayOfMonth: date.getDate(),
            today:
                date.getFullYear() === day.getFullYear() &&
                date.getMonth() === day.getMonth() &&
                date.getDate() === day.getDate(),
        };
    });
    return { month: names.month(shown), days };
}
